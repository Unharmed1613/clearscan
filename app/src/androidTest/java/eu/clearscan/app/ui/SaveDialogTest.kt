package eu.clearscan.app.ui

import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import eu.clearscan.app.R
import eu.clearscan.app.appContext
import eu.clearscan.app.cloud.CloudService
import eu.clearscan.app.ui.save.SaveDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SaveDialogTest {
    @get:Rule val rule = createComposeRule()

    private fun savedAs(input: String?): String {
        val names = mutableListOf<String>()
        rule.setContent { SaveDialog("2026-12-24 Brief", null, { name, _ -> names += name }) { } }
        if (input != null) rule.onNode(hasSetTextAction()).performTextReplacement(input)
        rule.onNodeWithText(appContext.getString(R.string.save)).performClick()
        return rule.runOnIdle { names.single() }
    }

    private fun uploads(service: CloudService?, uncheck: Boolean = false): Boolean {
        val results = mutableListOf<Boolean>()
        rule.setContent { SaveDialog("Brief", service, { _, upload -> results += upload }) { } }
        if (service == null) rule.onNode(isToggleable()).assertDoesNotExist() else rule.onNodeWithText(appContext.getString(R.string.upload_to, service.title)).assertIsOn()
        if (uncheck) rule.onNode(isToggleable()).performClick()
        rule.onNodeWithText(appContext.getString(R.string.save)).performClick()
        return rule.runOnIdle { results.single() }
    }

    @Test fun nothingToUploadToWithoutAService() = assertEquals(false, uploads(null))
    @Test fun uploadsByDefault() = assertEquals(true, uploads(CloudService.KOOFR))
    @Test fun oneScanCanStayHere() = assertEquals(false, uploads(CloudService.KOOFR, uncheck = true))

    @Test fun suggestionNeedsNoTyping() = assertEquals("2026-12-24 Brief", savedAs(null))
    @Test fun ownNameIsUsed() = assertEquals("Amt", savedAs("Amt"))
    @Test fun emptyNameUsesTheSuggestion() = assertEquals("2026-12-24 Brief", savedAs("  "))
}
