package eu.clearscan.app.save

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.system.ErrnoException
import android.system.OsConstants
import androidx.core.net.toFile
import eu.clearscan.app.core.pdf.PdfWriter
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.imaging.PageRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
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

    suspend operator fun invoke(target: Uri, onPage: (done: Int, total: Int) -> Unit): SavePdfResult = withContext(Dispatchers.IO) {
        // The dialog has created an empty file. If the user picked an older file instead, it must survive a failure.
        var targetIsOurs = isEmpty(target)
        val work = File(workDir, "scan.pdf")
        try {
            workDir.mkdirs()
            val pages = draft.pages.value
            if (pages.isEmpty()) throw IOException("Nothing to save")
            PdfWriter(work.outputStream().buffered()).use { pdf ->
                pages.forEachIndexed { i, page ->
                    ensureActive()
                    val rendered = renderer.render(draft.photoFile(page), page)
                    pdf.addPage(rendered.plan, rendered.image)
                    onPage(i + 1, pages.size)
                }
            }
            targetIsOurs = true
            val out = resolver.openOutputStream(target, "wt") ?: throw IOException("Target cannot be opened")
            out.use { o -> work.inputStream().use { it.copyTo(o) } }
        } catch (e: Throwable) {
            if (targetIsOurs) delete(target)
            return@withContext when {
                e is CancellationException -> throw e
                isNoSpace(e) -> SavePdfResult.NoSpace
                e is Exception || e is OutOfMemoryError -> SavePdfResult.Failed
                else -> throw e
            }
        } finally {
            work.delete()
        }
        // The PDF is safe from here on, whatever happens to the draft.
        draft.clear()
        SavePdfResult.Done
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
}
