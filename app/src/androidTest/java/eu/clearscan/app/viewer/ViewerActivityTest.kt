package eu.clearscan.app.viewer

import android.content.Intent
import android.os.SystemClock
import eu.clearscan.app.R
import eu.clearscan.app.Screen
import eu.clearscan.app.appContext
import eu.clearscan.app.asset
import eu.clearscan.app.freshDir
import eu.clearscan.app.scans.Scan
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.scansDir
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.util.UUID

/** Own scans in the viewer, which runs in another process than this test and the list. */
class ViewerActivityTest {
    private val store = ScanStore(scansDir(appContext))
    private val name = "Test ${System.nanoTime()}"
    private val scan: Scan = runBlocking {
        val work = freshDir("view-scan"); asset("three.pdf", work).renameTo(File(work, "scan.pdf"))
        store.add(work, name, 1000, 3)
    }

    @After fun clean() { Screen.leave(); runBlocking { store.delete(scan.id) } }

    private fun text(id: Int, vararg args: Any) = appContext.getString(id, *args)
    private fun open(id: String) = appContext.startActivity(viewScan(appContext, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK))

    @Test fun ownScanOpensWithItsName() { open(scan.id); Screen.waitFor(name); Screen.waitFor(text(R.string.page_number, 1, 3)) }

    @Test fun unknownScanIsExplained() { open(UUID.randomUUID().toString()); Screen.waitFor(text(R.string.scan_gone)) }

    /** Looking something up in another app and coming back by the icon must not close the scan. */
    @Test fun iconLeadsBackToTheOpenScan() {
        val launcher = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)!!
        appContext.startActivity(launcher); Screen.waitForApp()
        appContext.startActivity(viewScan(appContext, scan.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Screen.waitFor(name)
        Screen.home()
        appContext.startActivity(launcher); Screen.waitForApp()
        SystemClock.sleep(1500)
        Screen.waitFor(name, 3000); Screen.waitFor(text(R.string.page_number, 1, 3))
        Screen.leave()
    }

    @Test fun renameInTheViewerReachesTheList() {
        open(scan.id); Screen.waitFor(text(R.string.page_number, 1, 3))
        Screen.click(text(R.string.more)); Screen.click(text(R.string.rename))
        Screen.type(name, "$name neu"); Screen.click(text(R.string.rename))
        Screen.waitFor(text(R.string.page_number, 1, 3)); Screen.waitFor("$name neu")
        runBlocking { store.refresh() }
        assertEquals("$name neu", store.scans.value.single { it.id == scan.id }.name)
    }

    @Test fun deletingClosesTheViewer() {
        open(scan.id); Screen.waitFor(text(R.string.page_number, 1, 3))
        Screen.click(text(R.string.more)); Screen.click(text(R.string.delete))
        Screen.waitFor(text(R.string.delete_scan_title, name)); Screen.click(text(R.string.delete))
        Screen.waitUntilGone(text(R.string.delete_scan_title, name)); Screen.waitUntilGone(name)
        assertNull(store.find(scan.id))
    }
}
