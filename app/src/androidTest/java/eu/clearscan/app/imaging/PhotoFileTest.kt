package eu.clearscan.app.imaging

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearscan.app.freshDir
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class PhotoFileTest {
    private val dir = freshDir("photo-file-test")
    private val photo = File(dir, "photo.jpg")
    private val renderer = PageRenderer()

    private fun write(bitmap: Bitmap, format: Bitmap.CompressFormat) = photo.outputStream().use { bitmap.compress(format, 95, it) }

    private fun turn(orientation: Int) = ExifInterface(photo).run { setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString()); saveAttributes() }

    private fun assertJpeg() {
        val start = photo.inputStream().use { input -> ByteArray(3).also { input.read(it) } }
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()), start)
        assertEquals(listOf(photo.name), dir.list()!!.toList())
    }

    @Test fun ordinaryJpegStaysByteForByte() {
        write(PaperScene(60).bitmap(900, 1200), Bitmap.CompressFormat.JPEG); turn(ExifInterface.ORIENTATION_ROTATE_90)
        val before = photo.readBytes()
        makeReadable(photo)
        assertArrayEquals(before, photo.readBytes())
    }

    @Test fun pngAndWebpBecomeJpeg() {
        @Suppress("DEPRECATION")
        for (format in listOf(Bitmap.CompressFormat.PNG, Bitmap.CompressFormat.WEBP)) {
            write(PaperScene(60).bitmap(300, 400), format)
            makeReadable(photo)
            assertJpeg(); assertEquals(300 to 400, renderer.uprightSize(photo))
        }
    }

    @Test fun transparentBecomesWhite() {
        write(Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888), Bitmap.CompressFormat.PNG)
        makeReadable(photo)
        val pixel = BitmapFactory.decodeFile(photo.path).getPixel(100, 150)
        assertTrue(Integer.toHexString(pixel), minOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)) >= 250)
    }

    @Test fun hugePhotoIsReduced() {
        val huge = Bitmap.createBitmap(8000, 6000, Bitmap.Config.RGB_565).apply { eraseColor(Color.LTGRAY) }
        write(huge, Bitmap.CompressFormat.JPEG); huge.recycle(); turn(ExifInterface.ORIENTATION_ROTATE_90)
        makeReadable(photo)
        val (width, height) = renderer.uprightSize(photo)
        assertJpeg(); assertTrue("$width x $height", width.toLong() * height <= 24_000_000)
        assertEquals(0.75f, width.toFloat() / height, 0.01f)
    }

    @Test fun textIsRefused() {
        photo.writeText("no picture")
        try { makeReadable(photo); fail() } catch (_: IOException) { }
    }

    @Test fun heicStaysUpright() {
        assumeTrue(Build.VERSION.SDK_INT >= 28)
        InstrumentationRegistry.getInstrumentation().context.assets.open("portrait.heic").use { input -> photo.outputStream().use { input.copyTo(it) } }
        makeReadable(photo)
        assertJpeg(); assertEquals(600 to 800, renderer.uprightSize(photo))
        val image = renderer.photo(photo, 800)
        assertTrue(Color.red(image.getPixel(300, 40)) < 60); assertTrue(Color.red(image.getPixel(300, 700)) > 230)
    }
}
