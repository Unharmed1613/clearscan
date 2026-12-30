package eu.clearscan.app.tile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.service.quicksettings.TileService
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearscan.app.R
import eu.clearscan.app.Screen
import eu.clearscan.app.appContext
import eu.clearscan.app.freshDir
import eu.clearscan.app.graph
import eu.clearscan.app.importIntent
import eu.clearscan.app.scanIntent
import eu.clearscan.app.viewer.viewScan
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class ScanTileTest {
    private val draft get() = appContext.graph.draft
    private fun text(id: Int, vararg args: Any) = appContext.getString(id, *args)
    private val shutter get() = text(R.string.take_photo)

    private var mine = false

    @Before fun prepare() {
        assumeTrue(draft.pages.value.isEmpty()); mine = true
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(appContext.packageName, Manifest.permission.CAMERA)
    }

    // Also runs when the assumption did not hold.
    @After fun clean() { if (mine) { Screen.leave(); runBlocking { draft.clear() }; Screen.leave() } }

    private fun tap() = appContext.startActivity(scanIntent(appContext))

    @Test fun tileIsOfferedToAndroidOnly() {
        val service = appContext.packageManager.queryIntentServices(Intent(TileService.ACTION_QS_TILE).setPackage(appContext.packageName), PackageManager.GET_META_DATA).single().serviceInfo
        assertEquals(ScanTileService::class.java.name, service.name)
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", service.permission)
        assertEquals(text(R.string.scan_letter), service.loadLabel(appContext.packageManager).toString())
    }

    @Test fun leadsFromTheListToTheCamera() {
        tap(); Screen.waitFor(shutter)
        Screen.click(text(R.string.tab_scans)); Screen.waitUntilGone(shutter)
        tap(); Screen.waitFor(shutter)
    }

    @Test fun keepsTheOpenScan() {
        appContext.startActivity(importIntent(appContext, listOf(Uri.parse("content://eu.clearscan.app.test.pdf/file/portrait.heic"))))
        Screen.waitFor(text(R.string.page_of, 1, 1))
        tap(); Screen.waitFor(shutter)
        Screen.waitFor(appContext.resources.getQuantityString(R.plurals.pages, 1, 1)); assertEquals(1, draft.pages.value.size)
    }

    @Test fun leadsFromTheViewerToTheCamera() {
        val name = "Test ${System.nanoTime()}"
        val scan = runBlocking {
            val work = freshDir("tile-scan")
            InstrumentationRegistry.getInstrumentation().context.assets.open("three.pdf").use { input -> File(work, "scan.pdf").outputStream().use { input.copyTo(it) } }
            appContext.graph.scans.add(work, name, 1000, 3)
        }
        try {
            tap(); Screen.waitFor(shutter)
            appContext.startActivity(viewScan(appContext, scan.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Screen.waitFor(name)
            tap(); Screen.waitFor(shutter)
        } finally {
            runBlocking { appContext.graph.scans.delete(scan.id) }
        }
    }
}
