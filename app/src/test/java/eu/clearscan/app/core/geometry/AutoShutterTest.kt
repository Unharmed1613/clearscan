package eu.clearscan.app.core.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoShutterTest {
    private val shutter = AutoShutter()
    private var now = 10_000L
    private fun sheet(by: Float = 0f) = Quad(Corner(0.1f + by, 0.1f), Corner(0.7f + by, 0.1f), Corner(0.7f + by, 0.9f), Corner(0.1f + by, 0.9f))

    /** Photos taken while [quad] is seen for [millis], ten frames per second. */
    private fun photos(millis: Long, quad: (Int) -> Quad?): Int =
        (0 until (millis / 100).toInt()).count { i -> now += 100; shutter.next(quad(i), now) == 1f }

    @Test fun stillSheetIsTakenOnceAfterOneSecond() {
        assertEquals(0, photos(1000) { sheet() })
        assertEquals(1, photos(5000) { sheet() })
    }

    @Test fun progressGrows() {
        val steps = List(10) { now += 100; shutter.next(sheet(), now) }
        assertEquals(steps.sorted(), steps); assertTrue(steps.last() in 0.8f..0.99f)
    }

    @Test fun tremblingHandIsStillEnough() = assertEquals(1, photos(2000) { sheet(if (it % 2 == 0) 0f else 0.01f) })
    @Test fun movingPhoneTakesNothing() = assertEquals(0, photos(3000) { sheet(it * 0.008f) })
    @Test fun emptyTableTakesNothing() = assertEquals(0, photos(5000) { null })

    @Test fun cutOffSheetIsNotTaken() =
        assertEquals(0, photos(3000) { Quad(Corner(0f, 0.1f), Corner(0.7f, 0.1f), Corner(0.7f, 0.9f), Corner(0f, 0.9f)) })

    @Test fun nextSheetIsTakenAfterTheFirstWasGone() {
        photos(2000) { sheet() }
        photos(300) { null }
        assertEquals("short gap", 0, photos(3000) { sheet() })
        photos(1000) { null }
        assertEquals(1, photos(2000) { sheet() })
    }

    @Test fun clearlyMovedFrameIsTakenAgain() {
        photos(2000) { sheet() }
        assertEquals(1, photos(2000) { sheet(0.2f) })
    }

    @Test fun reopenedCameraDoesNotTakeTheSameSheetAgain() {
        photos(2000) { sheet() }
        now += 20_000
        assertEquals(0, photos(3000) { sheet(0.2f) })
    }

    @Test fun reopenedCameraStartsCountingAnew() {
        photos(800) { sheet() }
        now += 20_000
        assertEquals(0, photos(900) { sheet() })
    }

    @Test fun manualPhotoCountsToo() {
        shutter.photoTaken()
        assertEquals(0, photos(3000) { sheet() })
    }

    @Test fun deletedPageMayBeTakenAgain() {
        photos(2000) { sheet() }
        shutter.allowSameSheet()
        assertEquals(1, photos(2000) { sheet() })
    }
}
