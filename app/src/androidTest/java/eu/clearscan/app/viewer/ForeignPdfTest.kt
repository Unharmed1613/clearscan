package eu.clearscan.app.viewer

import android.net.Uri
import eu.clearscan.app.appContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ForeignPdfTest {
    private fun copies() = viewDir(appContext).listFiles().orEmpty().toSet<File>()

    /** The user goes back while a large attachment is still arriving. */
    @Test fun closingStopsTheCopyAndDeletesIt() = runBlocking {
        val before = copies()
        val pdf = ForeignPdf(appContext, Uri.parse("content://eu.clearscan.app.test.pdf/endless/x.pdf"))
        supervisorScope {
            val opening = async(Dispatchers.IO) { pdf.descriptor() }
            withTimeout(10_000) { while ((copies() - before).none { it.length() > 0 }) delay(20) }
            pdf.close()
            withTimeout(10_000) { opening.join() }
            assertTrue(opening.isCancelled)
        }
        assertEquals(before, copies())
    }
}
