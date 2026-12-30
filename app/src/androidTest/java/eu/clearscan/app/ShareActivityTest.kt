package eu.clearscan.app

import android.Manifest
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Photos come from another app, so the right to read them has to survive the way to the main activity. */
class ShareActivityTest {
    private val draft get() = appContext.graph.draft

    /** The dev app's own draft: never touched if there is something in it. */
    private var mine = false

    @Before fun onlyWithAnEmptyDraft() {
        assumeTrue(draft.pages.value.isEmpty()); mine = true
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(appContext.packageName, Manifest.permission.CAMERA)
    }

    // Also runs when the assumption did not hold.
    @After fun clean() { if (mine) { Screen.leave(); runBlocking { draft.clear() }; Screen.leave() } }

    private fun share(count: Int) = appContext.startActivity(
        Intent().setClassName(appContext.packageName + ".test", "eu.clearscan.app.TestShareActivity")
            .putExtra("count", count).putExtra("to", appContext.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    private fun page(number: Int, of: Int) = appContext.getString(R.string.page_of, number, of)

    @Test fun sharedPhotoIsOpenedForChecking() { share(1); Screen.waitFor(page(1, 1)) }

    @Test fun rightToReadEndsWithTheImport() {
        share(1); Screen.waitFor(page(1, 1))
        val photo = Uri.parse("content://eu.clearscan.app.test.photos/0")
        fun mayRead() = appContext.checkUriPermission(photo, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED
        val end = SystemClock.uptimeMillis() + 15_000
        while (mayRead() && SystemClock.uptimeMillis() < end) SystemClock.sleep(100)
        assertFalse(mayRead())
    }

    @Test fun severalPhotosJoinTheOpenScan() {
        share(1); Screen.waitFor(page(1, 1))
        share(2); Screen.waitFor(page(2, 3))
    }

    /** Android starts the closed app again with the intent that carried the right to read the photos. */
    @Test fun opensFromRecentsAfterBackClosedTheApp() {
        share(1); Screen.waitFor(page(1, 1))
        val shutter = appContext.getString(R.string.take_photo)
        val main = ComponentName(appContext, MainActivity::class.java)
        val task = appContext.getSystemService(ActivityManager::class.java).appTasks.first { it.taskInfo?.baseActivity == main }
        Screen.leave(); Screen.waitFor(shutter)
        Screen.leave(); Screen.waitUntilGone(shutter)
        val end = SystemClock.uptimeMillis() + 10_000
        while (task.taskInfo!!.numActivities > 0 && SystemClock.uptimeMillis() < end) SystemClock.sleep(50)
        assertEquals(0, task.taskInfo!!.numActivities)
        task.moveToFront()
        Screen.waitFor(shutter)
        SystemClock.sleep(1500)
        assertEquals(1, draft.pages.value.size)
    }

    @Test fun recreatingDoesNotImportAgain() {
        val photo = Uri.parse("content://eu.clearscan.app.test.pdf/file/portrait.heic")
        ActivityScenario.launch<MainActivity>(importIntent(appContext, listOf(photo))).use {
            Screen.waitFor(page(1, 1))
            it.recreate()
            SystemClock.sleep(2000)
            Screen.waitFor(page(1, 1)); assertEquals(1, draft.pages.value.size)
        }
    }
}
