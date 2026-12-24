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

    private fun photo() = draft.newPhotoFile().also { PaperScene(130, paper = 130, text = false).savePhoto(it, 300, 400) }

    @Test fun retakenPageKeepsPlaceAndFilter() = runBlocking {
        val ids = List(3) { intake(photo()) }
        draft.update(ids[1]) { it.copy(filter = PageFilter.GRAY, rotation = 90) }
        val old = draft.photoFile(draft.pages.value[1])
        val new = intake(photo(), replaceId = ids[1])
        assertEquals(listOf(ids[0], new, ids[2]), draft.pages.value.map { it.id })
        assertEquals(PageFilter.GRAY, draft.pages.value[1].filter); assertEquals(0, draft.pages.value[1].rotation)
        assertTrue(new !in ids); assertTrue(!old.exists()); assertTrue(draft.photoFile(draft.pages.value[1]).exists())
    }

    @Test fun retakeOfADeletedPageIsAdded() = runBlocking {
        val ids = List(2) { intake(photo()) }
        draft.remove(ids[0])
        val new = intake(photo(), replaceId = ids[0])
        assertEquals(listOf(ids[1], new), draft.pages.value.map { it.id })
    }

    @Test fun unreadableRetakeKeepsTheOldPage() = runBlocking {
        val id = intake(photo())
        val before = draft.pages.value
        try { intake(draft.newPhotoFile().apply { writeText("no jpeg") }, replaceId = id); fail() } catch (_: IOException) { }
        assertEquals(before, draft.pages.value); assertTrue(draft.photoFile(before[0]).exists())
    }
}
