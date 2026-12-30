package eu.clearscan.app

import android.Manifest
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearscan.app.ui.camera.CameraViewModel
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class PickPhotosTest {
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation

    private fun waitFor(what: String, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + 10_000
        while (!condition()) {
            if (SystemClock.uptimeMillis() > end) throw AssertionError(what)
            SystemClock.sleep(50)
        }
    }

    /** The camera is still running behind Android's photo picker. Nothing is chosen there. */
    @Test fun nothingIsPhotographedWhileChoosing() {
        assumeTrue(appContext.graph.draft.pages.value.isEmpty())
        automation.grantRuntimePermission(appContext.packageName, Manifest.permission.CAMERA)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun autoAllowed(): Boolean {
                var allowed = false
                scenario.onActivity { allowed = ViewModelProvider(it)[CameraViewModel::class.java].autoAllowed }
                return allowed
            }
            Screen.waitFor(appContext.getString(R.string.take_photo))
            waitFor("Not allowed on the camera screen") { autoAllowed() }
            Screen.click(appContext.getString(R.string.import_photos))
            waitFor("No picker") { automation.rootInActiveWindow?.packageName.let { it != null && it != appContext.packageName } }
            SystemClock.sleep(500)
            assertEquals(false, autoAllowed())
            automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            Screen.waitFor(appContext.getString(R.string.take_photo))
            waitFor("Still blocked after choosing") { autoAllowed() }
        }
    }
}
