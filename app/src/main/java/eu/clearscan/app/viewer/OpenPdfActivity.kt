package eu.clearscan.app.viewer

import android.content.ContentResolver
import android.content.Intent

/** Shows PDFs other apps hand to Android. Takes nothing but the address of the file. */
class OpenPdfActivity : ViewerActivity() {
    /** Extras of other apps are ignored. */
    override fun ownScan(): OwnScan? = null

    override fun source(): PdfSource? {
        val uri = intent.data.takeIf { intent.action == Intent.ACTION_VIEW && it?.scheme == ContentResolver.SCHEME_CONTENT } ?: return null
        return ForeignPdf(applicationContext, uri)
    }
}
