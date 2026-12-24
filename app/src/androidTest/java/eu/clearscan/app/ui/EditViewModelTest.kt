package eu.clearscan.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import eu.clearscan.app.R
import eu.clearscan.app.appContext
import eu.clearscan.app.core.geometry.Corner
import eu.clearscan.app.core.geometry.PageFormat
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.freshDir
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.save.SavePdf
import eu.clearscan.app.ui.edit.EditViewModel
import eu.clearscan.app.ui.edit.Message
import eu.clearscan.app.ui.edit.viewPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class EditViewModelTest {
    private val root = freshDir("edit-test")
    private val draft = DraftStore(root)
    private val model = EditViewModel(draft, PageRenderer(), SavePdf(appContext, draft, PageRenderer(), File(root, "work")))
    private val page = DraftPage("a", "a.jpg", 300, 400, Quad.FULL)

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

    @Test fun savedPdfCanBeOpened() = runBlocking {
        draft.photoFile(page).outputStream().use { Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        draft.add(page)
        val target = Uri.fromFile(File(root, "letter.pdf").apply { createNewFile() })
        withContext(Dispatchers.Main) { model.save(target) }
        assertEquals(Message(R.string.saved, target), withTimeout(20_000) { model.finished.first() })
    }

    @Test fun viewIntentLetsTheOtherAppReadThePdf() {
        val uri = Uri.parse("content://files/letter.pdf")
        val intent = viewPdf(uri)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(uri, intent.data); assertEquals("application/pdf", intent.type)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
    }

    @Test fun fullStorageGivesAMessage() = runBlocking {
        draft.add(page)
        File(root, "draft.json.tmp").mkdirs()
        withContext(Dispatchers.Main) { model.rotate(page) }
        assertEquals(R.string.storage_failed, withTimeout(3000) { model.finished.first() }.text)
        assertEquals(0, draft.pages.value.single().rotation)
    }
}
