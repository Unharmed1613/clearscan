package eu.clearscan.app.viewer

import android.content.Intent
import android.net.Uri
import android.os.Build
import eu.clearscan.app.R
import eu.clearscan.app.Screen
import eu.clearscan.app.appContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Starts the real activity in its own process. */
class OpenPdfActivityTest {
    @After fun leave() = Screen.leave()

    private fun open(path: String) = appContext.startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://eu.clearscan.app.test.pdf/$path"), "application/pdf")
            .setClass(appContext, OpenPdfActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
    )

    private fun text(id: Int, vararg args: Any) = appContext.getString(id, *args)
    private val firstPage get() = text(R.string.page_number, 1, 3)

    @Test fun opensOnPageOne() { open("file/three.pdf"); Screen.waitFor(firstPage); Screen.waitFor("three") }
    @Test fun opensAPipe() { open("pipe/three.pdf"); Screen.waitFor(firstPage) }
    @Test fun missingFileIsExplained() { open("gone/three.pdf"); Screen.waitFor(text(R.string.pdf_gone)) }
    @Test fun brokenFileIsExplained() { open("file/broken.pdf"); Screen.waitFor(text(R.string.pdf_damaged)); Screen.waitFor(text(R.string.open_in_other_app)) }
    @Test fun emptyFileIsExplained() { open("file/empty.pdf"); Screen.waitFor(text(R.string.pdf_damaged)) }

    @Test fun protectedFileAsksForThePassword() {
        open("file/password.pdf")
        Screen.waitFor(text(if (Build.VERSION.SDK_INT >= 35) R.string.password_text else R.string.password_unsupported))
    }

    @Test fun viewerHasItsOwnProcess() {
        val info = appContext.packageManager.getActivityInfo(android.content.ComponentName(appContext, OpenPdfActivity::class.java), 0)
        assertEquals(appContext.packageName + ":viewer", info.processName)
    }

    @Test fun openingLeavesASaveInProgressAlone() {
        val markers = listOf(File(appContext.noBackupFilesDir, "save/marker"), File(appContext.filesDir, "draft/marker.jpg"))
        markers.forEach { it.parentFile!!.mkdirs(); it.writeText("x") }
        try {
            open("pipe/three.pdf"); Screen.waitFor(firstPage)
            assertTrue(markers.all { it.exists() })
        } finally {
            markers.forEach { it.delete() }
        }
    }
}
