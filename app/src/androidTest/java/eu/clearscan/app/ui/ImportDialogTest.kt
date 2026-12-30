package eu.clearscan.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import eu.clearscan.app.R
import eu.clearscan.app.appContext
import eu.clearscan.app.ui.photos.ImportDialog
import eu.clearscan.app.ui.photos.ImportProgress
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ImportDialogTest {
    @get:Rule val rule = createComposeRule()

    @Test fun showsNumberAndCancels() {
        var cancelled = 0
        rule.setContent { ImportDialog(ImportProgress(2, 5)) { cancelled++ } }
        rule.onNodeWithText(appContext.getString(R.string.import_progress, 2, 5)).assertIsDisplayed()
        rule.onNodeWithText(appContext.getString(R.string.cancel)).performClick()
        rule.runOnIdle { assertEquals(1, cancelled) }
    }
}
