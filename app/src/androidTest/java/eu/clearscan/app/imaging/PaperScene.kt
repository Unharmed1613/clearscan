package eu.clearscan.app.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.testing.projectSheet
import java.io.File
import java.util.Random
import kotlin.math.roundToInt

/** An invented letter on a table, photographed at an angle. Drawn without OpenCV, so it checks OpenCV's results independently. */
data class PaperScene(
    val background: Int,
    val paper: Int = 235,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val rotate: Float = 0f,
    val shadow: Boolean = false,
    val text: Boolean = true,
    val logoBox: Boolean = false,
    val stamp: Boolean = false,
    val header: Boolean = false,
    val headerText: Boolean = false,
    val yellowBox: Boolean = false,
    val noise: Int = 3,
    val fill: Float = 0.7f,
) {
    fun quad(width: Int, height: Int): Quad = projectSheet(tiltX, tiltY, rotate, width, height, fill = fill)

    fun render(width: Int, height: Int): Pair<GrayImage, Quad> = bitmap(width, height).toGray() to quad(width, height)

    fun bitmap(width: Int, height: Int): Bitmap {
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.drawColor(Color.rgb(background, background, background))
        val sheet = sheet()
        val target = quad(width, height).corners.flatMap { listOf(it.x * width, it.y * height) }.toFloatArray()
        val w = sheet.width.toFloat(); val h = sheet.height.toFloat()
        val matrix = Matrix().apply { check(setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, target, 0, 4)) }
        canvas.drawBitmap(sheet, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        if (shadow) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply {
                shader = LinearGradient(0f, 0f, width.toFloat(), height * 0.4f, Color.WHITE, Color.rgb(165, 165, 165), Shader.TileMode.CLAMP)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
            })
        }
        if (noise > 0) addNoise(image)
        return image
    }

    /** Saves the scene as a camera would: pixels as the sensor sees them plus an EXIF orientation. */
    fun savePhoto(file: File, width: Int, height: Int, quality: Int = 95): Quad {
        file.outputStream().use { bitmap(width, height).compress(Bitmap.CompressFormat.JPEG, quality, it) }
        return quad(width, height)
    }

    private fun sheet(): Bitmap {
        val s = Bitmap.createBitmap(210 * PX, 297 * PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(s)
        c.drawColor(Color.rgb(paper, paper, paper))
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(40, 40, 40); textSize = 5f * PX }
        if (header) c.drawRect(0f, 0f, 210f * PX, (if (headerText) 22f else 45f) * PX, Paint().apply { color = Color.rgb(15, 48, 74) })
        if (headerText) c.drawText("Stadtwerke Musterhausen", 15f * PX, 13f * PX, Paint(ink).apply { color = Color.WHITE; textSize = 8f * PX; isFakeBoldText = true })
        if (yellowBox) c.drawRect(30f * PX, 245f * PX, 110f * PX, 285f * PX, Paint().apply { color = Color.rgb(235, 215, 110) })
        if (text) {
            c.drawText("Musteramt Beispielstadt", 20f * PX, 55f * PX, ink)
            for (line in 0 until 18) c.drawText("Sehr geehrte Damen und Herren, dies ist Zeile $line des Briefes.", 20f * PX, (95f + line * 8) * PX, ink)
        }
        if (logoBox) {
            val frame = Paint(ink).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f * PX }
            c.drawRect(25f * PX, 60f * PX, 185f * PX, 240f * PX, frame)
        }
        if (stamp) c.drawRect(STAMP_MM[0] * PX, STAMP_MM[1] * PX, STAMP_MM[2] * PX, STAMP_MM[3] * PX, Paint().apply { color = Color.rgb(200, 40, 50) })
        return s
    }

    private fun addNoise(image: Bitmap) {
        val random = Random(7)
        val row = IntArray(image.width)
        for (y in 0 until image.height) {
            image.getPixels(row, 0, image.width, 0, y, image.width, 1)
            for (x in row.indices) {
                val n = random.nextInt(2 * noise + 1) - noise
                val p = row[x]
                fun channel(v: Int) = (v + n).coerceIn(0, 255)
                row[x] = Color.rgb(channel(Color.red(p)), channel(Color.green(p)), channel(Color.blue(p)))
            }
            image.setPixels(row, 0, image.width, 0, y, image.width, 1)
        }
    }

    companion object {
        private const val PX = 8
        val STAMP_MM = floatArrayOf(140f, 250f, 152f, 262f)
    }
}

fun Bitmap.toGray(): GrayImage {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    val bytes = ByteArray(pixels.size) {
        val p = pixels[it]
        (0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)).roundToInt().toByte()
    }
    return GrayImage(bytes, width, height, width)
}
