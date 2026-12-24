package eu.clearscan.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearscan.app.core.geometry.MmRect
import eu.clearscan.app.core.geometry.PagePlan
import eu.clearscan.app.core.pdf.PageImage
import eu.clearscan.app.core.pdf.PdfWriter
import java.io.ByteArrayOutputStream
import java.io.File

/** A page of this size, filled by one picture. */
fun sheet(widthMm: Float, heightMm: Float) = PagePlan(widthMm, heightMm, MmRect(0f, 0f, widthMm, heightMm), suggestOriginal = false)

/** Writes a PDF with a pattern on every page, so that sizes and cut-outs can be compared. */
fun testPdf(file: File, vararg pages: PagePlan) {
    val image = Bitmap.createBitmap(200, 280, Bitmap.Config.ARGB_8888)
    Canvas(image).apply {
        drawColor(Color.WHITE)
        for (i in 0 until 10) drawCircle(20f + i * 17, 20f + i * 26, 14f, Paint().apply { color = Color.rgb(25 * i, 120, 250 - 25 * i) })
    }
    val jpeg = ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    PdfWriter(file.outputStream().buffered()).use { pdf ->
        pages.forEach { pdf.addPage(it, PageImage.Jpeg(jpeg, 200, 280, gray = false)) }
    }
}

/** Copies a file from the assets of the test app. */
fun asset(name: String, dir: File): File = File(dir, name).also { file ->
    InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { from -> file.outputStream().use { from.copyTo(it) } }
}

fun File.descriptor(): ParcelFileDescriptor = ParcelFileDescriptor.open(this, ParcelFileDescriptor.MODE_READ_ONLY)
