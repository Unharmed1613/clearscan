package eu.clearscan.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import eu.clearscan.app.R
import eu.clearscan.app.appContext
import eu.clearscan.app.cloud.CloudLink
import eu.clearscan.app.cloud.CloudService
import eu.clearscan.app.ui.cloud.CloudActions
import eu.clearscan.app.ui.cloud.CloudScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CloudScreenTest {
    @get:Rule val rule = createComposeRule()
    private var link by mutableStateOf<CloudLink?>(null)
    private val calls = mutableListOf<String>()

    private fun text(id: Int, vararg args: Any) = appContext.getString(id, *args)
    private fun screen(services: List<CloudService> = CloudService.entries) = rule.setContent {
        CloudScreen(services, link, busy = false, CloudActions({ calls += "connect $it" }, { calls += "disconnect" }, { calls += "wifi $it" }, {}))
    }

    @Test fun onlyTheOfferedServicesHaveAButton() {
        screen(listOf(CloudService.KOOFR, CloudService.DROPBOX))
        rule.onNodeWithText(text(R.string.cloud_connect, "Google Drive")).assertDoesNotExist()
        rule.onNodeWithText(text(R.string.cloud_connect, "Dropbox")).performClick()
        rule.runOnIdle { assertEquals(listOf("connect DROPBOX"), calls) }
    }

    @Test fun koofrWarnsBeforeTheBrowser() {
        screen()
        rule.onNodeWithText(text(R.string.cloud_connect, "Koofr")).performClick()
        rule.onNodeWithText(text(R.string.cloud_koofr_access)).assertIsDisplayed()
        rule.runOnIdle { assertEquals(emptyList<String>(), calls) }
        rule.onNodeWithText(text(R.string.cloud_continue)).performClick()
        rule.runOnIdle { assertEquals(listOf("connect KOOFR"), calls) }
    }

    @Test fun disconnectAsksFirst() {
        link = CloudLink(CloudService.GOOGLE_DRIVE, account = "a@example.org")
        screen()
        rule.onNodeWithText(text(R.string.cloud_connected, "Google Drive (a@example.org)")).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.cloud_sign_in_again)).assertDoesNotExist()
        rule.onNodeWithText(text(R.string.cloud_disconnect)).performClick()
        rule.onNodeWithText(text(R.string.cloud_disconnect_title, "Google Drive")).assertIsDisplayed()
        rule.runOnIdle { assertEquals(emptyList<String>(), calls) }
        rule.onNodeWithText(text(R.string.cloud_disconnect_confirm)).performClick()
        rule.runOnIdle { assertEquals(listOf("disconnect"), calls) }
    }

    @Test fun expiredSignInAndWifi() {
        link = CloudLink(CloudService.DROPBOX, signInAgain = true)
        screen()
        rule.onNodeWithText(text(R.string.cloud_signed_out)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.cloud_sign_in_again)).performClick()
        rule.onNode(isToggleable()).assertIsOff().performClick()
        rule.runOnIdle { assertEquals(listOf("connect DROPBOX", "wifi true"), calls) }
    }
}
