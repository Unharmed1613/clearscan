package eu.clearscan.app.core.geometry

import eu.clearscan.app.testing.projectA4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetTest {
    private val tilted = projectA4(tiltX = 25f, tiltY = 10f)
    private fun near(a: Corner, b: Corner) { assertEquals(b.x, a.x, 1e-3f); assertEquals(b.y, a.y, 1e-3f) }
    private fun ratio(q: Quad) = paperRatio(q, 3000, 4000)

    @Test fun nothingMovesWithoutADrag() {
        for (i in 0..3) Sheet(tilted).scaled(i, tilted.corners[i]).corners.zip(tilted.corners).forEach { (a, b) -> near(a, b) }
    }

    @Test fun scalingATiltedSheetKeepsA4AndTheOppositeCorner() {
        for (i in 0..3) {
            val opposite = tilted.corners[(i + 2) % 4]
            val c = tilted.corners[i]
            val smaller = Sheet(tilted).scaled(i, Corner((c.x + opposite.x) / 2, (c.y + opposite.y) / 2))
            assertTrue(smaller.isValid())
            near(smaller.corners[(i + 2) % 4], opposite)
            assertEquals(ratio(tilted), ratio(smaller), 0.01f)
        }
    }

    @Test fun movingATiltedSheetKeepsA4() {
        val moved = Sheet(tilted).moved(Corner(0.5f, 0.5f), Corner(0.53f, 0.52f))
        assertTrue(moved != tilted)
        assertEquals(ratio(tilted), ratio(moved), 0.01f)
    }

    @Test fun frameStopsAtTheEdgeOfThePhotoButSlidesAlongIt() {
        val box = Quad(Corner(0.2f, 0.2f), Corner(0.6f, 0.2f), Corner(0.6f, 0.6f), Corner(0.2f, 0.6f))
        val moved = Sheet(box).moved(Corner(0.4f, 0.4f), Corner(1.4f, 0.5f))
        near(moved.topRight, Corner(1f, 0.3f)); near(moved.bottomLeft, Corner(0.6f, 0.7f))
        near(Sheet(box).scaled(2, Corner(3f, 3f)).bottomRight, Corner(1f, 1f))
    }

    @Test fun fullFrameCanBeMadeSmaller() = near(Sheet(Quad.FULL).scaled(0, Corner(0.5f, 0.5f)).topLeft, Corner(0.5f, 0.5f))

    @Test fun sideSlidesAlongItsNeighbours() {
        val cut = Sheet(Quad.FULL).sideMoved(3, Corner(0.25f, 0.5f))
        near(cut.topLeft, Corner(0.25f, 0f)); near(cut.bottomLeft, Corner(0.25f, 1f)); near(cut.topRight, Corner(1f, 0f))
    }

    @Test fun sideCannotCrossTheOppositeOne() = assertTrue(Sheet(Quad.FULL).sideMoved(0, Corner(0.5f, 2f)).isValid())

    @Test fun a4PaperKeepsItsCorners() = assertEquals(tilted, tilted.toA4(3000, 4000))

    @Test fun otherShapesGetAnA4FrameInsideThePhoto() {
        val receipt = Quad(Corner(0.7f, 0.1f), Corner(0.95f, 0.1f), Corner(0.95f, 0.9f), Corner(0.7f, 0.9f))
        val wide = Quad(Corner(0.1f, 0.4f), Corner(0.9f, 0.4f), Corner(0.9f, 0.6f), Corner(0.1f, 0.6f))
        for ((quad, expected) in listOf(receipt to 210f / 297f, Quad.FULL to 210f / 297f, wide to 297f / 210f)) {
            val frame = quad.toA4(3000, 4000)
            assertTrue("$frame", frame.isValid())
            assertEquals(expected, ratio(frame), 0.001f)
        }
    }
}
