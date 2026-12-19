package eu.clearscan.app.save

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import eu.clearscan.app.appContext
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.freshDir
import eu.clearscan.app.imaging.PageRenderer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SavePdfTest {
    private val root = freshDir("save-test")
    private val draft = DraftStore(File(root, "draft"))
    private val work = File(root, "work")
    private val target = File(root, "Brief.pdf").apply { createNewFile() }
    private val save = SavePdf(appContext, draft, PageRenderer(), work)

    private suspend fun add(id: String, color: Int, width: Int = 707, height: Int = 1000) {
        val file = draft.newPhotoFile()
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        image.recycle()
        draft.add(DraftPage(id, file.name, width, height, Quad.FULL))
    }

    private fun <T> pdf(block: (PdfRenderer) -> T): T =
        ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use(block) }

    @Test fun writesPagesInOrderAndClearsDraft() = runBlocking {
        // Dark colours keep their hue when the paper is whitened.
        add("a", Color.rgb(200, 20, 20)); add("b", Color.rgb(20, 20, 200))
        val progress = mutableListOf<Pair<Int, Int>>()
        assertEquals(SavePdfResult.Done, save(Uri.fromFile(target)) { done, total -> progress += done to total })
        assertEquals(listOf(1 to 2, 2 to 2), progress)
        pdf { doc ->
            assertEquals(2, doc.pageCount)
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
        assertTrue(draft.pages.value.isEmpty()); assertTrue(work.listFiles().orEmpty().isEmpty())
    }

    @Test fun failureKeepsDraftAndRemovesTarget() = runBlocking {
        add("a", Color.RED); add("b", Color.BLUE)
        draft.photoFile(draft.pages.value[1]).delete()
        assertEquals(SavePdfResult.Failed, save(Uri.fromFile(target)) { _, _ -> })
        assertFalse(target.exists()); assertEquals(2, draft.pages.value.size)
        assertTrue(work.listFiles().orEmpty().isEmpty())
    }

    @Test fun failureBeforeWritingLeavesAnOlderFileAlone() = runBlocking {
        target.writeText("older document")
        add("a", Color.RED); draft.photoFile(draft.pages.value[0]).delete()
        assertEquals(SavePdfResult.Failed, save(Uri.fromFile(target)) { _, _ -> })
        assertEquals("older document", target.readText())
    }

    @Test fun targetThatCannotBeOpenedIsNotDeleted() = runBlocking {
        target.writeText("older document"); target.setReadOnly()
        add("a", Color.RED)
        assertEquals(SavePdfResult.Failed, save(Uri.fromFile(target)) { _, _ -> })
        assertEquals("older document", target.readText()); assertEquals(1, draft.pages.value.size)
    }

    @Test fun savedPdfCountsEvenIfTheDraftCannotBeCleared() = runBlocking {
        add("a", Color.RED)
        File(root, "draft/draft.json.tmp").mkdirs()
        assertEquals(SavePdfResult.Done, save(Uri.fromFile(target)) { _, _ -> })
        assertTrue(target.length() > 1000)
    }

    @Test fun pageAddedWhileSavingStaysInTheDraft() = runBlocking {
        add("a", Color.RED)
        assertEquals(SavePdfResult.Done, save(Uri.fromFile(target)) { _, _ -> runBlocking { add("late", Color.BLUE) } })
        assertEquals(listOf("late"), draft.pages.value.map { it.id })
    }

    /** The app was killed while writing: the note about the target is still there. */
    @Test fun halfWrittenFileIsRemovedOnTheNextStart() = runBlocking {
        target.writeText("%PDF-1.4 half"); work.mkdirs()
        File(work, "target").writeText(Uri.fromFile(target).toString())
        save.removeLeftovers()
        assertFalse(target.exists()); assertTrue(work.listFiles().orEmpty().isEmpty())
    }

    @Test fun finishedFileSurvivesTheNextStart() = runBlocking {
        add("a", Color.RED)
        save(Uri.fromFile(target)) { _, _ -> }
        save.removeLeftovers()
        assertTrue(target.exists())
    }

    @Test fun targetIsNotedWhileSaving() = runBlocking {
        add("a", Color.RED)
        var noted = false
        save(Uri.fromFile(target)) { _, _ -> noted = File(work, "target").exists() }
        assertTrue(noted)
    }

    @Test fun olderLongerFileIsReplacedCompletely() = runBlocking {
        target.writeBytes(ByteArray(3_000_000) { 'x'.code.toByte() })
        add("a", Color.RED)
        assertEquals(SavePdfResult.Done, save(Uri.fromFile(target)) { _, _ -> })
        assertTrue(target.readText(Charsets.ISO_8859_1).endsWith("%%EOF\n"))
    }

    @Test fun thirtyPagesFinish() = runBlocking {
        repeat(30) { add("p$it", Color.rgb(230, 230, 225), 3000, 4000) }
        assertEquals(SavePdfResult.Done, save(Uri.fromFile(target)) { _, _ -> })
        pdf { assertEquals(30, it.pageCount) }
    }
}
