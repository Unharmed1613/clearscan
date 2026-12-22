package eu.clearscan.app.core.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagePlanTest {
    @Test fun a4PaperFillsPortraitPage() {
        val p = planPage(PageFormat.A4, 0.72f)
        assertEquals(210f, p.widthMm); assertEquals(297f, p.heightMm)
        assertEquals(MmRect(0f, 0f, 210f, 297f), p.image); assertFalse(p.suggestOriginal)
    }

    @Test fun landscapePaperGetsLandscapePage() {
        val p = planPage(PageFormat.A4, 1.41f)
        assertEquals(297f, p.widthMm); assertEquals(210f, p.heightMm)
        assertEquals(MmRect(0f, 0f, 297f, 210f), p.image); assertFalse(p.suggestOriginal)
    }

    @Test fun receiptIsCentredUndistorted() {
        val p = planPage(PageFormat.A4, 0.35f)
        assertEquals(0.35f, p.image.width / p.image.height, 0.001f); assertTrue(p.suggestOriginal)
        assertEquals(297f, p.image.height, 0.01f)
        assertEquals(210f, p.image.left * 2 + p.image.width, 0.01f)
    }

    @Test fun usLetterIsNotStretched() {
        val p = planPage(PageFormat.A4, 0.773f)
        assertTrue(p.suggestOriginal)
        assertEquals(0.773f, p.image.width / p.image.height, 0.001f)
        assertEquals(210f, p.image.width, 0.01f)
        assertEquals(297f, p.image.top * 2 + p.image.height, 0.01f)
    }

    @Test fun freelyCutA4PaperIsStillAnA4Page() {
        val p = planPage(PageFormat.ORIGINAL, 0.72f)
        assertEquals(210f, p.widthMm); assertEquals(297f, p.heightMm)
    }

    @Test fun originalHasNoMargins() {
        val p = planPage(PageFormat.ORIGINAL, 0.35f)
        assertEquals(297f, p.heightMm, 0.01f); assertEquals(0.35f * 297f, p.widthMm, 0.01f)
        assertEquals(MmRect(0f, 0f, p.widthMm, p.heightMm), p.image); assertFalse(p.suggestOriginal)
        assertEquals(297f, planPage(PageFormat.ORIGINAL, 2f).widthMm, 0.01f)
    }
}
