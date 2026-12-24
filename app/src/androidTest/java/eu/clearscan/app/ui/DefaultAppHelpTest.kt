package eu.clearscan.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import eu.clearscan.app.R
import eu.clearscan.app.appContext
import eu.clearscan.app.ui.scans.DefaultAppHelp
import eu.clearscan.app.ui.scans.DefaultPdfApp
import eu.clearscan.app.ui.scans.defaultPdfApp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DefaultAppHelpTest {
    @get:Rule val rule = createComposeRule()
    private val opened = mutableListOf<String>()
    private fun text(id: Int, vararg args: Any) = appContext.getString(id, *args)
    private fun help(current: DefaultPdfApp) = rule.setContent { DefaultAppHelp(current, { opened += it }) { } }

    @Test fun helpNamesTheOtherAppAndOffersSettings() {
        help(DefaultPdfApp.Other("Reader", "com.example.reader"))
        rule.onNodeWithText(text(R.string.default_other, "Reader")).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.default_settings)).performClick()
        rule.runOnIdle { assertEquals(listOf("com.example.reader"), opened) }
    }

    @Test fun helpSaysWhenClearscanIsTheDefault() {
        help(DefaultPdfApp.Clearscan)
        rule.onNodeWithText(text(R.string.default_is_clearscan)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.default_settings)).assertDoesNotExist()
    }

    @Test fun withoutADefaultTheStepsAreEnough() {
        help(DefaultPdfApp.None)
        rule.onNodeWithText(text(R.string.default_steps)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.default_settings)).assertDoesNotExist()
    }

    /** Whatever is set on this device, the choice dialog of Android itself is no app. */
    @Test fun androidsChoiceIsNoDefaultApp() {
        val current = defaultPdfApp(appContext)
        assertEquals(false, current is DefaultPdfApp.Other && (current.packageName == "android" || "resolver" in current.packageName))
    }
}
