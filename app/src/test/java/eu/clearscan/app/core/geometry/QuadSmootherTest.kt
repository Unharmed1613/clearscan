package eu.clearscan.app.core.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuadSmootherTest {
    private fun shifted(by: Float) = Quad(Corner(0.1f + by, 0.1f), Corner(0.8f + by, 0.1f), Corner(0.8f + by, 0.9f), Corner(0.1f + by, 0.9f))

    @Test fun smootherHoldsShortGapsOnly() {
        val s = QuadSmoother()
        val q = shifted(0f)
        assertEquals(q, s.next(q, 1000))
        assertEquals(q, s.next(null, 1200))
        assertNull(s.next(null, 1400))
    }

    @Test fun smallJitterIsDampened() {
        val s = QuadSmoother()
        s.next(shifted(0f), 0)
        val x = s.next(shifted(0.01f), 50)!!.topLeft.x
        assertTrue("$x", x > 0.1f && x < 0.11f)
    }

    @Test fun largeMoveIsFollowedAtOnce() {
        val s = QuadSmoother()
        s.next(shifted(0f), 0)
        assertEquals(shifted(0.15f), s.next(shifted(0.15f), 50))
    }
}
