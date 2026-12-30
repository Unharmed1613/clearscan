package eu.clearscan.app

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Photos come from another app, so the right to read them has to survive the way to the main activity. */
class ShareActivityTest {
    private val draft get() = appContext.graph.draft

    /** The dev app's own draft: never touched if there is something in it. */
    @Before fun onlyWithAnEmptyDraft() = assumeTrue(draft.pages.value.isEmpty())
    @After fun clean() { Screen.leave(); runBlocking { draft.clear() }; Screen.leave() }

    private fun share(count: Int) = appContext.startActivity(
        Intent().setClassName(appContext.packageName + ".test", "eu.clearscan.app.TestShareActivity")
            .putExtra("count", count).putExtra("to", appContext.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    private fun page(number: Int, of: Int) = appContext.getString(R.string.page_of, number, of)

    @Test fun sharedPhotoIsOpenedForChecking() { share(1); Screen.waitFor(page(1, 1)) }

    @Test fun severalPhotosJoinTheOpenScan() {
        share(1); Screen.waitFor(page(1, 1))
        share(2); Screen.waitFor(page(2, 3))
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
