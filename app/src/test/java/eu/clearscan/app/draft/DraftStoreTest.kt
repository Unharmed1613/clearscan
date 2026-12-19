package eu.clearscan.app.draft

import eu.clearscan.app.core.geometry.Corner
import eu.clearscan.app.core.geometry.Quad
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DraftStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private val dir by lazy { File(temp.root, "draft") }

    private fun page(store: DraftStore, id: String) =
        DraftPage(id, store.newPhotoFile().apply { writeText(id) }.name, 3000, 4000, Quad.FULL)

    @Test fun draftSurvivesNewStore() = runTest {
        val store = DraftStore(dir)
        val a = page(store, "a"); val b = page(store, "b")
        store.add(a); store.add(b)
        val turned = a.copy(rotation = 90, quad = Quad.FULL.moved(0, Corner(0.1f, 0.2f)))
        store.update("a") { turned }
        val again = DraftStore(dir)
        assertEquals(listOf(turned, b), again.pages.value)
        assertEquals("b", again.photoFile(b).readText())
    }

    @Test fun editsBuildOnEachOther() = runTest {
        val store = DraftStore(dir)
        store.add(page(store, "a"))
        List(4) { async { store.update("a") { it.copy(rotation = it.rotation + 90) } } }.awaitAll()
        assertEquals(360, store.pages.value.single().rotation)
    }

    @Test fun moveChangesTheOrder() = runTest {
        val store = DraftStore(dir)
        listOf("a", "b", "c").forEach { store.add(page(store, it)) }
        store.move(2, 0)
        assertEquals(listOf("c", "a", "b"), DraftStore(dir).pages.value.map { it.id })
    }

    @Test fun brokenDraftFileGivesEmptyDraft() {
        dir.mkdirs(); File(dir, "draft.json").writeText("{ not json")
        assertTrue(DraftStore(dir).pages.value.isEmpty())
    }

    @Test fun removeDeletesPhoto() = runTest {
        val store = DraftStore(dir)
        val a = page(store, "a"); store.add(a)
        store.remove("a")
        assertTrue(store.pages.value.isEmpty()); assertFalse(store.photoFile(a).exists())
    }

    @Test fun replaceDeletesOldPhoto() = runTest {
        val store = DraftStore(dir)
        val a = page(store, "a"); val b = page(store, "b"); val c = page(store, "c")
        store.add(a); store.add(b)
        store.replace("a", c)
        assertEquals(listOf(c, b), store.pages.value)
        assertFalse(store.photoFile(a).exists()); assertTrue(store.photoFile(c).exists())
    }

    @Test fun clearRemovesPagesAndPhotos() = runTest {
        val store = DraftStore(dir)
        store.add(page(store, "a")); store.clear()
        assertTrue(store.pages.value.isEmpty())
        assertTrue(dir.walkTopDown().none { it.extension == "jpg" })
        assertTrue(DraftStore(dir).pages.value.isEmpty())
    }

    @Test fun photosNobodyUsesAreRemovedOnStart() = runTest {
        val store = DraftStore(dir)
        val a = page(store, "a"); store.add(a)
        val left = store.newPhotoFile().apply { writeText("interrupted") }
        DraftStore(dir)
        assertFalse(left.exists()); assertTrue(store.photoFile(a).exists())
    }
}
