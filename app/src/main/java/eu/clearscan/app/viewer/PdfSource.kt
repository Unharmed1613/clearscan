package eu.clearscan.app.viewer

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import eu.clearscan.app.core.name.pdfFileName
import eu.clearscan.app.scans.Scan
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.share.fileAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/** Where a PDF comes from. All of it may block or fail with an IOException or SecurityException. */
interface PdfSource {
    /** Without ".pdf". */
    val name: String

    /** Always seekable, as the renderer needs it. */
    suspend fun descriptor(): ParcelFileDescriptor

    /** From here on [stream] does not depend on a file that others can change, or that is just being overwritten. */
    suspend fun settle() {}

    /** The unchanged file. */
    fun stream(): InputStream

    /** From our own provider, so that it can be handed on. */
    suspend fun shareable(): Uri
}

fun viewDir(context: Context) = File(context.cacheDir, "view")
fun sharedDir(context: Context) = File(context.cacheDir, "shared")

/** One of the app's own scans. Other apps get to read the file itself, a copy is not needed. */
class StoredPdf(private val context: Context, private val store: ScanStore, private val scan: Scan) : PdfSource {
    override val name get() = scan.name
    override suspend fun descriptor(): ParcelFileDescriptor =
        withContext(Dispatchers.IO) { ParcelFileDescriptor.open(store.pdf(scan.id), ParcelFileDescriptor.MODE_READ_ONLY) }
    override fun stream(): InputStream = store.pdf(scan.id).inputStream()
    override suspend fun shareable(): Uri = fileAddress(context, store.pdf(scan.id), scan.name)
}

/** A PDF of another app. Closing removes the copy that some of them need. */
class ForeignPdf(private val context: Context, private val uri: Uri) : PdfSource, Closeable {
    private val lock = Mutex()
    @Volatile private var copy: File? = null
    @Volatile private var closed = false
    private var shared: Uri? = null

    override val name: String by lazy {
        val displayName = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst() && it.columnCount > 0) it.getString(0) else null }
        } catch (_: Exception) {
            // The provider of the other app may throw anything.
            null
        }
        pdfFileName(displayName, "PDF").removeSuffix(".pdf")
    }

    override suspend fun descriptor(): ParcelFileDescriptor = withContext(Dispatchers.IO) {
        lock.withLock {
            copy?.let { return@withLock open(it) }
            val direct = context.contentResolver.openFileDescriptor(uri, "r") ?: throw FileNotFoundException("No file")
            if (isSeekable(direct)) return@withLock direct
            open(keep(ParcelFileDescriptor.AutoCloseInputStream(direct)))
        }
    }

    override suspend fun settle() {
        withContext(Dispatchers.IO) { lock.withLock { if (copy == null) keep(stream()) } }
    }

    private fun keep(from: InputStream): File {
        val file = File(viewDir(context).apply { mkdirs() }, "${UUID.randomUUID()}.pdf")
        try {
            from.use { it.copyInto(file) }
            copy = file
            // Whoever closes from now on sees the copy, whoever did before has left it to us.
            if (closed) throw IOException("Closed")
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        return file
    }

    /** Stops when the user has left: the file may be large or never end. */
    private fun InputStream.copyInto(file: File) = file.outputStream().use { out ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            if (closed) throw IOException("Closed")
            val count = read(buffer)
            if (count < 0) break
            out.write(buffer, 0, count)
        }
    }

    override fun stream(): InputStream =
        copy?.inputStream() ?: context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("No file")

    override suspend fun shareable(): Uri = withContext(Dispatchers.IO) {
        lock.withLock {
            shared ?: run {
                val dir = File(sharedDir(context), UUID.randomUUID().toString()).apply { mkdirs() }
                val file = File(dir, "file.pdf")
                try {
                    stream().use { it.copyInto(file) }
                } catch (e: Exception) {
                    dir.deleteRecursively()
                    throw e
                }
                fileAddress(context, file, name).also { shared = it }
            }
        }
    }

    override fun close() {
        closed = true
        copy?.delete()
    }

    private fun open(file: File) = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)

    private fun isSeekable(file: ParcelFileDescriptor) = try {
        Os.lseek(file.fileDescriptor, 0, OsConstants.SEEK_SET)
        true
    } catch (_: ErrnoException) {
        false
    }
}
