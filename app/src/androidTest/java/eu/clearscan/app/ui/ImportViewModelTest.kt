package eu.clearscan.app.ui

import android.graphics.Bitmap
import android.net.Uri
import eu.clearscan.app.appContext
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.draft.PhotoImport
import eu.clearscan.app.draft.PhotoIntake
import eu.clearscan.app.freshDir
import eu.clearscan.app.imaging.OpenCvDocumentDetector
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.imaging.PaperScene
import eu.clearscan.app.ui.photos.ImportViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImportViewModelTest {
    private val source = freshDir("import-model-source")
    private val draft = DraftStore(freshDir("import-model-test"))
    private val released = mutableListOf<Uri>()
    private val saving = MutableStateFlow<Pair<Int, Int>?>(null)
    private val model = ImportViewModel(PhotoImport(appContext.contentResolver, draft, PhotoIntake(draft, OpenCvDocumentDetector(), PageRenderer())), saving, release = { released += it })

    private fun picture(width: Int): Uri = Uri.fromFile(
        File(source, "$width").also { file -> file.outputStream().use { PaperScene(130, paper = 130, text = false).bitmap(width, 400).compress(Bitmap.CompressFormat.PNG, 95, it) } },
    )

    private suspend fun <T> onMain(action: () -> T) = withContext(Dispatchers.Main) { action() }
    private suspend fun result() = withTimeout(10_000) { model.finished.first() }
    private val widths get() = draft.pages.value.map { it.width }

    @Test fun nothingStartsByItself() = runBlocking {
        onMain { model.add(emptyList()) }
        assertFalse(model.waiting.value)
        onMain { model.add(listOf(picture(300))) }
        delay(500)
        assertTrue(model.waiting.value); assertNull(model.progress.value); assertTrue(widths.isEmpty())
    }

    @Test fun waitsForASaveInProgress() = runBlocking {
        saving.value = 0 to 1
        onMain { model.add(listOf(picture(300))); model.start() }
        delay(500)
        assertTrue(widths.isEmpty())
        saving.value = null
        val ids = result().ids
        assertEquals(listOf(300), widths); assertEquals(draft.pages.value.map { it.id }, ids)
    }

    @Test fun secondBatchFollowsTheFirst() = runBlocking {
        onMain { model.add(listOf(picture(300), picture(310))); model.start(); model.add(listOf(picture(320))); model.start() }
        val ids = result().ids + result().ids
        assertEquals(listOf(300, 310, 320), widths); assertEquals(draft.pages.value.map { it.id }, ids)
        assertFalse(model.waiting.value); assertNull(model.progress.value)
    }

    @Test fun endlessPhotoCanBeCancelled() = runBlocking {
        onMain { model.add(listOf(picture(300), Uri.parse("content://eu.clearscan.app.test.pdf/endless/x"), picture(310))); model.start() }
        withTimeout(10_000) { model.progress.first { it?.number == 2 } }
        delay(300)
        onMain { model.cancel() }
        val result = withTimeout(2000) { model.finished.first() }
        assertEquals(listOf(300), widths); assertEquals(draft.pages.value.map { it.id }, result.ids); assertNull(model.progress.value)
    }

    @Test fun releasesEachPhotoOnceItIsNotNeeded() = runBlocking {
        val (a, b, c) = listOf(picture(300), picture(310), picture(320))
        onMain { model.add(listOf(a, b)); model.add(listOf(a, c)); model.start() }
        result()
        assertEquals(listOf(b), onMain { released.take(1) })
        result()
        assertEquals(listOf(b, a, c), onMain { released.toList() })
        onMain { model.add(listOf(b)); model.cancel() }
        assertEquals(listOf(b, a, c, b), released)
    }

    @Test fun afterCancellingTheNextImportWorks() = runBlocking {
        onMain { model.add(listOf(Uri.parse("content://eu.clearscan.app.test.pdf/endless/x"))); model.start() }
        withTimeout(10_000) { model.progress.first { it != null } }
        onMain { model.cancel() }
        assertTrue(result().ids.isEmpty())
        onMain { model.add(listOf(picture(300))); model.start() }
        assertEquals(1, result().ids.size)
    }
}
