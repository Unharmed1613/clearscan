package eu.clearscan.app

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry

/** Looks at whatever is on the screen, also at activities in another process. */
object Screen {
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation

    private fun AccessibilityNodeInfo.all(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@all)
        for (i in 0 until childCount) getChild(i)?.let { yieldAll(it.all()) }
    }

    private fun find(text: String) = automation.rootInActiveWindow?.takeIf { it.packageName == appContext.packageName }
        ?.all()?.firstOrNull { it.text?.toString() == text || it.contentDescription?.toString() == text }

    fun waitFor(text: String, millis: Long = 20_000): AccessibilityNodeInfo {
        val end = SystemClock.uptimeMillis() + millis
        while (SystemClock.uptimeMillis() < end) {
            find(text)?.let { return it }
            SystemClock.sleep(50)
        }
        throw AssertionError("\"$text\" not on the screen, but " + automation.rootInActiveWindow?.all()?.mapNotNull { it.text ?: it.contentDescription }?.toList())
    }

    fun click(text: String) {
        var node: AccessibilityNodeInfo? = waitFor(text)
        while (node != null && !node.isClickable) node = node.parent
        checkNotNull(node) { "\"$text\" cannot be clicked" }.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    /** Replaces the text of the field that holds [old]. */
    fun type(old: String, new: String) {
        val end = SystemClock.uptimeMillis() + 20_000
        while (SystemClock.uptimeMillis() < end) {
            val field = automation.rootInActiveWindow?.all()?.firstOrNull { it.isEditable && it.text?.toString() == old }
            val text = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, new) }
            if (field != null && field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text)) return waitFor(new).let { }
            SystemClock.sleep(50)
        }
        throw AssertionError("No field with \"$old\"")
    }

    /** Fills the only field on the screen. Its text cannot be read back if it is a password. */
    fun fill(text: String) {
        val end = SystemClock.uptimeMillis() + 20_000
        while (SystemClock.uptimeMillis() < end) {
            val field = automation.rootInActiveWindow?.takeIf { it.packageName == appContext.packageName }?.all()?.singleOrNull { it.isEditable }
            val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
            if (field != null && field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return
            SystemClock.sleep(50)
        }
        throw AssertionError("No field on the screen")
    }

    fun waitUntilGone(text: String) {
        val end = SystemClock.uptimeMillis() + 20_000
        while (find(text) != null) {
            if (SystemClock.uptimeMillis() > end) throw AssertionError("\"$text\" is still there")
            SystemClock.sleep(50)
        }
    }

    fun home() {
        automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        val end = SystemClock.uptimeMillis() + 10_000
        while (automation.rootInActiveWindow?.packageName == appContext.packageName && SystemClock.uptimeMillis() < end) SystemClock.sleep(50)
        SystemClock.sleep(500)
    }

    /** Until anything of the app is in front, also a question of Android about its permission. */
    fun waitForApp() {
        val end = SystemClock.uptimeMillis() + 20_000
        while (automation.rootInActiveWindow?.packageName.let { it != appContext.packageName && it?.contains("permission") != true }) {
            if (SystemClock.uptimeMillis() > end) throw AssertionError("The app is not in front")
            SystemClock.sleep(50)
        }
    }

    /** Leaves the screen to whoever tests next: the viewer runs in its own process and survives the test. */
    fun leave() {
        if (automation.rootInActiveWindow?.packageName != appContext.packageName) return
        automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        SystemClock.sleep(300)
    }
}
