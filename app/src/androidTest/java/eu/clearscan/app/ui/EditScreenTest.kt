package eu.clearscan.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R
import eu.clearscan.app.appContext
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.ui.edit.CornerEditor
import eu.clearscan.app.ui.edit.EditActions
import eu.clearscan.app.ui.edit.EditScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EditScreenTest {
    @get:Rule val rule = createComposeRule()
    private val image = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).asImageBitmap()
    private val pages = listOf("a", "b").map { DraftPage(it, "$it.jpg", 300, 400, Quad.FULL) }

    private fun editor(): () -> Quad {
        var quad by mutableStateOf(Quad.FULL)
        rule.setContent { CornerEditor(image, quad, { quad = it }, Modifier.size(300.dp, 400.dp)) }
        return { quad }
    }

    @Test fun draggingCornerUpdatesQuad() {
        val quad = editor()
        rule.onNodeWithTag("corners").performTouchInput {
            val start = Offset(30.dp.toPx(), 30.dp.toPx())
            down(start); repeat(10) { moveBy(Offset(5.dp.toPx(), 5.dp.toPx())) }; up()
        }
        rule.runOnIdle {
            assertTrue("${quad()}", quad().topLeft.x in 0.1f..0.25f && quad().topLeft.y in 0.08f..0.2f)
            assertEquals(Quad.FULL.bottomRight, quad().bottomRight)
        }
    }

    @Test fun magnifierShowsWhileDragging() {
        editor()
        rule.onNodeWithTag("magnifier").assertDoesNotExist()
        rule.onNodeWithTag("corners").performTouchInput { down(Offset(30.dp.toPx(), 30.dp.toPx())); moveBy(Offset(60f, 60f)); moveBy(Offset(10f, 10f)) }
        rule.onNodeWithTag("magnifier").assertIsDisplayed()
        rule.onNodeWithTag("corners").performTouchInput { up() }
        rule.onNodeWithTag("magnifier").assertDoesNotExist()
    }

    private fun screen(saving: Pair<Int, Int>? = null, actions: EditActions = EditActions()) =
        rule.setContent { EditScreen(pages, "b", { image }, saving, actions) }

    @Test fun buttonsDoWhatTheySay() {
        val calls = mutableListOf<String>()
        screen(actions = EditActions(addPage = { calls += "add" }, save = { calls += "save" }, update = { calls += "rotation ${it.rotation}" }))
        rule.onNodeWithText(appContext.getString(R.string.page_of, 2, 2)).assertIsDisplayed()
        rule.onNodeWithText(appContext.getString(R.string.add_page)).performClick()
        rule.onNodeWithText(appContext.getString(R.string.rotate)).performClick()
        rule.onNodeWithText(appContext.getString(R.string.save_pdf)).performClick()
        rule.runOnIdle { assertEquals(listOf("add", "rotation 90", "save"), calls) }
    }

    /** One of two pages is done, so the second one is being worked on. */
    @Test fun savingShowsProgressAndBlocksButtons() {
        screen(saving = 1 to 2)
        rule.onNodeWithText(appContext.getString(R.string.saving_page, 2, 2)).assertIsDisplayed()
        rule.onNodeWithText(appContext.getString(R.string.add_page)).assertIsNotEnabled()
    }
}
