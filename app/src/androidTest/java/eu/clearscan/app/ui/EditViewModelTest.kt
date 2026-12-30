package eu.clearscan.app.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import eu.clearscan.app.R
import eu.clearscan.app.core.geometry.Corner
import eu.clearscan.app.core.geometry.PageFormat
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.draft.PageFilter
import eu.clearscan.app.draft.PhotoIntake
import eu.clearscan.app.freshDir
import eu.clearscan.app.imaging.OpenCvDocumentDetector
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.imaging.PaperScene
import eu.clearscan.app.save.SaveScan
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.ui.edit.EditViewModel
import eu.clearscan.app.ui.edit.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EditViewModelTest {
    // One per test: the model of the test before may still be writing.
    private val root = freshDir("edit-test-${System.nanoTime()}")
    private val draft = DraftStore(root)
    private val scans = ScanStore(File(root, "scans"))
    private val queued = mutableListOf<String>()
    private val model = EditViewModel(draft, PageRenderer(), SaveScan(draft, PageRenderer(), scans, File(root, "work")), { queued += it })
    private val page = DraftPage("a", "a.jpg", 300, 400, Quad.FULL)

    @After fun clean() { root.deleteRecursively() }

    @Test fun quickEditsOnTheSameSnapshotAllCount() = runBlocking {
        draft.add(page)
        val quad = Quad.FULL.moved(0, Corner(0.1f, 0.1f))
        withContext(Dispatchers.Main) { model.setCorners(page, quad); model.rotate(page); model.rotate(page) }
        val result = withTimeout(3000) { draft.pages.first { it.single().rotation == 180 } }.single()
        assertEquals(quad, result.quad)
    }

    @Test fun untouchedA4FrameGivesTheFreeCutBack() = runBlocking {
        draft.add(page)
        withContext(Dispatchers.Main) { model.setFormat(page, PageFormat.A4) }
        val a4 = withTimeout(3000) { draft.pages.first { it.single().format == PageFormat.A4 } }.single().quad
        val ratio = (a4.topRight.x - a4.topLeft.x) * page.width / ((a4.bottomLeft.y - a4.topLeft.y) * page.height)
        assertEquals(210f / 297f, ratio, 0.001f)
        withContext(Dispatchers.Main) { model.setFormat(page, PageFormat.ORIGINAL) }
        val free = withTimeout(3000) { draft.pages.first { it.single().format == PageFormat.ORIGINAL } }.single()
        assertEquals(page, free)
    }

    private suspend fun stored(expected: DraftPage) = withTimeout(3000) { draft.pages.first { it.first() == expected } }

    @Test fun undoGoesBackStepByStep() = runBlocking {
        draft.add(page)
        val first = page.copy(quad = Quad.FULL.moved(0, Corner(0.1f, 0.1f)))
        val second = first.copy(quad = first.quad.moved(2, Corner(0.8f, 0.8f)))
        val turned = second.copy(rotation = 90)
        withContext(Dispatchers.Main) { model.setCorners(page, first.quad); model.setCorners(page, second.quad); model.rotate(page) }
        stored(turned)
        for (expected in listOf(second, first, page)) {
            withTimeout(3000) { model.undoable.first { page.id in it } }
            withContext(Dispatchers.Main) { model.undo(page) }
            stored(expected)
        }
        assertEquals(emptySet<String>(), withTimeout(3000) { model.undoable.first { it.isEmpty() } })
    }

    @Test fun undoBringsTheA4FrameBack() = runBlocking {
        draft.add(page)
        withContext(Dispatchers.Main) { model.setFormat(page, PageFormat.A4) }
        val a4 = withTimeout(3000) { draft.pages.first { it.single().format == PageFormat.A4 } }.single()
        withContext(Dispatchers.Main) { model.setCorners(page, Quad.FULL.moved(0, Corner(0.2f, 0.2f))); model.undo(page) }
        withTimeout(3000) { model.undoable.first { page.id in it } }
        stored(a4)
        withContext(Dispatchers.Main) { model.undo(page) }
        stored(page)
        Unit
    }

    @Test fun undoOnlyTouchesItsOwnPage() = runBlocking {
        val other = page.copy(id = "b", photo = "b.jpg")
        draft.add(page); draft.add(other)
        withContext(Dispatchers.Main) { model.rotate(page); model.rotate(other); model.undo(page) }
        withTimeout(3000) { model.undoable.first { it == setOf("b") } }
        assertEquals(listOf(page, other.copy(rotation = 90)), draft.pages.value)
    }

    @Test fun choosingTheSameFormatIsNoStep() = runBlocking {
        draft.add(page)
        withContext(Dispatchers.Main) { model.setFormat(page, PageFormat.ORIGINAL); model.rotate(page) }
        withTimeout(3000) { model.undoable.first { page.id in it } }
        withContext(Dispatchers.Main) { model.undo(page) }
        withTimeout(3000) { model.undoable.first { it.isEmpty() } }
        assertEquals(page, draft.pages.value.single())
    }

    @Test fun filterCanBeUndone() = runBlocking {
        draft.add(page)
        withContext(Dispatchers.Main) { model.setFilter(page, PageFilter.GRAY) }
        withTimeout(3000) { model.undoable.first { page.id in it } }
        assertEquals(PageFilter.GRAY, draft.pages.value.single().filter)
        withContext(Dispatchers.Main) { model.undo(page) }
        stored(page)
        Unit
    }

    @Test fun filterForAllChangesEveryPageAndEachCanBeUndone() = runBlocking {
        val other = page.copy(id = "b", photo = "b.jpg", filter = PageFilter.NONE)
        draft.add(page); draft.add(other)
        withContext(Dispatchers.Main) { model.setFilterForAll(PageFilter.BLACK_WHITE) }
        withTimeout(3000) { model.undoable.first { it == setOf("a", "b") } }
        assertEquals(listOf(PageFilter.BLACK_WHITE, PageFilter.BLACK_WHITE), draft.pages.value.map { it.filter })
        withContext(Dispatchers.Main) { model.undo(other) }
        withTimeout(3000) { model.undoable.first { it == setOf("a") } }
        assertEquals(listOf(PageFilter.BLACK_WHITE, PageFilter.NONE), draft.pages.value.map { it.filter })
    }

    @Test fun sameFilterAddsNoUndoStep() = runBlocking {
        draft.add(page)
        withContext(Dispatchers.Main) { model.setFilter(page, page.filter); model.setFilterForAll(page.filter); model.rotate(page) }
        withTimeout(3000) { model.undoable.first { page.id in it } }
        withContext(Dispatchers.Main) { model.undo(page) }
        withTimeout(3000) { model.undoable.first { it.isEmpty() } }
        assertEquals(page, draft.pages.value.single())
    }

    @Test fun previewShowsTheFilter() = runBlocking {
        draft.photoFile(page).outputStream().use { Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 20, 20)) }.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        fun tone(filter: PageFilter) = runBlocking { model.preview(page.copy(filter = filter))!!.asAndroidBitmap().let { it.getPixel(it.width / 2, it.height / 2) } }
        val color = tone(PageFilter.NONE); val gray = tone(PageFilter.GRAY)
        assertTrue(Color.red(color) > Color.blue(color) + 50); assertEquals(Color.red(gray), Color.blue(gray))
    }

    @Test fun previewOfAMissingPhotoIsNull() = runBlocking { assertNull(model.preview(page)) }

    private suspend fun abc() = listOf("a", "b", "c").forEach { draft.add(page.copy(id = it, photo = "$it.jpg")) }
    private suspend fun order(expected: String) = withTimeout(3000) { draft.pages.first { list -> list.joinToString("") { it.id } == expected } }

    @Test fun quickMovesAllCount() = runBlocking {
        abc()
        withContext(Dispatchers.Main) { model.movePage("a", 1); model.movePage("a", 1) }
        order("bca")
        Unit
    }

    @Test fun firstPageCannotMoveForward() = runBlocking {
        abc()
        withContext(Dispatchers.Main) { model.movePage("a", -1); model.movePage("c", 1); model.movePage("gone", 1); model.movePage("c", -1) }
        order("acb")
        Unit
    }

    /** The old photo is gone, so nothing may lead back to it. */
    @Test fun retakenPageHasNothingToUndo() = runBlocking {
        draft.add(page)
        withContext(Dispatchers.Main) { model.rotate(page) }
        withTimeout(3000) { model.undoable.first { page.id in it } }
        val new = page.copy(id = "new", photo = "new.jpg")
        draft.replace(page.id, new)
        assertFalse(withTimeout(3000) { "new" in model.undoable.first() })
        withContext(Dispatchers.Main) { model.undo(page); model.undo(new); model.movePage("new", 1) }
        withTimeout(3000) { model.undoable.first { it.isEmpty() } }
        assertEquals(listOf(new), draft.pages.value)
    }

    @Test fun savedScanIsReported() = runBlocking {
        draft.photoFile(page).outputStream().use { Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        draft.add(page)
        withContext(Dispatchers.Main) { model.save("Brief") }
        val message = withTimeout(20_000) { model.finished.first() }
        assertEquals(Message(R.string.saved, scans.scans.value.single().id), message)
        assertEquals("Brief", scans.scans.value.single().name)
        assertTrue(queued.isEmpty())
    }

    @Test fun savedScanGoesToTheCloud() = runBlocking {
        draft.photoFile(page).outputStream().use { Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        draft.add(page)
        withContext(Dispatchers.Main) { model.save("Brief", toCloud = true) }
        assertEquals(listOf(withTimeout(20_000) { model.finished.first() }.scanId), queued)
    }

    @Test fun failedSaveNamesNoScan() = runBlocking {
        draft.add(page)
        withContext(Dispatchers.Main) { model.save("Brief") }
        assertEquals(Message(R.string.save_failed), withTimeout(20_000) { model.finished.first() })
        assertEquals(listOf(page), draft.pages.value)
    }

    @Test fun fullStorageGivesAMessage() = runBlocking {
        draft.add(page)
        File(root, "draft.json.tmp").mkdirs()
        withContext(Dispatchers.Main) { model.rotate(page) }
        assertEquals(R.string.storage_failed, withTimeout(3000) { model.finished.first() }.text)
        assertEquals(0, draft.pages.value.single().rotation)
    }

    /** A shared photo that arrives together with an old draft must survive "Discard". */
    @Test fun discardThenImportKeepsTheNewPhotos() = runBlocking {
        draft.add(page)
        withContext(Dispatchers.Main) { model.discard() }.join()
        val new = PhotoIntake(draft, OpenCvDocumentDetector(), PageRenderer())(draft.newPhotoFile().also { PaperScene(130, paper = 130, text = false).savePhoto(it, 300, 400) })
        assertEquals(listOf(new), draft.pages.value.map { it.id })
    }
}
