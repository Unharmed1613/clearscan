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
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R
import eu.clearscan.app.appContext
import eu.clearscan.app.core.geometry.Corner
import eu.clearscan.app.core.geometry.PageFormat
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.PageFilter
import eu.clearscan.app.ui.edit.CornerEditor
import eu.clearscan.app.ui.edit.EditActions
import eu.clearscan.app.ui.edit.EditScreen
import eu.clearscan.app.ui.edit.FilterSheet
import eu.clearscan.app.ui.edit.PagesSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EditScreenTest {
    @get:Rule val rule = createComposeRule()
    private val image = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).asImageBitmap()
    private val pages = listOf("a", "b").map { DraftPage(it, "$it.jpg", 300, 400, Quad.FULL) }

    private fun editor(start: Quad = Quad.FULL, keepShape: Boolean = false): () -> Quad {
        var quad by mutableStateOf(start)
        rule.setContent { CornerEditor(image, quad, { quad = it }, Modifier.size(300.dp, 400.dp), keepShape = keepShape) }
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

    @Test fun draggingSideMovesBothItsCorners() {
        val quad = editor()
        rule.onNodeWithTag("corners").performTouchInput {
            down(Offset(150.dp.toPx(), 34.dp.toPx())); repeat(10) { moveBy(Offset(0f, 5.dp.toPx())) }; up()
        }
        rule.runOnIdle {
            assertTrue("${quad()}", quad().topLeft.y in 0.1f..0.2f)
            assertEquals(quad().topLeft.y, quad().topRight.y, 1e-4f)
            assertEquals(0f, quad().topLeft.x, 1e-4f); assertEquals(1f, quad().bottomLeft.y, 1e-4f)
        }
    }

    @Test fun fixedShapeMovesAsAWhole() {
        val quad = editor(Quad(Corner(0.2f, 0.2f), Corner(0.7f, 0.2f), Corner(0.7f, 0.7f), Corner(0.2f, 0.7f)), keepShape = true)
        rule.onNodeWithTag("corners").performTouchInput {
            down(Offset(140.dp.toPx(), 180.dp.toPx())); repeat(10) { moveBy(Offset(3.dp.toPx(), 3.dp.toPx())) }; up()
        }
        rule.runOnIdle {
            val q = quad()
            assertTrue("$q", q.topLeft.x > 0.25f && q.topLeft.y > 0.25f)
            assertEquals(0.5f, q.topRight.x - q.topLeft.x, 1e-3f); assertEquals(0.5f, q.bottomLeft.y - q.topLeft.y, 1e-3f)
        }
    }

    @Test fun fixedShapeKeepsItsProportionsWhenACornerIsPulled() {
        val quad = editor(keepShape = true)
        rule.onNodeWithTag("corners").performTouchInput {
            down(Offset(30.dp.toPx(), 30.dp.toPx())); repeat(10) { moveBy(Offset(6.dp.toPx(), 0f)) }; up()
        }
        rule.runOnIdle {
            val q = quad()
            assertTrue("$q", q.topLeft.x > 0.05f)
            assertEquals(q.topLeft.x, q.topLeft.y, 1e-3f); assertEquals(Quad.FULL.bottomRight, q.bottomRight)
        }
    }

    @Test fun formatCanBeChosen() {
        val calls = mutableListOf<PageFormat>()
        screen(actions = EditActions(setFormat = { _, format -> calls += format }))
        rule.onNodeWithText(appContext.getString(R.string.crop_a4)).performClick()
        rule.runOnIdle { assertEquals(listOf(PageFormat.A4), calls) }
    }

    @Test fun magnifierShowsWhileDragging() {
        editor()
        rule.onNodeWithTag("magnifier").assertDoesNotExist()
        rule.onNodeWithTag("corners").performTouchInput { down(Offset(30.dp.toPx(), 30.dp.toPx())); moveBy(Offset(60f, 60f)); moveBy(Offset(10f, 10f)) }
        rule.onNodeWithTag("magnifier").assertIsDisplayed()
        rule.onNodeWithTag("corners").performTouchInput { up() }
        rule.onNodeWithTag("magnifier").assertDoesNotExist()
    }

    private fun screen(saving: Pair<Int, Int>? = null, actions: EditActions = EditActions(), canUndo: Boolean = false) =
        rule.setContent { EditScreen(pages, "b", { image }, saving, actions, canUndo, preview = { image }) }

    @Test fun buttonsDoWhatTheySay() {
        val calls = mutableListOf<String>()
        screen(actions = EditActions(addPage = { calls += "add" }, save = { calls += "save" }, rotate = { calls += "rotate ${it.id}" }))
        rule.onNodeWithText(appContext.getString(R.string.page_of, 2, 2)).assertIsDisplayed()
        rule.onNodeWithText(appContext.getString(R.string.add_page)).performClick()
        rule.onNodeWithContentDescription(appContext.getString(R.string.rotate)).performClick()
        rule.onNodeWithText(appContext.getString(R.string.save_pdf)).performClick()
        rule.runOnIdle { assertEquals(listOf("add", "rotate b", "save"), calls) }
    }

    @Test fun undoIsOfferedOnlyAfterAChange() {
        screen()
        rule.onNodeWithContentDescription(appContext.getString(R.string.undo)).assertIsNotEnabled()
    }

    @Test fun undoBelongsToTheShownPage() {
        val calls = mutableListOf<String>()
        screen(actions = EditActions(undo = { calls += it.id }), canUndo = true)
        rule.onNodeWithContentDescription(appContext.getString(R.string.undo)).performClick()
        rule.runOnIdle { assertEquals(listOf("b"), calls) }
    }

    /** One of two pages is done, so the second one is being worked on. */
    @Test fun savingShowsProgressAndBlocksButtons() {
        screen(saving = 1 to 2)
        rule.onNodeWithText(appContext.getString(R.string.saving_page, 2, 2)).assertIsDisplayed()
        rule.onNodeWithText(appContext.getString(R.string.add_page)).assertIsNotEnabled()
    }

    private fun text(id: Int, vararg args: Any) = appContext.getString(id, *args)

    @Test fun filterButtonNamesTheFilterAndOpensTheSheet() {
        val calls = mutableListOf<PageFilter>()
        screen(actions = EditActions(setFilter = { _, filter -> calls += filter }))
        // A symbol, not a word.
        rule.onNodeWithText(text(R.string.filter_color)).assertDoesNotExist()
        rule.onNodeWithText(text(R.string.rotate)).assertDoesNotExist()
        rule.onNodeWithContentDescription(text(R.string.filter_is, text(R.string.filter_color))).performClick()
        rule.onNodeWithContentDescription(text(R.string.filter_gray)).performClick()
        rule.runOnIdle { assertEquals(listOf(PageFilter.GRAY), calls) }
    }

    @Test fun allPagesIsOfferedOnlyFromTwoPages() {
        var count by mutableStateOf(1)
        val all = mutableListOf<PageFilter>()
        rule.setContent { FilterSheet(pages[0].copy(filter = PageFilter.GRAY), { image }, count, {}, { all += it }) { } }
        rule.onNodeWithText(text(R.string.filter_all)).assertDoesNotExist()
        rule.runOnIdle { count = 2 }
        rule.onNodeWithText(text(R.string.filter_all)).performClick()
        rule.runOnIdle { assertEquals(listOf(PageFilter.GRAY), all) }
    }

    @Test fun sheetShowsTheChosenFilter() {
        var page by mutableStateOf(pages[0].copy(filter = PageFilter.BLACK_WHITE))
        rule.setContent { FilterSheet(page, { image }, 1, { page = page.copy(filter = it) }, {}) { } }
        rule.onNodeWithContentDescription(text(R.string.filter_bw)).assertIsSelected()
        rule.onNodeWithText(text(R.string.filter_bw)).assertIsDisplayed()
        rule.onNodeWithContentDescription(text(R.string.filter_none)).performClick()
        rule.onNodeWithContentDescription(text(R.string.filter_none)).assertIsSelected()
        rule.onNodeWithContentDescription(text(R.string.filter_bw)).assertIsNotSelected()
        rule.onNodeWithText(text(R.string.filter_none)).assertIsDisplayed()
    }

    @Test fun filtersAreInOneRow() {
        rule.setContent { FilterSheet(pages[0], { image }, 2, {}, {}) { } }
        val tops = listOf(R.string.filter_color, R.string.filter_gray, R.string.filter_bw, R.string.filter_none)
            .map { rule.onNodeWithContentDescription(text(it)).getUnclippedBoundsInRoot().top }
        assertEquals(1, tops.distinct().size)
    }

    @Test fun pagesAreMovedWithButtons() {
        val moves = mutableListOf<String>()
        rule.setContent { PagesSheet(pages, { image }, { page, by -> moves += "${page.id} $by" }, {}) { } }
        rule.onNodeWithContentDescription(text(R.string.move_forward, 1)).assertIsNotEnabled()
        rule.onNodeWithContentDescription(text(R.string.move_back, 2)).assertIsNotEnabled()
        rule.onNodeWithContentDescription(text(R.string.move_forward, 2)).performClick()
        rule.onNodeWithContentDescription(text(R.string.move_back, 1)).performClick()
        rule.runOnIdle { assertEquals(listOf("b -1", "a 1"), moves) }
    }

    @Test fun pageNumberOpensTheOrder() {
        val opened = mutableListOf<String>()
        screen(actions = EditActions(open = { opened += it }))
        rule.onNodeWithText(text(R.string.page_of, 2, 2)).performClick()
        rule.onNodeWithText(text(R.string.page_order)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.page_title, 1)).performClick()
        rule.runOnIdle { assertEquals(listOf("a"), opened) }
    }

    @Test fun menuOffersToRetakeAndDelete() {
        val calls = mutableListOf<String>()
        screen(actions = EditActions(retake = { calls += "retake ${it.id}" }, delete = { calls += "delete ${it.id}" }))
        rule.onNodeWithContentDescription(text(R.string.more)).performClick()
        rule.onNodeWithText(text(R.string.retake)).performClick()
        rule.onNodeWithContentDescription(text(R.string.more)).performClick()
        rule.onNodeWithText(text(R.string.delete_page)).performClick()
        rule.onNodeWithText(text(R.string.delete)).performClick()
        rule.runOnIdle { assertEquals(listOf("retake b", "delete b"), calls) }
    }

    /** Shared photos can arrive while the question is open. The answer must not hit one of them. */
    @Test fun questionAboutDeletingBelongsToItsPage() {
        var shown by mutableStateOf("a")
        val deleted = mutableListOf<String>()
        rule.setContent { EditScreen(pages, shown, { image }, null, EditActions(delete = { deleted += it.id })) }
        rule.onNodeWithContentDescription(appContext.getString(R.string.more)).performClick()
        rule.onNodeWithText(appContext.getString(R.string.delete_page)).performClick()
        rule.onNodeWithText(appContext.getString(R.string.delete)).assertIsDisplayed()
        rule.runOnIdle { shown = "b" }
        rule.onNodeWithText(appContext.getString(R.string.delete)).assertDoesNotExist()
        assertTrue(deleted.isEmpty())
    }
}
