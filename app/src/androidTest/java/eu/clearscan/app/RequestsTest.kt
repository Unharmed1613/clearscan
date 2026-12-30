package eu.clearscan.app

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RequestsTest {
    private val own = "own.files"
    private val a = Uri.parse("content://gallery/1")
    private val b = Uri.parse("content://gallery/2")
    private fun send() = Intent(Intent.ACTION_SEND).setType("image/jpeg")
    private fun sendMany(vararg uris: Uri) = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(*uris))

    @Test fun oneAndSeveralPhotosAreFound() {
        assertEquals(listOf(a), sharedPhotos(send().putExtra(Intent.EXTRA_STREAM, a), own))
        assertEquals(listOf(b, a), sharedPhotos(sendMany(b, a, b), own))
        assertEquals(listOf(a), sharedPhotos(send().apply { clipData = ClipData.newRawUri(null, a) }, own))
    }

    @Test fun fileAndOwnAddressesAreRefused() = assertEquals(
        listOf(a),
        sharedPhotos(sendMany(Uri.parse("file:///data/x.jpg"), Uri.parse("content://own.files/scans/x"), Uri.parse("content://0@own.files/scans/x"), a), own),
    )

    @Test fun wrongExtrasDoNotCrash() {
        assertEquals(emptyList<Uri>(), sharedPhotos(send().putExtra(Intent.EXTRA_STREAM, "text"), own))
        assertEquals(emptyList<Uri>(), sharedPhotos(Intent(Intent.ACTION_SEND_MULTIPLE).putExtra(Intent.EXTRA_STREAM, a), own))
        assertEquals(emptyList<Uri>(), sharedPhotos(send(), own))
    }

    @Test fun requestsSurviveTheWayToTheMainActivity() {
        assertEquals(Request.Import(listOf(b, a)), requestOf(importIntent(appContext, listOf(b, a)), own))
        assertEquals(Request.Scan, requestOf(scanIntent(appContext), own))
        assertNull(requestOf(importIntent(appContext, listOf(Uri.parse("content://own.files/scans/x"))), own))
    }

    @Test fun startFromRecentsIsNoRequest() {
        assertNull(requestOf(importIntent(appContext, listOf(a)).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY), own))
    }

    @Test fun signInLeadsToTheCloudPage() = assertEquals(Request.Cloud, requestOf(cloudIntent(appContext), own))

    @Test fun ordinaryStartIsNoRequest() = assertNull(requestOf(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), own))
}
