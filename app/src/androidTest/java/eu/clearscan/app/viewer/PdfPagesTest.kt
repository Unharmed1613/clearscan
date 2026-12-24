package eu.clearscan.app.viewer

import android.graphics.Color
import android.os.Build
import androidx.compose.ui.unit.IntRect
import eu.clearscan.app.asset
import eu.clearscan.app.descriptor
import eu.clearscan.app.freshDir
import eu.clearscan.app.sheet
import eu.clearscan.app.testPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class PdfPagesTest {
    private val dir = freshDir("pages-test")

    private fun <T> open(file: File, password: String? = null, block: suspend (PdfPages) -> T): T =
        runBlocking { PdfPages.open(file.descriptor(), password).use { block(it) } }

    private fun problem(name: String, password: String? = null): PdfProblem? =
        try { open(asset(name, dir), password) { null } } catch (e: PdfProblem) { e }

    @Test fun countsAndMeasuresMixedPages() {
        val file = File(dir, "mixed.pdf")
        testPdf(file, sheet(210f, 297f), sheet(297f, 210f), sheet(80f, 200f))
        open(file) { pages ->
            assertEquals(3, pages.count)
            listOf(210f / 297, 297f / 210, 80f / 200).forEachIndexed { i, ratio ->
                val size = pages.size(i)
                assertEquals(ratio, size.width.toFloat() / size.height, ratio * 0.01f)
            }
        }
    }

    @Test fun rendersFromSeveralCoroutines() = open(asset("three.pdf", dir)) { pages ->
        val widths = runBlocking(Dispatchers.Default) { List(20) { async { pages.render(it % 3, 200).width } }.awaitAll() }
        assertEquals(List(20) { 200 }, widths)
    }

    @Test fun regionMatchesTheWholePage() {
        val file = File(dir, "region.pdf")
        testPdf(file, sheet(210f, 297f))
        open(file) { pages ->
            val whole = pages.render(0, 800)
            val part = pages.render(0, 800, IntRect(100, 100, 200, 200))
            assertEquals(100, part.width); assertEquals(100, part.height)
            val tones = HashSet<Int>()
            for (y in 0 until 100) for (x in 0 until 100) {
                val a = whole.getPixel(x + 100, y + 100); val b = part.getPixel(x, y)
                tones += b
                val off = maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b)))
                assertTrue("$x,$y differs by $off", off <= 2)
            }
            assertTrue("the cut-out shows part of the pattern", tones.size > 10)
        }
    }

    @Test fun pagesAreWhiteWhereNothingIsPrinted() = open(asset("three.pdf", dir)) { pages ->
        assertEquals(Color.WHITE, pages.render(0, 300).getPixel(5, 5))
    }

    @Test fun hugePageStaysBounded() {
        val file = File(dir, "a0.pdf")
        testPdf(file, sheet(841f, 1189f))
        open(file) { pages ->
            val bitmap = pages.render(0, 20_000)
            assertTrue("${bitmap.width} x ${bitmap.height}", bitmap.width.toLong() * bitmap.height <= 16_000_000)
            assertEquals(841f / 1189, bitmap.width.toFloat() / bitmap.height, 0.01f)
        }
    }

    @Test fun brokenAndEmptyAreDamaged() {
        assertTrue(problem("broken.pdf") is PdfProblem.Damaged)
        assertTrue(problem("empty.pdf") is PdfProblem.Damaged)
    }

    @Test fun passwordIsAskedFor() {
        assertEquals(Build.VERSION.SDK_INT >= 35, (problem("password.pdf") as PdfProblem.Password).supported)
    }

    @Test fun rightPasswordOpens() {
        assumeTrue(Build.VERSION.SDK_INT >= 35)
        open(asset("password.pdf", dir), "test") { assertEquals(3, it.count) }
    }

    @Test fun wrongPasswordAsksAgain() {
        assumeTrue(Build.VERSION.SDK_INT >= 35)
        assertTrue(problem("password.pdf", "wrong") is PdfProblem.Password)
    }

    @Test fun pagesDiffer() = open(asset("three.pdf", dir)) { pages ->
        val (a, b) = listOf(0, 1).map { i -> pages.render(i, 300).let { b -> IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }.contentHashCode() } }
        assertNotEquals(a, b)
    }
}
