package eu.clearscan.app.draft

import android.graphics.Bitmap
import android.net.Uri
import eu.clearscan.app.appContext
import eu.clearscan.app.freshDir
import eu.clearscan.app.imaging.OpenCvDocumentDetector
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.imaging.PaperScene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class PhotoImportTest {
    private val source = freshDir("import-source")
    private val dir = freshDir("import-test")
    private val draft = DraftStore(dir)
    private val intake = PhotoIntake(draft, OpenCvDocumentDetector(), PageRenderer())
    private val import = PhotoImport(appContext.contentResolver, draft, intake)

    private fun picture(name: String, width: Int, height: Int): Uri = Uri.fromFile(
        File(source, name).also { file -> file.outputStream().use { PaperScene(130, paper = 130, text = false).bitmap(width, height).compress(Bitmap.CompressFormat.PNG, 95, it) } },
    )

    private fun assertNoStrayPhotos() =
        assertEquals(draft.pages.value.map { it.photo }.toSet(), dir.listFiles()!!.map { it.name }.filter { !it.startsWith("draft.json") }.toSet())

    @Test fun keepsTheOrder() = runBlocking {
        val seen = mutableListOf<Pair<Int, Int>>()
        val result = import(listOf(picture("c", 300, 400), picture("a", 310, 400), picture("b", 320, 400))) { number, total -> seen += number to total }
        assertEquals(listOf(300, 310, 320), draft.pages.value.map { it.width })
        assertEquals(ImportResult(draft.pages.value.map { it.id }, 0, false), result)
        assertEquals(listOf(1 to 3, 2 to 3, 3 to 3), seen)
        assertNoStrayPhotos()
    }

    @Test fun goesBehindExistingPages() = runBlocking {
        val old = intake(draft.newPhotoFile().also { PaperScene(130, paper = 130, text = false).savePhoto(it, 300, 400) })
        val result = import(listOf(picture("a", 300, 400))) { _, _ -> }
        assertEquals(listOf(old) + result.ids, draft.pages.value.map { it.id })
    }

    @Test fun unreadableOnesAreCounted() = runBlocking {
        val text = Uri.fromFile(File(source, "text").apply { writeText("no picture") })
        val missing = Uri.fromFile(File(source, "missing"))
        val result = import(listOf(picture("a", 300, 400), text, missing, picture("b", 310, 400))) { _, _ -> }
        assertEquals(2, result.ids.size); assertEquals(2, result.unreadable); assertFalse(result.noSpace)
        assertEquals(listOf(300, 310), draft.pages.value.map { it.width })
        assertNoStrayPhotos()
    }

    @Test fun cornersAreFound() = runBlocking {
        val scene = PaperScene(60, tiltX = 15f)
        val file = File(source, "letter").also { file -> file.outputStream().use { scene.bitmap(900, 1200).compress(Bitmap.CompressFormat.PNG, 95, it) } }
        import(listOf(Uri.fromFile(file))) { _, _ -> }
        draft.pages.value.single().quad.corners.zip(scene.quad(900, 1200).corners).forEach { (a, b) ->
            assertEquals(b.x, a.x, 0.015f); assertEquals(b.y, a.y, 0.015f)
        }
    }

    @Test fun cancellingKeepsFinishedPages() = runBlocking {
        try {
            import(List(3) { picture("$it", 300 + it, 400) }) { number, _ -> if (number == 2) throw CancellationException() }
            fail()
        } catch (_: CancellationException) { }
        assertEquals(listOf(300), draft.pages.value.map { it.width })
        assertTrue(dir.listFiles()!!.isNotEmpty()); assertNoStrayPhotos()
    }
}
