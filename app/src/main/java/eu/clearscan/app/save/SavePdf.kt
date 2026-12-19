package eu.clearscan.app.save

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.system.ErrnoException
import android.system.OsConstants
import androidx.core.net.toFile
import androidx.core.net.toUri
import eu.clearscan.app.core.pdf.PdfWriter
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.imaging.PageRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

sealed interface SavePdfResult {
    data object Done : SavePdfResult
    data object NoSpace : SavePdfResult
    data object Failed : SavePdfResult
}

/** Draft to PDF. The file is finished in [workDir] before anything is written to the place the user chose. */
class SavePdf(
    private val context: Context,
    private val draft: DraftStore,
    private val renderer: PageRenderer,
    private val workDir: File,
) {
    private val resolver: ContentResolver get() = context.contentResolver
    private val lock = Mutex()

    /** Names the target while it is incomplete, so that it can be removed if the app is killed. */
    private val note = File(workDir, "target")

    /** Deletes what a killed app left behind. The draft is still there in that case. */
    suspend fun removeLeftovers() = withContext(Dispatchers.IO) {
        lock.withLock {
            if (note.exists()) {
                val target = note.readText().toUri()
                delete(target)
                release(target)
            }
            workDir.deleteRecursively()
        }
    }

    suspend operator fun invoke(target: Uri, onPage: (done: Int, total: Int) -> Unit): SavePdfResult =
        withContext(Dispatchers.IO) { lock.withLock { save(target, onPage) } }

    private suspend fun save(target: Uri, onPage: (done: Int, total: Int) -> Unit): SavePdfResult {
        // The dialog has created an empty file. If the user picked an older file instead, it must survive a failure.
        var targetIsOurs = isEmpty(target)
        val work = File(workDir, "scan.pdf")
        val pages = draft.pages.value
        keep(target)
        try {
            workDir.mkdirs()
            if (targetIsOurs) note.writeText(target.toString())
            if (pages.isEmpty()) throw IOException("Nothing to save")
            PdfWriter(work.outputStream().buffered()).use { pdf ->
                pages.forEachIndexed { i, page ->
                    currentCoroutineContext().ensureActive()
                    val rendered = renderer.render(draft.photoFile(page), page)
                    pdf.addPage(rendered.plan, rendered.image)
                    onPage(i + 1, pages.size)
                }
            }
            val out = resolver.openOutputStream(target, "wt") ?: throw IOException("Target cannot be opened")
            out.use { o ->
                // Opening has emptied an older file, from here on there is nothing left to protect.
                targetIsOurs = true
                note.writeText(target.toString())
                work.inputStream().use { it.copyTo(o) }
            }
        } catch (e: Throwable) {
            if (targetIsOurs) delete(target)
            return when {
                e is CancellationException -> throw e
                isNoSpace(e) -> SavePdfResult.NoSpace
                e is Exception || e is OutOfMemoryError -> SavePdfResult.Failed
                else -> throw e
            }
        } finally {
            note.delete()
            work.delete()
            release(target)
        }
        try {
            // Not clear(): a photo may have been added in the meantime.
            draft.remove(pages.mapTo(HashSet()) { it.id })
        } catch (_: IOException) {
            // The PDF is saved, that is what counts. The draft is offered again.
        }
        return SavePdfResult.Done
    }

    /** Keeps the right to delete the target beyond a restart. Not every provider grants it. */
    private fun keep(target: Uri) {
        try { resolver.takePersistableUriPermission(target, ACCESS) } catch (_: SecurityException) { }
    }

    private fun release(target: Uri) {
        try { resolver.releasePersistableUriPermission(target, ACCESS) } catch (_: SecurityException) { }
    }

    private fun isEmpty(target: Uri): Boolean = try {
        resolver.openFileDescriptor(target, "r")?.use { it.statSize == 0L } ?: false
    } catch (_: Exception) {
        false
    }

    private fun delete(target: Uri) {
        try {
            if (target.scheme == ContentResolver.SCHEME_FILE) target.toFile().delete()
            else DocumentsContract.deleteDocument(resolver, target)
        } catch (_: Exception) {
            // Some providers do not allow it; nothing more can be done.
        }
    }

    private fun isNoSpace(e: Throwable) =
        generateSequence(e) { it.cause }.take(8).any { it is ErrnoException && it.errno == OsConstants.ENOSPC }

    private companion object { const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION }
}
