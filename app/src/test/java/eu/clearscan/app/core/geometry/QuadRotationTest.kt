package eu.clearscan.app.core.geometry

import eu.clearscan.app.testing.projectSheet
import org.junit.Assert.assertEquals
import org.junit.Test

class QuadRotationTest {
    private val quad = projectSheet(10f, 5f, 3f, 3000, 4000)

    @Test fun quarterTurnMovesBottomLeftToTopLeft() {
        val turned = quad.rotated(90)
        assertEquals(1 - quad.bottomLeft.y, turned.topLeft.x, 1e-6f)
        assertEquals(quad.bottomLeft.x, turned.topLeft.y, 1e-6f)
    }

    @Test fun turningBackGivesTheSameCorners() {
        for (degrees in listOf(0, 90, 180, 270)) {
            val back = quad.rotated(degrees).rotated((360 - degrees) % 360)
            quad.corners.zip(back.corners).forEach { (a, b) -> assertEquals(a.x, b.x, 1e-5f); assertEquals(a.y, b.y, 1e-5f) }
        }
    }

    @Test fun fullStaysFull() = listOf(90, 180, 270).forEach { assertEquals(Quad.FULL, Quad.FULL.rotated(it)) }
}
