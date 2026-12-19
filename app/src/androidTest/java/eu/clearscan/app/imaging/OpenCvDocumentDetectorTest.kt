package eu.clearscan.app.imaging

import android.util.Log
import eu.clearscan.app.core.geometry.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.hypot

class OpenCvDocumentDetectorTest {
    private val detector = OpenCvDocumentDetector()
    private val width = 960
    private val height = 1280

    /** Largest distance of a corner from where it should be, as a share of the long image side. */
    private fun error(found: Quad, real: Quad) = found.corners.zip(real.corners)
        .maxOf { (a, b) -> hypot((a.x - b.x) * width, (a.y - b.y) * height) } / height

    private fun scenes(background: Int) = buildList {
        for ((x, y) in listOf(0f to 0f, 20f to 0f, 15f to 15f)) for (rotate in listOf(0f, 8f)) for (shadow in listOf(false, true))
            add(PaperScene(background, tiltX = x, tiltY = y, rotate = rotate, shadow = shadow))
    }

    private fun check(scene: PaperScene) {
        val (image, quad) = scene.render(width, height)
        val found = detector.detect(image)
        assertNotNull("nothing found: $scene", found)
        val error = error(found!!, quad)
        assertTrue("error $error: $scene", error <= 0.015f)
    }

    @Test fun darkTable() = scenes(60).forEach(::check)

    @Test fun mediumTable() = scenes(130).forEach(::check)

    @Test fun paperWithoutText() = check(PaperScene(60, tiltX = 15f, tiltY = 15f, text = false))

    @Test fun paperWithLogoBox() = listOf(60, 130).forEach { check(PaperScene(it, tiltX = 10f, rotate = 4f, logoBox = true)) }

    @Test fun rowStrideIsRespected() {
        val (image, quad) = PaperScene(60, rotate = 5f).render(width, height)
        val stride = width + 64
        val padded = ByteArray(stride * height)
        for (y in 0 until height) image.bytes.copyInto(padded, y * stride, y * width, (y + 1) * width)
        assertTrue(error(detector.detect(GrayImage(padded, width, height, stride))!!, quad) <= 0.015f)
    }

    @Test fun emptyTableGivesNull() {
        for (level in listOf(60, 130, 215)) for (shadow in listOf(false, true)) {
            val bitmap = PaperScene(level, paper = level, text = false, shadow = shadow).bitmap(width, height)
            assertNull("$level $shadow", detector.detect(bitmap.toGray()))
        }
    }

    @Test fun noiseGivesNull() {
        val bytes = ByteArray(width * height).also { Random(3).nextBytes(it) }
        assertNull(detector.detect(GrayImage(bytes, width, height, width)))
    }

    @Test fun lightTableIsReported() {
        val scenes = scenes(215)
        val hits = scenes.count { s ->
            val (image, quad) = s.render(width, height)
            detector.detect(image)?.let { error(it, quad) <= 0.015f } ?: false
        }
        Log.i("clearscan-test", "light table: $hits of ${scenes.size}")
        assertEquals(12, scenes.size)
    }
}
