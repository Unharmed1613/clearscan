package eu.clearscan.app.ui

import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R
import eu.clearscan.app.Settings
import eu.clearscan.app.appContext
import eu.clearscan.app.asset
import eu.clearscan.app.cloud.CloudLink
import eu.clearscan.app.cloud.CloudService
import eu.clearscan.app.freshDir
import eu.clearscan.app.scans.Scan
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.scans.Upload
import eu.clearscan.app.scans.UploadState
import eu.clearscan.app.ui.scans.ScansActions
import eu.clearscan.app.ui.scans.ScansScreen
import eu.clearscan.app.viewer.StoredPdf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class ScansScreenTest {
    @get:Rule val rule = createComposeRule()
    private val scan = Scan("a", "Rechnung", 1_800_000_000_000, 2)
    private val other = Scan("b", "Vertrag", 1_700_000_000_000, 1)
    private var shown by mutableStateOf(listOf(scan))
    private var justSaved by mutableStateOf<String?>(null)
    private var hint by mutableStateOf(false)
    private var link by mutableStateOf<CloudLink?>(null)

    private fun screen(actions: ScansActions = ScansActions()) =
        rule.setContent { ScansScreen(shown, justSaved, hint, { null }, actions, link) }

    private fun text(id: Int, vararg args: Any) = appContext.getString(id, *args)
    private fun menuEntry(name: String, label: Int) {
        rule.onNodeWithContentDescription(text(R.string.more_for, name)).performClick()
        rule.onNodeWithText(text(label)).performClick()
    }

    @Test fun savedScanOffersShareAndExport() {
        val calls = mutableListOf<String>()
        shown = listOf(scan, other)
        screen(ScansActions(share = { calls += "share ${it.id}" }, export = { calls += "export ${it.id}" }))
        rule.onNodeWithText(text(R.string.share)).assertDoesNotExist()
        rule.runOnIdle { justSaved = "a" }
        rule.onNodeWithText(text(R.string.share)).performClick()
        rule.onNodeWithText(text(R.string.export)).performClick()
        rule.runOnIdle { assertEquals(listOf("share a", "export a"), calls) }
    }

    private fun uploaded(state: UploadState, linkId: String = "now") = scan.copy(upload = Upload(state, linkId, CloudService.KOOFR))

    @Test fun eachUploadStateHasItsLine() {
        link = CloudLink(CloudService.KOOFR, "now")
        screen()
        for ((state, line) in listOf(
            UploadState.WAITING to R.string.upload_waiting, UploadState.DONE to R.string.upload_done,
            UploadState.FULL to R.string.upload_full, UploadState.FAILED to R.string.upload_failed,
        )) {
            rule.runOnIdle { shown = listOf(uploaded(state)) }
            rule.onNodeWithText(text(line, "Koofr")).assertIsDisplayed()
        }
        rule.runOnIdle { shown = listOf(uploaded(UploadState.WAITING)); link = link!!.copy(signInAgain = true) }
        rule.onNodeWithText(text(R.string.upload_signed_out, "Koofr")).assertIsDisplayed()
        // Meant for a connection that has been cut: nobody uploads it any more.
        rule.runOnIdle { shown = listOf(uploaded(UploadState.WAITING, "before")) }
        rule.onNodeWithText(text(R.string.upload_signed_out, "Koofr")).assertDoesNotExist()
        rule.onNodeWithText(text(R.string.upload_waiting, "Koofr")).assertDoesNotExist()
    }

    @Test fun olderScansAreUploadedByHand() {
        val calls = mutableListOf<Scan>()
        shown = listOf(scan)
        screen(ScansActions(upload = { calls += it }))
        rule.onNodeWithContentDescription(text(R.string.more_for, "Rechnung")).performClick()
        rule.onNodeWithText(text(R.string.upload_to, "Koofr")).assertDoesNotExist()
        rule.runOnIdle { link = CloudLink(CloudService.KOOFR, "now") }
        rule.onNodeWithText(text(R.string.upload_to, "Koofr")).performClick()
        rule.runOnIdle { assertEquals(listOf(scan), calls); shown = listOf(uploaded(UploadState.FAILED)) }
        menuEntry("Rechnung", R.string.upload_again)
        rule.runOnIdle { assertEquals(2, calls.size); shown = listOf(uploaded(UploadState.DONE)) }
        rule.onNodeWithContentDescription(text(R.string.more_for, "Rechnung")).performClick()
        rule.onNodeWithText(text(R.string.upload_again)).assertDoesNotExist(); rule.onNodeWithText(text(R.string.upload_to, "Koofr")).assertDoesNotExist()
    }

    @Test fun deletingSaysWhatStaysInTheCloud() {
        shown = listOf(uploaded(UploadState.DONE), other)
        screen()
        menuEntry("Vertrag", R.string.delete)
        rule.onNodeWithText(text(R.string.delete_scan_text)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.cancel)).performClick()
        menuEntry("Rechnung", R.string.delete)
        rule.onNodeWithText(text(R.string.delete_scan_text) + " " + text(R.string.delete_scan_cloud, "Koofr")).assertIsDisplayed()
    }

    @Test fun tappingOpensTheScan() {
        val opened = mutableListOf<Scan>()
        screen(ScansActions(open = { opened += it }))
        rule.onNodeWithText("Rechnung").performClick()
        rule.runOnIdle { assertEquals(listOf(scan), opened) }
    }

    @Test fun deleteAsksFirst() {
        val deleted = mutableListOf<Scan>()
        screen(ScansActions(delete = { deleted += it }))
        menuEntry("Rechnung", R.string.delete)
        rule.onNodeWithText(text(R.string.delete_scan_title, "Rechnung")).assertIsDisplayed()
        rule.runOnIdle { assertTrue(deleted.isEmpty()) }
        rule.onNodeWithText(text(R.string.delete)).performClick()
        rule.runOnIdle { assertEquals(listOf(scan), deleted) }
    }

    @Test fun swipingEitherWayAsksBeforeDeleting() {
        val deleted = mutableListOf<Scan>()
        shown = listOf(scan, other)
        screen(ScansActions(delete = { deleted += it }))
        rule.onNodeWithText("Vertrag").performTouchInput { swipeLeft() }
        rule.onNodeWithText(text(R.string.delete_scan_title, "Vertrag")).assertIsDisplayed()
        rule.runOnIdle { assertTrue(deleted.isEmpty()) }
        // The row is back in its place and can be swiped again.
        rule.onNodeWithText(text(R.string.cancel)).performClick()
        rule.onNodeWithText("Vertrag").assertIsDisplayed().performTouchInput { swipeRight() }
        rule.onNodeWithText(text(R.string.delete)).performClick()
        rule.runOnIdle { assertEquals(listOf(other), deleted) }
    }

    /** Pulled aside, looked at the bin and let go. */
    @Test fun aSlowSwipeAsksAsWell() {
        screen()
        rule.onNodeWithText("Rechnung").performTouchInput { down(center); repeat(30) { moveBy(Offset(-5.dp.toPx(), 0f), 50) }; advanceEventTime(500); up() }
        rule.onNodeWithText(text(R.string.delete_scan_title, "Rechnung")).assertIsDisplayed()
    }

    @Test fun aShortSwipeDoesNothing() {
        val opened = mutableListOf<Scan>()
        screen(ScansActions(open = { opened += it }))
        rule.onNodeWithText("Rechnung").performTouchInput { down(center); repeat(8) { moveBy(Offset(-4.dp.toPx(), 0f), 50) }; advanceEventTime(300); up() }
        rule.onNodeWithText(text(R.string.delete_scan_title, "Rechnung")).assertDoesNotExist()
        rule.runOnIdle { assertTrue(opened.isEmpty()) }
    }

    @Test fun renameStartsWithTheOldName() {
        val names = mutableListOf<String>()
        screen(ScansActions(rename = { s, name -> names += "${s.id} $name" }))
        menuEntry("Rechnung", R.string.rename)
        rule.onNode(hasSetTextAction() and androidx.compose.ui.test.hasText("Rechnung")).performTextReplacement("Strom")
        rule.onNodeWithText(text(R.string.rename)).performClick()
        rule.runOnIdle { assertEquals(listOf("a Strom"), names) }
    }

    @Test fun emptyListLeadsToTheCamera() {
        var scans = 0
        shown = emptyList()
        screen(ScansActions(scan = { scans++ }))
        rule.onNodeWithText(text(R.string.no_scans)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.scan_letter)).performClick()
        rule.runOnIdle { assertEquals(1, scans) }
    }

    @Test fun infoIsNextToTheMenu() {
        var opened = 0
        screen(ScansActions(info = { opened++ }))
        rule.onNodeWithContentDescription(text(R.string.info_page_title)).performClick()
        rule.runOnIdle { assertEquals(1, opened) }
    }

    @Test fun hintDisappearsForGood() {
        val name = "scans-test"
        // Before as well: the settings are written a moment later, possibly after the deletion below.
        appContext.deleteSharedPreferences(name)
        try {
            hint = !Settings(appContext, name).localHintSeen
            screen(ScansActions(hintSeen = { Settings(appContext, name).localHintSeen = true; hint = false }))
            rule.onNodeWithText(text(R.string.local_hint)).assertIsDisplayed()
            rule.onNodeWithText(text(R.string.understood)).performClick()
            rule.onNodeWithText(text(R.string.local_hint)).assertDoesNotExist()
            assertTrue(Settings(appContext, name).localHintSeen)
        } finally {
            appContext.deleteSharedPreferences(name)
        }
    }

    @Test fun unknownPageCountIsLeftOut() {
        val pages = { n: Int -> appContext.resources.getQuantityString(R.plurals.pages, n, n) }
        screen()
        rule.onNodeWithText(pages(2), substring = true).assertExists()
        rule.runOnIdle { shown = listOf(scan.copy(pageCount = 0)) }
        rule.onNodeWithText(pages(0), substring = true).assertDoesNotExist()
        rule.onNodeWithText("Rechnung").assertExists()
    }

    @Test fun sharedScanHasItsNewName() = runBlocking {
        val store = ScanStore(File(appContext.filesDir, "scans"))
        val work = freshDir("share-scan"); asset("three.pdf", work).renameTo(File(work, "scan.pdf"))
        val bytes = File(work, "scan.pdf").readBytes()
        val added = store.add(work, "Test ${System.nanoTime()}", 1000, 3)
        try {
            val renamed = store.rename(added.id, "Neu ${System.nanoTime()}")!!
            val uri = StoredPdf(appContext, store, renamed).shareable()
            val shared = appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)!!.use { it.moveToFirst(); it.getString(0) }
            assertEquals("${renamed.name}.pdf", shared)
            assertArrayEquals(bytes, appContext.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
        } finally {
            store.delete(added.id)
        }
    }
}
