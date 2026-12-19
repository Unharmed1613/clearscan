package eu.clearscan.app.draft

import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.freshDir
import eu.clearscan.app.imaging.OpenCvDocumentDetector
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.imaging.PaperScene
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class PhotoIntakeTest {
    private val draft = DraftStore(freshDir("intake-test"))
    private val intake = PhotoIntake(draft, OpenCvDocumentDetector(), PageRenderer())

    @Test fun photoWithoutPaperUsesFullImage() = runBlocking {
        val photo = draft.newPhotoFile()
        PaperScene(130, paper = 130, text = false).savePhoto(photo, 900, 1200)
        val id = intake(photo)
        val page = draft.pages.value.single()
        assertEquals(id, page.id); assertEquals(Quad.FULL, page.quad)
        assertEquals(900, page.width); assertEquals(1200, page.height)
    }

    @Test fun cornersComeFromThePhoto() = runBlocking {
        val photo = draft.newPhotoFile()
        val quad = PaperScene(60, tiltX = 15f, rotate = 5f).savePhoto(photo, 900, 1200)
        intake(photo)
        draft.pages.value.single().quad.corners.zip(quad.corners).forEach { (a, b) ->
            assertEquals(b.x, a.x, 0.015f); assertEquals(b.y, a.y, 0.015f)
        }
    }

    @Test fun unreadablePhotoAddsNoPage() = runBlocking {
        val photo = draft.newPhotoFile().apply { writeText("no jpeg") }
        try { intake(photo); fail() } catch (_: IOException) { }
        assertTrue(draft.pages.value.isEmpty()); assertTrue(!photo.exists())
    }
}
