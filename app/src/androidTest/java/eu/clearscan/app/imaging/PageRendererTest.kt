package eu.clearscan.app.imaging

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearscan.app.core.geometry.Corner
import eu.clearscan.app.core.geometry.PageFormat
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.core.pdf.PageImage
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.PageFilter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.math.abs

class PageRendererTest {
    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "renderer-test").apply { mkdirs() }
    private val renderer = PageRenderer()

    @After fun cleanUp() { dir.deleteRecursively() }

    private fun photo(scene: PaperScene, width: Int = 1500, height: Int = 2000): Pair<File, DraftPage> {
        val file = File(dir, "p.jpg")
        val quad = scene.savePhoto(file, width, height)
        return file to DraftPage("p", file.name, width, height, quad)
    }

    private fun RenderedPage.bitmap(): Bitmap = (image as PageImage.Jpeg).bytes.let { BitmapFactory.decodeByteArray(it, 0, it.size) }

    private fun luma(p: Int) = (Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114) / 1000

    /** All brightness values in a part of the page (shares of width and height), sorted. */
    private fun Bitmap.tones(left: Float, top: Float, right: Float, bottom: Float): List<Int> {
        val x0 = (left * width).toInt(); val y0 = (top * height).toInt()
        val w = (right * width).toInt() - x0; val h = (bottom * height).toInt() - y0
        val px = IntArray(w * h).also { getPixels(it, 0, w, x0, y0, w, h) }
        return px.map(::luma).sorted()
    }

    @Test fun exifRotatedPhotoIsUpright() {
        val scene = PaperScene(60, tiltX = 10f, header = true)
        val upright = scene.bitmap(1500, 2000)
        // Orientation 6: the viewer has to turn the stored pixels 90 degrees clockwise.
        val stored = Bitmap.createBitmap(upright, 0, 0, 1500, 2000, Matrix().apply { postRotate(-90f) }, true)
        val file = File(dir, "exif.jpg")
        file.outputStream().use { stored.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() }

        assertEquals(1500 to 2000, renderer.uprightSize(file))
        val luma = renderer.luma(file)
        assertTrue("${luma.width} x ${luma.height}", luma.height > luma.width)
        val found = OpenCvDocumentDetector().detect(luma)!!
        found.corners.zip(scene.quad(1500, 2000).corners).forEach { (a, b) ->
            assertEquals(b.x, a.x, 0.015f); assertEquals(b.y, a.y, 0.015f)
        }
        val page = renderer.render(file, DraftPage("e", file.name, 1500, 2000, found)).bitmap()
        assertTrue("header on top", page.tones(0.3f, 0.03f, 0.7f, 0.1f).let { it[it.size / 2] } < 120)
        assertTrue("paper below", page.tones(0.3f, 0.9f, 0.7f, 0.97f).let { it[it.size / 2] } > 240)
    }

    @Test fun a4At200Dpi() {
        val (file, page) = photo(PaperScene(60, tiltX = 10f), 3000, 4000)
        val image = renderer.render(file, page).image
        assertEquals(1654f, image.width.toFloat(), 1f); assertEquals(2339f, image.height.toFloat(), 1f)
    }

    @Test fun smallPhotoIsNotUpscaled() {
        val (file, page) = photo(PaperScene(60), 750, 1000)
        val paperWidth = (page.quad.topRight.x - page.quad.topLeft.x) * 750
        val image = renderer.render(file, page).image
        assertTrue("${image.width} > $paperWidth", image.width <= paperWidth + 1)
        assertTrue("${image.width} much smaller than $paperWidth", image.width >= paperWidth * 0.95f)
    }

    @Test fun colorRemovesShadow() {
        val (file, page) = photo(PaperScene(60, shadow = true))
        val result = renderer.render(file, page).bitmap()
        for (x in 0..1) for (y in 0..1) {
            val tones = result.tones(x * 0.5f, y * 0.5f, x * 0.5f + 0.5f, y * 0.5f + 0.5f)
            assertTrue("quadrant $x $y: median ${tones[tones.size / 2]}", tones[tones.size / 2] >= 245)
        }
        assertTrue("ink", result.tones(0.1f, 0.3f, 0.8f, 0.7f).let { it[it.size / 100] } <= 90)
    }

    @Test fun redStampStaysRed() {
        val (file, page) = photo(PaperScene(60, stamp = true, shadow = true))
        val result = renderer.render(file, page).bitmap()
        val s = PaperScene.STAMP_MM
        val p = result.getPixel(((s[0] + s[2]) / 2 / 210 * result.width).toInt(), ((s[1] + s[3]) / 2 / 297 * result.height).toInt())
        assertTrue("${Color.red(p)} ${Color.green(p)}", Color.red(p) - Color.green(p) >= 60)
    }

    @Test fun darkHeaderStaysDark() {
        val (file, page) = photo(PaperScene(130, header = true))
        for (filter in listOf(PageFilter.COLOR, PageFilter.GRAY)) {
            val tones = renderer.render(file, page.copy(filter = filter)).bitmap().tones(0.2f, 0.02f, 0.8f, 0.12f)
            assertTrue("$filter ${tones[tones.size / 2]}", tones[tones.size / 2] < 120)
        }
    }

    @Test fun darkHeaderHasNoPatchAroundItsText() {
        for (shadow in listOf(false, true)) {
            val (file, page) = photo(PaperScene(130, header = true, headerText = true, shadow = shadow))
            val result = renderer.render(file, page).bitmap()
            // Right below the text, against the same strip far from it.
            fun tone(left: Float) = result.tones(left, 0.055f, left + 0.15f, 0.067f).let { it[it.size / 2] }
            assertTrue("shadow $shadow: ${tone(0.15f)} ${tone(0.8f)}", abs(tone(0.15f) - tone(0.8f)) <= 15)
        }
    }

    @Test fun lightColouredAreaKeepsItsColour() {
        val (file, page) = photo(PaperScene(60, yellowBox = true, shadow = true))
        val result = renderer.render(file, page).bitmap()
        val p = result.getPixel((70f / 210 * result.width).toInt(), (265f / 297 * result.height).toInt())
        assertTrue("${Color.red(p)} ${Color.green(p)} ${Color.blue(p)}", Color.red(p) - Color.blue(p) >= 60)
    }

    @Test fun noTableAtTheEdges() {
        val (file, page) = photo(PaperScene(20, text = false, rotate = 2f), 3000, 4000)
        // The corners are never perfect: 3 pixels too far out on every side.
        val q = page.quad
        val loose = Quad(
            Corner(q.topLeft.x - 0.001f, q.topLeft.y - 0.00075f), Corner(q.topRight.x + 0.001f, q.topRight.y - 0.00075f),
            Corner(q.bottomRight.x + 0.001f, q.bottomRight.y + 0.00075f), Corner(q.bottomLeft.x - 0.001f, q.bottomLeft.y + 0.00075f),
        )
        val result = renderer.render(file, page.copy(quad = loose)).bitmap()
        val w = result.width; val h = result.height
        val edge = (0 until h).flatMap { listOf(result.getPixel(0, it), result.getPixel(w - 1, it)) } + (0 until w).flatMap { listOf(result.getPixel(it, 0), result.getPixel(it, h - 1)) }
        assertTrue("${edge.map(::luma).min()}", edge.map(::luma).min() > 200)
    }

    @Test fun blackWhiteIsBilevel() {
        val (file, page) = photo(PaperScene(60, shadow = true, header = true))
        val image = renderer.render(file, page.copy(filter = PageFilter.BLACK_WHITE)).image as PageImage.Bilevel
        val stride = (image.width + 7) / 8
        assertEquals(stride * image.height, image.packed.size)
        fun white(x: Float, y: Float): Boolean {
            val px = (x * image.width).toInt(); val py = (y * image.height).toInt()
            return image.packed[py * stride + px / 8].toInt() shr (7 - px % 8) and 1 == 1
        }
        assertTrue("paper", white(0.5f, 0.93f)); assertTrue("dark header", !white(0.5f, 0.07f))
    }

    @Test fun grayIsOneChannelJpeg() {
        val (file, page) = photo(PaperScene(60, stamp = true))
        val image = renderer.render(file, page.copy(filter = PageFilter.GRAY)).image as PageImage.Jpeg
        assertTrue(image.gray)
        assertEquals(1, jpegComponents(image.bytes))
        assertEquals(3, jpegComponents((renderer.render(file, page).image as PageImage.Jpeg).bytes))
    }

    @Test fun noneKeepsTones() {
        val (file, page) = photo(PaperScene(60, paper = 200))
        val tones = renderer.render(file, page.copy(filter = PageFilter.NONE)).bitmap().tones(0.2f, 0.85f, 0.8f, 0.95f)
        assertTrue("${tones[tones.size / 2]}", abs(tones[tones.size / 2] - 200) <= 5)
    }

    @Test fun rotationTurnsThePage() {
        val (file, page) = photo(PaperScene(60, header = true))
        val result = renderer.render(file, page.copy(rotation = 90))
        assertEquals(297f, result.plan.widthMm, 0f); assertEquals(210f, result.plan.heightMm, 0f)
        assertTrue(result.image.width > result.image.height)
        // Turned clockwise, the header ends up on the right.
        val tones = result.bitmap().tones(0.9f, 0.3f, 0.98f, 0.7f)
        assertTrue("${tones[tones.size / 2]}", tones[tones.size / 2] < 120)
    }

    @Test fun colorPageStaysBelow1MB() {
        val (file, page) = photo(PaperScene(60, noise = 25), 3000, 4000)
        val size = (renderer.render(file, page).image as PageImage.Jpeg).bytes.size
        assertTrue("$size", size <= 1_000_000)
    }

    @Test fun outputHasNoExif() {
        val (file, page) = photo(PaperScene(60))
        ExifInterface(file).apply { setAttribute(ExifInterface.TAG_MODEL, "Secret Phone"); setLatLong(53.1, 8.8); saveAttributes() }
        val bytes = (renderer.render(file, page).image as PageImage.Jpeg).bytes
        val exif = ExifInterface(ByteArrayInputStream(bytes))
        assertEquals(null, exif.latLong); assertEquals(null, exif.getAttribute(ExifInterface.TAG_MODEL))
        assertTrue("Secret Phone" !in String(bytes, Charsets.ISO_8859_1))
    }

    @Test fun previewShowsThePageWithMargins() {
        val (file, page) = photo(PaperScene(60))
        val narrow = page.copy(quad = Quad(page.quad.topLeft, page.quad.topLeft.copy(x = 0.45f), page.quad.bottomLeft.copy(x = 0.45f), page.quad.bottomLeft))
        val a4 = renderer.preview(file, narrow.copy(format = PageFormat.A4), 800)
        assertEquals(800, a4.height); assertEquals(566f, a4.width.toFloat(), 1f)
        assertEquals(Color.WHITE, a4.getPixel(3, 400))
        val original = renderer.preview(file, narrow.copy(format = PageFormat.ORIGINAL), 800)
        assertTrue(original.width < 400)
    }

    /** Number of colour channels from the JPEG frame header. */
    private fun jpegComponents(b: ByteArray): Int {
        var i = 2
        while (true) {
            val marker = b[i + 1].toInt() and 0xFF
            if (marker in 0xC0..0xC2) return b[i + 9].toInt()
            i += 2 + ((b[i + 2].toInt() and 0xFF) shl 8 or (b[i + 3].toInt() and 0xFF))
        }
    }
}
