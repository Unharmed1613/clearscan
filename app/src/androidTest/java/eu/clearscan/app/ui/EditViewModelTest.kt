package eu.clearscan.app.ui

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

    @Test fun fullStorageGivesAMessage() = runBlocking {
        draft.add(page)
        File(root, "draft.json.tmp").mkdirs()
        withContext(Dispatchers.Main) { model.rotate(page) }
        assertEquals(R.string.storage_failed, withTimeout(3000) { model.finished.first() })
        assertEquals(0, draft.pages.value.single().rotation)
    }
}
