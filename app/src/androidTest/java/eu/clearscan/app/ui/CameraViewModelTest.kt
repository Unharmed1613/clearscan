package eu.clearscan.app.ui

import eu.clearscan.app.Settings
import eu.clearscan.app.appContext
import eu.clearscan.app.core.geometry.Corner
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.draft.PhotoIntake
import eu.clearscan.app.freshDir
import eu.clearscan.app.imaging.DocumentDetector
import eu.clearscan.app.imaging.GrayImage
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.imaging.PaperScene
import eu.clearscan.app.ui.camera.CameraViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CameraViewModelTest {
    private val name = "camera-test"
    private val draft = DraftStore(freshDir(name))
    private val sheet = object : DocumentDetector {
        override fun detect(image: GrayImage) = Quad(Corner(0.1f, 0.1f), Corner(0.8f, 0.1f), Corner(0.8f, 0.9f), Corner(0.1f, 0.9f))
    }

    private fun model() = CameraViewModel(draft, sheet, PhotoIntake(draft, sheet, PageRenderer()), Settings(appContext, name))

    @After fun clean() { appContext.deleteSharedPreferences(name) }

    private fun photos(model: CameraViewModel): Int = runBlocking {
        var count = 0
        val job = launch(Dispatchers.Unconfined) { model.shoot.collect { count++ } }
        for (t in 0L..3000L step 100) model.analyse(GrayImage(ByteArray(12), 4, 3, 4), 0, 50_000 + t)
        job.cancel()
        count
    }

    @Test fun stillSheetTakesOnePhoto() = assertEquals(1, photos(model().apply { autoAllowed = true }))
    @Test fun nothingBehindADialog() = assertEquals(0, photos(model()))
    @Test fun nothingWhileAPhotoIsTaken() = assertEquals(0, photos(model().apply { autoAllowed = true; startPhoto() }))

    @Test fun switchedOffStaysOff() {
        model().setAuto(false)
        val next = model().apply { autoAllowed = true }
        assertFalse(next.auto.value)
        assertEquals(0, photos(next))
    }

    private fun page(model: CameraViewModel, replaceId: String?): String = runBlocking {
        val photo = model.startPhoto()!!
        PaperScene(130, paper = 130, text = false).savePhoto(photo, 300, 400)
        withContext(Dispatchers.Main) { model.photoTaken(photo, replaceId) }
        withTimeout(10_000) { model.added.first() }
    }

    @Test fun retakenPhotoReplacesItsPage() {
        val model = model()
        val old = page(model, null)
        runBlocking { withTimeout(3000) { model.busy.first { !it } } }
        val new = page(model, old)
        assertEquals(listOf(new), draft.pages.value.map { it.id })
    }
}
