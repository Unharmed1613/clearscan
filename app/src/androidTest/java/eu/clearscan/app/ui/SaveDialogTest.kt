package eu.clearscan.app.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import eu.clearscan.app.R
import eu.clearscan.app.appContext
import eu.clearscan.app.ui.save.SaveDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SaveDialogTest {
    @get:Rule val rule = createComposeRule()

    private fun savedAs(input: String?): String {
        val names = mutableListOf<String>()
        rule.setContent { SaveDialog("2026-12-24 Brief", { names += it }) { } }
        if (input != null) rule.onNode(hasSetTextAction()).performTextReplacement(input)
        rule.onNodeWithText(appContext.getString(R.string.save)).performClick()
        return rule.runOnIdle { names.single() }
    }

    @Test fun suggestionNeedsNoTyping() = assertEquals("2026-12-24 Brief", savedAs(null))
    @Test fun ownNameIsUsed() = assertEquals("Amt", savedAs("Amt"))
    @Test fun emptyNameUsesTheSuggestion() = assertEquals("2026-12-24 Brief", savedAs("  "))
}
