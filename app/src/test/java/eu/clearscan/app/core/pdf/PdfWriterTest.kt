package eu.clearscan.app.core.pdf

import eu.clearscan.app.core.geometry.PageFormat
import eu.clearscan.app.core.geometry.planPage
import org.apache.pdfbox.Loader
import org.apache.pdfbox.cos.COSName
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.rendering.PDFRenderer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.Locale
import javax.imageio.ImageIO

class PdfWriterTest {
    private val a4 = planPage(PageFormat.A4, 0.707f)

    private fun jpeg(width: Int = 70, height: Int = 99, color: Color = Color.BLUE): PageImage.Jpeg {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        img.createGraphics().apply { this.color = color; fillRect(0, 0, width, height); dispose() }
        return PageImage.Jpeg(ByteArrayOutputStream().also { ImageIO.write(img, "jpg", it) }.toByteArray(), width, height, gray = false)
    }

    private fun pdf(write: PdfWriter.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { out -> PdfWriter(out).use { it.write() } }.toByteArray()

    private fun <T> read(bytes: ByteArray, check: (PDDocument) -> T): T = Loader.loadPDF(bytes).use(check)

    private fun image(doc: PDDocument, page: Int = 0): PDImageXObject {
        val res = doc.getPage(page).resources
        return res.getXObject(res.xObjectNames.single()) as PDImageXObject
    }

    @Test fun a4PageSize() = read(pdf { addPage(a4, jpeg()) }) {
        assertEquals(595.28f, it.getPage(0).mediaBox.width, 0.1f)
        assertEquals(841.89f, it.getPage(0).mediaBox.height, 0.1f)
    }

    @Test fun numbersDoNotDependOnTheLocale() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try { a4PageSize() } finally { Locale.setDefault(before) }
    }

    @Test fun jpegBytesAreUntouched() {
        val jpeg = jpeg()
        read(pdf { addPage(a4, jpeg) }) {
            val stream = image(it).cosObject
            assertEquals(COSName.DCT_DECODE, stream.getDictionaryObject(COSName.FILTER))
            assertArrayEquals(jpeg.bytes, stream.createRawInputStream().use { s -> s.readBytes() })
        }
    }

    @Test fun bilevelRoundTrip() {
        val rows = listOf("1011001110", "0000000001", "1111111110")
        val packed = rows.flatMap { it.padEnd(16, '0').chunked(8) }.map { it.toInt(2).toByte() }.toByteArray()
        read(pdf { addPage(a4, PageImage.Bilevel(packed, 10, 3)) }) {
            val img = image(it).image
            val seen = (0 until 3).map { y -> (0 until 10).joinToString("") { x -> if (img.getRGB(x, y) and 0xFF > 127) "1" else "0" } }
            assertEquals(rows, seen)
        }
    }

    @Test fun marginsStayWhite() = read(pdf { addPage(planPage(PageFormat.A4, 0.35f), jpeg(35, 100)) }) {
        val page = PDFRenderer(it).renderImageWithDPI(0, 72f)
        assertEquals(Color.WHITE.rgb, page.getRGB(2, 2))
        val middle = Color(page.getRGB(page.width / 2, page.height / 2))
        assertTrue("$middle", middle.blue > 200 && middle.red < 60)
    }

    @Test fun threePagesInOrder() {
        val colors = listOf(Color.RED, Color.GREEN, Color.BLUE)
        read(pdf { colors.forEach { addPage(a4, jpeg(color = it)) } }) {
            assertEquals(3, it.numberOfPages)
            colors.forEachIndexed { i, c ->
                val seen = Color(image(it, i).image.getRGB(20, 20))
                assertTrue("$i $seen", kotlin.math.abs(seen.red - c.red) < 12 && kotlin.math.abs(seen.green - c.green) < 12 && kotlin.math.abs(seen.blue - c.blue) < 12)
            }
        }
    }

    @Test fun noMetadata() = read(pdf { addPage(a4, jpeg()) }) {
        assertTrue(it.documentInformation.cosObject.keySet().isEmpty())
        assertNull(it.documentCatalog.metadata)
    }
}
