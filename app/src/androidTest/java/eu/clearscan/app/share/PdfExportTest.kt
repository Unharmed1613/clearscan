package eu.clearscan.app.share

import android.net.Uri
import android.os.ParcelFileDescriptor
import eu.clearscan.app.appContext
import eu.clearscan.app.descriptor
import eu.clearscan.app.freshDir
import eu.clearscan.app.viewer.ForeignPdf
import eu.clearscan.app.viewer.PdfSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.InputStream

class PdfExportTest {
    private val dir = freshDir("export-test")
    private val original = File(dir, "source.pdf").apply { writeBytes(ByteArray(300_000) { (it % 251).toByte() }) }
    private val target = File(dir, "target.pdf")

    private inner class Source(val broken: Boolean = false) : PdfSource {
        override val name = "Brief"
        override suspend fun descriptor(): ParcelFileDescriptor = original.descriptor()
        override fun stream(): InputStream = if (!broken) original.inputStream() else object : InputStream() {
            var left = 100_000
            override fun read(): Int = if (left-- > 0) 1 else throw IOException("source is gone")
        }
        override suspend fun shareable(): Uri = Uri.fromFile(original)
    }

    private fun copy(source: PdfSource) = runBlocking { PdfExport(appContext).copy(source, Uri.fromFile(target)) }

    @Test fun copyHasTheSameBytes() {
        target.createNewFile()
        assertEquals(ExportResult.DONE, copy(Source()))
        assertArrayEquals(original.readBytes(), target.readBytes())
    }

    @Test fun olderLongerFileIsReplacedCompletely() {
        target.writeBytes(ByteArray(3_000_000))
        assertEquals(ExportResult.DONE, copy(Source()))
        assertArrayEquals(original.readBytes(), target.readBytes())
    }

    @Test fun failureRemovesOnlyAFileWeCreated() {
        target.createNewFile()
        assertEquals(ExportResult.FAILED, copy(Source(broken = true)))
        assertFalse(target.exists())
        target.writeText("older document"); target.setReadOnly()
        assertEquals(ExportResult.FAILED, copy(Source()))
        assertEquals("older document", target.readText())
    }

    /** The user picks the very file that is open. Opening the target empties it, so it must have been read before. */
    @Test fun openFileCanBeSavedOntoItself() {
        val bytes = original.readBytes()
        val open = ForeignPdf(appContext, Uri.fromFile(original))
        assertEquals(ExportResult.DONE, runBlocking { PdfExport(appContext).copy(open, Uri.fromFile(original)) })
        open.close()
        assertArrayEquals(bytes, original.readBytes())
    }

    /** The source is gone before anything was written: the older file must not be emptied. */
    @Test fun missingSourceLeavesAnOlderFileAlone() {
        target.writeText("older document")
        val missing = object : PdfSource by Source() { override fun stream(): InputStream = throw IOException("gone") }
        assertEquals(ExportResult.FAILED, copy(missing))
        assertEquals("older document", target.readText())
    }
}
