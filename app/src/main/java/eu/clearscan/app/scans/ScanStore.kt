package eu.clearscan.app.scans

import eu.clearscan.app.core.name.cleanName
import eu.clearscan.app.core.name.uniqueName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

@Serializable
private data class Info(val name: String, val createdAt: Long, val pageCount: Int)

/**
 * One folder per scan with scan.pdf, thumb.jpg, info.json and, once it is to be uploaded, upload.json, and no common index: list and viewer run in
 * different processes and never write the same file for different scans.
 */
class ScanStore(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val state = MutableStateFlow<List<Scan>>(emptyList())

    /** Newest first. Empty until the first [refresh]. */
    val scans: StateFlow<List<Scan>> = state.asStateFlow()

    suspend fun refresh() = change { }

    /** [work] holds scan.pdf and thumb.jpg. It is moved as a whole, so there is never half a scan. */
    suspend fun add(work: File, name: String, createdAt: Long, pageCount: Int): Scan = change {
        val id = UUID.randomUUID().toString()
        val info = Info(uniqueName(cleanName(name, NAMELESS), read().map { it.name }), createdAt, pageCount)
        writeInfo(work, info)
        // The draft is deleted after this, so the PDF has to be on the disk for real.
        RandomAccessFile(File(work, PDF), "rw").use { it.fd.sync() }
        dir.mkdirs()
        Files.move(work.toPath(), File(dir, id).toPath(), StandardCopyOption.ATOMIC_MOVE)
        Scan(id, info.name, createdAt, pageCount)
    }

    /** Null if the scan is gone. A name without a usable character changes nothing. */
    suspend fun rename(id: String, name: String): Scan? = change {
        val scan = find(id) ?: return@change null
        val taken = read().filter { it.id != id }.map { it.name }
        val renamed = scan.copy(name = uniqueName(cleanName(name, scan.name), taken))
        writeInfo(File(dir, id), Info(renamed.name, renamed.createdAt, renamed.pageCount))
        renamed
    }

    suspend fun delete(id: String) = change {
        if (find(id) != null) {
            // Without the PDF it is no scan any more, whatever happens to the rest.
            if (!pdf(id).delete()) throw IOException("Scan cannot be deleted")
            File(dir, id).deleteRecursively()
        }
        Unit
    }

    /** For the main process only. Does nothing if the scan is gone. */
    suspend fun setUpload(id: String, upload: Upload) = change {
        if (find(id) != null) try {
            write(File(dir, id), UPLOAD, json.encodeToString(upload))
        } catch (e: IOException) {
            // Deleted by the viewer at this moment.
            if (find(id) != null) throw e
        }
    }

    /** Reads from the disk, because the other process may have changed something. */
    fun find(id: String): Scan? {
        if (!ID.matches(id) || !pdf(id).isFile) return null
        val info = try {
            json.decodeFromString<Info>(File(File(dir, id), INFO).readText())
        } catch (_: Exception) {
            Info(NAMELESS, pdf(id).lastModified(), 0)
        }
        val upload = try {
            File(File(dir, id), UPLOAD).takeIf { it.isFile }?.let { json.decodeFromString<Upload>(it.readText()) }
        } catch (_: Exception) {
            null
        }
        return Scan(id, info.name, info.createdAt, info.pageCount, upload)
    }

    fun pdf(id: String): File = File(File(dir, id), PDF)

    fun thumbnail(id: String): File = File(File(dir, id), THUMBNAIL)

    /** Folders without a PDF. For the main process only: nobody else adds scans. */
    suspend fun removeLeftovers() = change {
        dir.listFiles()?.filter { !File(it, PDF).exists() }?.forEach { it.deleteRecursively() }
        Unit
    }

    private suspend fun <T> change(action: () -> T): T = lock.withLock {
        withContext(Dispatchers.IO) { action().also { state.value = read() } }
    }

    private fun read(): List<Scan> =
        dir.list().orEmpty().mapNotNull(::find).sortedWith(compareByDescending<Scan> { it.createdAt }.thenBy { it.id })

    private fun writeInfo(folder: File, info: Info) = write(folder, INFO, json.encodeToString(info))

    private fun write(folder: File, name: String, text: String) {
        val temp = File(folder, "$name.tmp")
        FileOutputStream(temp).use {
            it.write(text.toByteArray())
            it.fd.sync()
        }
        Files.move(temp.toPath(), File(folder, name).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    companion object {
        const val PDF = "scan.pdf"
        const val THUMBNAIL = "thumb.jpg"
        private const val INFO = "info.json"
        private const val UPLOAD = "upload.json"
        private const val NAMELESS = "Scan"
        private val ID = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
    }
}
