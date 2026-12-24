package eu.clearscan.app.scans

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID

class ScanStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private val dir by lazy { File(temp.root, "scans") }

    private fun work(content: String = "pdf") = temp.newFolder().apply { File(this, "scan.pdf").writeText(content); File(this, "thumb.jpg").writeText("thumb") }

    @Test fun addedScanIsFirstAndSurvivesANewStore() = runTest {
        val store = ScanStore(dir)
        val old = store.add(work("old"), "old", 1000, 1)
        val new = store.add(work("new"), "new", 2000, 3)
        assertEquals(listOf(new, old), store.scans.value)
        val again = ScanStore(dir).apply { refresh() }
        assertEquals(listOf(new, old), again.scans.value)
        assertEquals(3, again.find(new.id)!!.pageCount)
        assertEquals("new", again.pdf(new.id).readText()); assertEquals("thumb", again.thumbnail(new.id).readText())
    }

    @Test fun addMovesTheFolderAndMakesTheNameUnique() = runTest {
        val store = ScanStore(dir)
        val work = work()
        store.add(work, "Brief", 1000, 1)
        assertFalse(work.exists())
        assertEquals("Brief (2)", store.add(work(), "Brief", 2000, 1).name)
        assertEquals("a b", store.add(work(), "a/b", 3000, 1).name)
    }

    @Test fun renameKeepsItsOwnName() = runTest {
        val store = ScanStore(dir)
        val a = store.add(work(), "a", 1000, 1); val b = store.add(work(), "b", 2000, 1)
        assertEquals("a", store.rename(a.id, "a")!!.name)
        assertEquals("a (2)", store.rename(b.id, "a")!!.name)
        assertEquals(listOf("a (2)", "a"), ScanStore(dir).apply { refresh() }.scans.value.map { it.name })
    }

    @Test fun renameToOnlySymbolsKeepsTheOldName() = runTest {
        val store = ScanStore(dir)
        val a = store.add(work(), "a", 1000, 1)
        assertEquals("a", store.rename(a.id, " // ")!!.name)
    }

    /** Two stores on one folder, as in the two processes. */
    @Test fun changesOfAnotherStoreAppearAfterRefresh() = runTest {
        val list = ScanStore(dir); val viewer = ScanStore(dir)
        val a = list.add(work(), "a", 1000, 1); val b = list.add(work(), "b", 2000, 1)
        viewer.rename(a.id, "new"); viewer.delete(b.id)
        list.refresh()
        assertEquals(listOf("new"), list.scans.value.map { it.name })
        assertNull(list.rename(b.id, "x"))
    }

    @Test fun damagedInfoStillListsThePdf() = runTest {
        val store = ScanStore(dir)
        val a = store.add(work(), "a", 1000, 1)
        File(dir, "${a.id}/info.json").writeText("{ no json"); store.pdf(a.id).setLastModified(5_000_000)
        store.refresh()
        assertEquals(Scan(a.id, "Scan", 5_000_000, 0), store.scans.value.single())
        assertEquals("a", store.rename(a.id, "a")!!.name)
    }

    @Test fun deletedScanIsGone() = runTest {
        val store = ScanStore(dir)
        val a = store.add(work(), "a", 1000, 1)
        store.delete(a.id)
        assertTrue(store.scans.value.isEmpty()); assertFalse(File(dir, a.id).exists()); assertNull(store.find(a.id))
    }

    @Test fun idsThatAreNoUuidAreRefused() = runTest {
        File(temp.root, "draft").mkdirs(); File(temp.root, "draft/scan.pdf").writeText("x")
        val store = ScanStore(dir)
        assertNull(store.find("../draft")); assertNull(store.rename("../draft", "x"))
        store.delete("../draft")
        assertTrue(File(temp.root, "draft/scan.pdf").exists())
    }

    /** The viewer looks a scan up without having read the list. */
    @Test fun findNeedsNoRefresh() = runTest {
        val a = ScanStore(dir).add(work(), "a", 1000, 1)
        assertEquals(a, ScanStore(dir).find(a.id))
    }

    @Test fun leftoversAreFoldersWithoutAPdf() = runTest {
        val store = ScanStore(dir)
        val a = store.add(work(), "a", 1000, 1)
        val half = File(dir, UUID.randomUUID().toString()).apply { mkdirs(); File(this, "thumb.jpg").writeText("x") }
        store.refresh()
        assertEquals(1, store.scans.value.size)
        store.removeLeftovers()
        assertFalse(half.exists()); assertTrue(store.pdf(a.id).exists())
    }

    @Test fun scansSavedTogetherGetDifferentNames() = runTest {
        val store = ScanStore(dir)
        val names = List(5) { val w = work(); async { store.add(w, "a", 1000L + it, 1).name } }.awaitAll()
        assertEquals(5, names.toSet().size)
    }
}
