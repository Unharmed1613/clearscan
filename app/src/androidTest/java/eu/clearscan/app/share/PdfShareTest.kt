package eu.clearscan.app.share

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import eu.clearscan.app.appContext
import eu.clearscan.app.asset
import eu.clearscan.app.freshDir
import eu.clearscan.app.viewer.ForeignPdf
import eu.clearscan.app.viewer.OpenPdfActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PdfShareTest {
    private fun shared(path: String): Uri = runBlocking { ForeignPdf(appContext, Uri.parse("content://eu.clearscan.app.test.pdf/$path")).use { it.shareable() } }

    private fun nameOf(uri: Uri) = appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)!!.use { it.moveToFirst(); it.getString(0) }

    @Test fun sharedFileHasNameAndBytes() {
        val uri = shared("pipe/three.pdf")
        assertEquals("three.pdf", nameOf(uri))
        assertArrayEquals(asset("three.pdf", freshDir("share-test")).readBytes(), appContext.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
        val intent = shareIntent(uri)
        assertEquals("application/pdf", intent.type)
        assertEquals(uri, IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
    }

    @Test fun fileWithoutANameStillGetsAValidOne() = assertTrue(nameOf(shared("noname/three.pdf")).matches(Regex("[^/]+\\.pdf")))

    @Test fun otherAppLeavesOutClearscan() {
        val chooser = otherAppIntent(appContext, Uri.parse("content://x/y"))
        val left = IntentCompat.getParcelableArrayExtra(chooser, Intent.EXTRA_EXCLUDE_COMPONENTS, ComponentName::class.java)!!
        assertTrue(ComponentName(appContext, OpenPdfActivity::class.java) in left)
    }

    @Test fun sharedCopiesLiveForADay() {
        val dir = freshDir("shares")
        val now = 1_800_000_000_000
        fun folder(name: String, hours: Int) = File(dir, name).apply { mkdirs(); File(this, "file.pdf").writeText("x"); setLastModified(now - hours * 3_600_000L) }
        val old = folder("old", 25); val young = folder("young", 23)
        removeOldShares(dir, now)
        assertFalse(old.exists()); assertTrue(File(young, "file.pdf").exists())
    }
}
