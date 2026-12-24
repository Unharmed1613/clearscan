package eu.clearscan.app.viewer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import eu.clearscan.app.R
import eu.clearscan.app.appContext
import eu.clearscan.app.asset
import eu.clearscan.app.core.viewer.PageSize
import eu.clearscan.app.descriptor
import eu.clearscan.app.freshDir
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ViewerScreenTest {
    @get:Rule val rule = createComposeRule()
    private val pages = runBlocking { PdfPages.open(asset("three.pdf", freshDir("viewer-test")).descriptor()) }
    private val sizes = List(3) { PageSize(595, 842) }

    @After fun close() = pages.close()

    private fun text(id: Int, vararg args: Any) = appContext.getString(id, *args)
    private fun number(page: Int) = text(R.string.page_number, page, 3)
    private fun menu() = rule.onNodeWithContentDescription(text(R.string.more)).performClick()

    @Test fun showsPageNumberAndJumps() {
        rule.setContent { ViewerScreen("Brief", pages, sizes, canPrint = true, ViewerActions()) }
        rule.onNodeWithText("Brief").assertIsDisplayed()
        rule.onNodeWithText(number(1)).performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("3")
        rule.onNodeWithText(text(R.string.go)).performClick()
        rule.onNodeWithText(number(3)).assertIsDisplayed()
    }

    @Test fun jumpOutsideTheDocumentIsRefused() {
        rule.setContent { ViewerScreen("Brief", pages, sizes, canPrint = true, ViewerActions()) }
        rule.onNodeWithText(number(1)).performClick()
        for (wrong in listOf("0", "4", "")) {
            rule.onNode(hasSetTextAction()).performTextReplacement(wrong)
            rule.onNodeWithText(text(R.string.go)).assertIsNotEnabled()
        }
        rule.onNode(hasSetTextAction()).performTextReplacement("2")
        rule.onNodeWithText(text(R.string.go)).assertIsEnabled()
    }

    @Test fun swipingTurnsThePages() {
        rule.setContent { ViewerScreen("Brief", pages, sizes, canPrint = true, ViewerActions()) }
        repeat(6) { rule.onNodeWithTag("pages").performTouchInput { swipeUp() } }
        rule.onNodeWithText(number(3)).assertIsDisplayed()
        rule.onNodeWithContentDescription(text(R.string.page_of, 3, 3)).assertIsDisplayed()
    }

    @Test fun printEntryExplainsProtectedFiles() {
        var printed = 0
        var canPrint by mutableStateOf(false)
        rule.setContent { ViewerScreen("Brief", pages, sizes, canPrint, ViewerActions(print = { printed++ })) }
        menu(); rule.onNodeWithText(text(R.string.print)).performClick()
        rule.onNodeWithText(text(R.string.print_protected)).assertIsDisplayed()
        rule.runOnIdle { assertEquals(0, printed) }
        rule.onNodeWithText(text(android.R.string.ok)).performClick()
        rule.runOnIdle { canPrint = true }
        menu(); rule.onNodeWithText(text(R.string.print)).performClick()
        rule.runOnIdle { assertEquals(1, printed) }
    }

    @Test fun entriesForOwnScansAreHiddenForOthers() {
        var actions by mutableStateOf(ViewerActions())
        rule.setContent { ViewerScreen("Brief", pages, sizes, canPrint = true, actions) }
        menu()
        rule.onNodeWithText(text(R.string.share)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.rename)).assertDoesNotExist()
        rule.onNodeWithText(text(R.string.delete)).assertDoesNotExist()
        rule.runOnIdle { actions = ViewerActions(rename = {}, delete = {}) }
        rule.onNodeWithText(text(R.string.rename)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.delete)).assertIsDisplayed()
    }
}
