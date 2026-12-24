package eu.clearscan.app.save

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.descriptor
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.freshDir
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.scans.Scan
import eu.clearscan.app.scans.ScanStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SaveScanTest {
    private val root = freshDir("save-scan-test")
    private val draft = DraftStore(File(root, "draft"))
    private val scans = ScanStore(File(root, "scans"))
    private val work = File(root, "work")
    private val save = SaveScan(draft, PageRenderer(), scans, work)

    private suspend fun add(id: String, color: Int, width: Int = 707, height: Int = 1000) {
        val file = draft.newPhotoFile()
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        image.recycle()
        draft.add(DraftPage(id, file.name, width, height, Quad.FULL))
    }

    private suspend fun saved(name: String = "Brief"): Scan = (save(name) { _, _ -> } as SaveResult.Done).scan
    private fun <T> pdf(scan: Scan, block: (PdfRenderer) -> T): T = PdfRenderer(scans.pdf(scan.id).descriptor()).use(block)
    private fun workIsEmpty() = work.listFiles().orEmpty().isEmpty()

    @Test fun writesPagesInOrderAndClearsDraft() = runBlocking {
        // Dark colours keep their hue when the paper is whitened.
        add("a", Color.rgb(200, 20, 20)); add("b", Color.rgb(20, 20, 200))
        val progress = mutableListOf<Pair<Int, Int>>()
        val scan = (save("Brief") { done, total -> progress += done to total } as SaveResult.Done).scan
        assertEquals(listOf(1 to 2, 2 to 2), progress)
        assertEquals("Brief", scan.name); assertEquals(2, scan.pageCount); assertEquals(listOf(scan), scans.scans.value)
        pdf(scan) { doc ->
            val tones = (0..1).map { i ->
                doc.openPage(i).use { page ->
                    assertEquals(595f, page.width.toFloat(), 1f); assertEquals(842f, page.height.toFloat(), 1f)
                    val b = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    b.getPixel(300, 400)
                }
            }
            assertTrue(Color.red(tones[0]) > Color.blue(tones[0])); assertTrue(Color.blue(tones[1]) > Color.red(tones[1]))
        }
        assertTrue(draft.pages.value.isEmpty()); assertTrue(workIsEmpty())
    }

    @Test fun failureKeepsDraftAndLeavesNoScan() = runBlocking {
        add("a", Color.RED); add("b", Color.BLUE)
        draft.photoFile(draft.pages.value[1]).delete()
        assertEquals(SaveResult.Failed, save("Brief") { _, _ -> })
        assertEquals(2, draft.pages.value.size); assertTrue(scans.scans.value.isEmpty()); assertTrue(workIsEmpty())
    }

    @Test fun emptyDraftIsNotSaved() = runBlocking {
        assertEquals(SaveResult.Failed, save("Brief") { _, _ -> })
        assertTrue(scans.scans.value.isEmpty())
    }

    @Test fun thumbnailShowsTheFirstPage() = runBlocking {
        add("a", Color.rgb(200, 20, 20)); add("b", Color.rgb(20, 20, 200))
        val image = BitmapFactory.decodeFile(scans.thumbnail(saved().id).path)
        assertEquals(320, maxOf(image.width, image.height))
        val tone = image.getPixel(image.width / 2, image.height / 2)
        assertTrue(Color.red(tone) > Color.blue(tone))
    }

    @Test fun killedSaveLeavesNothing() = runBlocking {
        add("a", Color.RED)
        File(work, "half").mkdirs(); File(work, "half/scan.pdf").writeText("%PDF-1.4 half")
        save.removeLeftovers()
        scans.refresh()
        assertTrue(workIsEmpty()); assertTrue(scans.scans.value.isEmpty()); assertEquals(1, draft.pages.value.size)
    }

    @Test fun savedScanCountsEvenIfTheDraftCannotBeCleared() = runBlocking {
        add("a", Color.RED)
        File(root, "draft/draft.json.tmp").mkdirs()
        assertTrue(scans.pdf(saved().id).length() > 1000)
    }

    @Test fun pageAddedWhileSavingStaysInTheDraft() = runBlocking {
        add("a", Color.RED)
        assertTrue(save("Brief") { _, _ -> runBlocking { add("late", Color.BLUE) } } is SaveResult.Done)
        assertEquals(listOf("late"), draft.pages.value.map { it.id })
    }

    @Test fun thirtyPagesFinish() = runBlocking {
        repeat(30) { add("p$it", Color.rgb(230, 230, 225), 3000, 4000) }
        pdf(saved()) { assertEquals(30, it.pageCount) }
    }
}
