package eu.clearscan.app.core.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageLayoutTest {
    private val a4 = PageSize(595, 842)
    private fun document(pages: Int = 300, width: Int = 1080, height: Int = 2200) = PageLayout(List(pages) { a4 }, width, height, gap = 20)

    @Test fun zoomKeepsThePointUnderTheFingers() {
        val layout = document()
        val before = ViewerTransform(2f, 500f, 40_000f)
        val after = layout.zoomBy(before, 1.4f, 300f, 900f)
        assertEquals(2.8f, after.zoom, 1e-4f)
        assertEquals((before.x + 300) / before.zoom, (after.x + 300) / after.zoom, 0.5f)
        assertEquals((before.y + 900) / before.zoom, (after.y + 900) / after.zoom, 0.5f)
    }

    @Test fun zoomStaysBetween1And5() {
        val layout = document()
        assertEquals(5f, layout.zoomBy(ViewerTransform(4f), 3f, 0f, 0f).zoom)
        assertEquals(1f, layout.zoomBy(ViewerTransform(2f), 0.1f, 0f, 0f).zoom)
    }

    @Test fun firstAndLastPageCannotLeaveTheWindow() {
        val layout = document(3)
        assertEquals(ViewerTransform(), layout.clamp(ViewerTransform(1f, -50f, -900f)))
        val end = layout.clamp(ViewerTransform(2f, 9_000f, 1e6f))
        val last = layout.bounds(2, end)
        assertEquals(2200f, last.top + last.height, 0.5f)
        assertEquals(1080f, last.left + last.width, 0.5f)
    }

    @Test fun shortDocumentIsCentred() {
        val layout = document(1)
        val page = layout.bounds(0, layout.clamp(ViewerTransform(1f, 0f, 700f)))
        assertEquals(page.top, 2200 - page.top - page.height, 0.5f)
        assertTrue(page.top > 0)
    }

    @Test fun onlyAFewPagesAreVisible() {
        val layout = document()
        var y = 0f
        while (y < 470_000f) {
            val t = layout.clamp(ViewerTransform(1f, 0f, y))
            assertTrue("${layout.visible(t)} at $y", layout.visible(t).count() in 1..3)
            y += 333f
        }
    }

    @Test fun visiblePagesAreThoseInTheWindow() {
        val layout = document()
        val t = layout.toPage(41, ViewerTransform())
        assertEquals(41..42, layout.visible(t))
        assertEquals(0f, layout.bounds(41, t).top, 0.5f)
    }

    @Test fun positionSurvivesRotation() {
        val upright = document(); val sideways = document(width = 2200, height = 1080)
        val anchor = upright.anchor(upright.clamp(ViewerTransform(2.5f, 400f, 90_000f)))
        val turned = sideways.anchor(sideways.restore(anchor))
        assertEquals(anchor.page, turned.page)
        assertEquals(anchor.fraction, turned.fraction, 0.01f)
        assertEquals(anchor.zoom, turned.zoom, 0f)
    }

    /** Whoever opens a letter and turns the phone wants to read it from the beginning. */
    @Test fun topStaysAtTheTopWhenTurned() {
        val sideways = document(3, 2200, 900)
        assertEquals(ViewerTransform(), sideways.restore(document(3).anchor(ViewerTransform())))
        assertEquals(ViewerTransform(), document(3).restore(sideways.anchor(ViewerTransform())))
    }

    @Test fun jumpShowsThePageNumberAskedFor() {
        val layout = document(12)
        for (i in 0 until 12) assertEquals(i, layout.currentPage(layout.toPage(i, ViewerTransform())))
    }

    /** Small pages: several fit into the window, still the ends count as first and last page. */
    @Test fun endsOfTheDocumentShowFirstAndLastPage() {
        val layout = PageLayout(List(20) { PageSize(300, 100) }, 1080, 2200, 20)
        assertEquals(0, layout.currentPage(ViewerTransform()))
        assertEquals(19, layout.currentPage(layout.toPage(19, ViewerTransform())))
    }

    /** Nothing can be scrolled then, so "2 / 3" would never change. */
    @Test fun documentThatFitsShowsPageOne() {
        val slides = PageLayout(List(3) { PageSize(1600, 900) }, 1080, 2100, gap = 20)
        assertEquals(0, slides.currentPage(slides.clamp(ViewerTransform())))
        assertEquals(0, slides.currentPage(slides.toPage(2, ViewerTransform())))
    }

    @Test fun pageWithoutSizeDoesNoHarm() {
        val layout = PageLayout(listOf(PageSize(0, 0), a4), 1080, 2200, 20)
        val page = layout.bounds(0, ViewerTransform())
        assertTrue(page.height.isFinite() && page.height > 0)
    }
}
