package eu.clearscan.app.core.geometry

import eu.clearscan.app.testing.projectSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuadTest {
    @Test fun ordersCornersFromAnyOrder() {
        val quad = projectSheet(15f, 10f, 12f, 3000, 4000)
        val c = quad.corners
        assertEquals(quad, Quad.ordered(listOf(c[2], c[0], c[3], c[1])))
        assertEquals(quad, Quad.ordered(listOf(c[3], c[2], c[1], c[0])))
    }

    @Test fun crossedDragKeepsLastValidQuad() {
        val q = Quad.FULL
        assertEquals(q, q.moved(0, Corner(1f, 1f)))
    }

    @Test fun dragBeyondTheEdgeIsClamped() {
        assertEquals(Corner(0f, 0.1f), Quad.FULL.moved(0, Corner(-0.5f, 0.1f)).topLeft)
    }

    @Test fun validityNeedsAreaAndConvexShapeInsideTheImage() {
        assertTrue(Quad.FULL.isValid())
        assertFalse(Quad(Corner(0f, 0f), Corner(0.05f, 0f), Corner(0.05f, 0.05f), Corner(0f, 0.05f)).isValid())
        assertFalse(Quad(Corner(0.8f, 0.8f), Corner(1f, 0f), Corner(1f, 1f), Corner(0f, 1f)).isValid())
        assertFalse(Quad(Corner(-0.1f, 0f), Corner(1f, 0f), Corner(1f, 1f), Corner(0f, 1f)).isValid())
    }
}
