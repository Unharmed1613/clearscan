package eu.clearscan.app.core.pdf

import eu.clearscan.app.core.geometry.PagePlan
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.OutputStream
import java.util.Locale
import java.util.zip.DeflaterOutputStream

sealed interface PageImage {
    val width: Int
    val height: Int

    class Jpeg(val bytes: ByteArray, override val width: Int, override val height: Int, val gray: Boolean) : PageImage

    /** 1 bit per pixel, 1 = white, rows padded to whole bytes. */
    class Bilevel(val packed: ByteArray, override val width: Int, override val height: Int) : PageImage
}

/**
 * Writes a PDF 1.4 with one image per page. Every page goes to [out] at once and only its position is kept,
 * so the number of pages does not cost memory. Writes no metadata.
 */
class PdfWriter(private val out: OutputStream) : Closeable {
    private var position = 0L
    private val offsets = mutableMapOf<Int, Long>()
    private val pages = mutableListOf<Int>()
    private var nextObject = PAGES + 1
    private var closed = false

    init {
        text("%PDF-1.4\n")
        // Marks the file as binary for tools that guess from the first bytes.
        bytes(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))
    }

    fun addPage(plan: PagePlan, image: PageImage) {
        val page = nextObject++
        val content = nextObject++
        val picture = nextObject++
        val box = plan.image
        val bottom = plan.heightMm - box.top - box.height
        val draw = "q ${pt(box.width)} 0 0 ${pt(box.height)} ${pt(box.left)} ${pt(bottom)} cm /Im0 Do Q\n"
        startObject(page)
        text(
            "<< /Type /Page /Parent $PAGES 0 R /MediaBox [0 0 ${pt(plan.widthMm)} ${pt(plan.heightMm)}] " +
                "/Resources << /XObject << /Im0 $picture 0 R >> >> /Contents $content 0 R >>\nendobj\n",
        )
        stream(content, "", draw.toByteArray(Charsets.US_ASCII))
        val size = "/Type /XObject /Subtype /Image /Width ${image.width} /Height ${image.height}"
        when (image) {
            is PageImage.Jpeg -> {
                val space = if (image.gray) "/DeviceGray" else "/DeviceRGB"
                stream(picture, "$size /ColorSpace $space /BitsPerComponent 8 /Filter /DCTDecode", image.bytes)
            }
            is PageImage.Bilevel ->
                stream(picture, "$size /ColorSpace /DeviceGray /BitsPerComponent 1 /Filter /FlateDecode", deflate(image.packed))
        }
        pages += page
    }

    override fun close() {
        if (closed) return
        closed = true
        out.use {
            startObject(CATALOG)
            text("<< /Type /Catalog /Pages $PAGES 0 R >>\nendobj\n")
            startObject(PAGES)
            text("<< /Type /Pages /Count ${pages.size} /Kids [${pages.joinToString(" ") { p -> "$p 0 R" }}] >>\nendobj\n")
            val table = position
            text("xref\n0 $nextObject\n0000000000 65535 f \n")
            for (id in 1 until nextObject) text(String.format(Locale.ROOT, "%010d 00000 n \n", offsets.getValue(id)))
            text("trailer\n<< /Size $nextObject /Root $CATALOG 0 R >>\nstartxref\n$table\n%%EOF\n")
        }
    }

    private fun startObject(id: Int) {
        offsets[id] = position
        text("$id 0 obj\n")
    }

    private fun stream(id: Int, dictionary: String, data: ByteArray) {
        startObject(id)
        text("<< $dictionary /Length ${data.size} >>\nstream\n")
        bytes(data)
        text("\nendstream\nendobj\n")
    }

    private fun deflate(data: ByteArray) =
        ByteArrayOutputStream().also { buffer -> DeflaterOutputStream(buffer).use { it.write(data) } }.toByteArray()

    private fun pt(mm: Float) = String.format(Locale.ROOT, "%.3f", mm * 72 / 25.4)

    private fun text(s: String) = bytes(s.toByteArray(Charsets.US_ASCII))

    private fun bytes(data: ByteArray) {
        out.write(data)
        position += data.size
    }

    private companion object {
        const val CATALOG = 1
        const val PAGES = 2
    }
}
