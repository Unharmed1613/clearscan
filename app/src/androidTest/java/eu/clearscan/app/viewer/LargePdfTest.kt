package eu.clearscan.app.viewer

import android.os.Debug
import eu.clearscan.app.descriptor
import eu.clearscan.app.freshDir
import eu.clearscan.app.sheet
import eu.clearscan.app.testPdf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LargePdfTest {
    private fun usedMb(): Long {
        repeat(2) { Runtime.getRuntime().gc(); System.runFinalization() }
        val java = Runtime.getRuntime().run { totalMemory() - freeMemory() }
        return (java + Debug.getNativeHeapAllocatedSize()) / (1024 * 1024)
    }

    /** Looking through a whole book must not fill the memory. */
    @Test fun threeHundredPagesDoNotFillTheMemory() = runBlocking {
        val file = File(freshDir("large"), "large.pdf")
        testPdf(file, *Array(300) { sheet(210f, 297f) })
        PdfPages.open(file.descriptor()).use { pages ->
            assertEquals(300, pages.count)
            pages.render(0, 1080).recycle()
            val before = usedMb()
            for (i in 0 until pages.count) pages.render(i, 1080).recycle()
            val grown = usedMb() - before
            assertTrue("grew by $grown MB", grown <= 100)
        }
    }
}
