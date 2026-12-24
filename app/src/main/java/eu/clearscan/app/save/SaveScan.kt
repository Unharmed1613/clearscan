package eu.clearscan.app.save

import android.graphics.Bitmap
import eu.clearscan.app.core.pdf.PdfWriter
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.scans.Scan
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.share.isNoSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

sealed interface SaveResult {
    data class Done(val scan: Scan) : SaveResult
    data object NoSpace : SaveResult
    data object Failed : SaveResult
}

/** Draft to scan. Everything is finished in [workDir] and then moved into the list as a whole. */
class SaveScan(
    private val draft: DraftStore,
    private val renderer: PageRenderer,
    private val scans: ScanStore,
    private val workDir: File,
) {
    private val lock = Mutex()

    /** Deletes what a killed app left behind. The draft is still there in that case. */
    suspend fun removeLeftovers() {
        withContext(Dispatchers.IO) { lock.withLock { workDir.deleteRecursively() } }
    }

    suspend operator fun invoke(name: String, onPage: (done: Int, total: Int) -> Unit): SaveResult =
        withContext(Dispatchers.IO) { lock.withLock { save(name, onPage) } }

    private suspend fun save(name: String, onPage: (done: Int, total: Int) -> Unit): SaveResult {
        val work = File(workDir, UUID.randomUUID().toString())
        val pages = draft.pages.value
        val scan = try {
            if (pages.isEmpty()) throw IOException("Nothing to save")
            work.mkdirs()
            write(pages, work, onPage)
            scans.add(work, name, System.currentTimeMillis(), pages.size)
        } catch (e: Throwable) {
            return when {
                e is CancellationException -> throw e
                e.isNoSpace() -> SaveResult.NoSpace
                e is Exception || e is OutOfMemoryError -> SaveResult.Failed
                else -> throw e
            }
        } finally {
            // Already moved if all went well.
            work.deleteRecursively()
        }
        try {
            // Not clear(): a photo may have been added in the meantime.
            draft.remove(pages.mapTo(HashSet()) { it.id })
        } catch (_: IOException) {
            // The scan is saved, that is what counts. The draft is offered again.
        }
        return SaveResult.Done(scan)
    }

    private suspend fun write(pages: List<DraftPage>, work: File, onPage: (done: Int, total: Int) -> Unit) {
        PdfWriter(File(work, ScanStore.PDF).outputStream().buffered()).use { pdf ->
            pages.forEachIndexed { i, page ->
                currentCoroutineContext().ensureActive()
                val rendered = renderer.render(draft.photoFile(page), page)
                pdf.addPage(rendered.plan, rendered.image)
                onPage(i + 1, pages.size)
            }
        }
        val first = pages.first()
        val thumbnail = renderer.preview(draft.photoFile(first), first, THUMBNAIL_SIDE)
        File(work, ScanStore.THUMBNAIL).outputStream().use { thumbnail.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        thumbnail.recycle()
    }

    private companion object { const val THUMBNAIL_SIDE = 320 }
}
