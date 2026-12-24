package eu.clearscan.app.viewer

import android.app.Activity
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import kotlin.concurrent.thread

/** Hands the original file to Android's print service. */
fun printPdf(activity: Activity, source: PdfSource, pageCount: Int) {
    val manager = activity.getSystemService(PrintManager::class.java) ?: return
    manager.print(source.name, PdfPrintAdapter(source, pageCount), null)
}

private class PdfPrintAdapter(private val source: PdfSource, private val pageCount: Int) : PrintDocumentAdapter() {
    override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, cancel: CancellationSignal?, callback: LayoutResultCallback, extras: Bundle?) {
        if (cancel?.isCanceled == true) return callback.onLayoutCancelled()
        val info = PrintDocumentInfo.Builder("${source.name}.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(pageCount).build()
        // The file is what it is, whatever paper is chosen.
        callback.onLayoutFinished(info, false)
    }

    override fun onWrite(pages: Array<out PageRange>?, destination: ParcelFileDescriptor, cancel: CancellationSignal?, callback: WriteResultCallback) {
        thread(name = "print") {
            try {
                source.stream().use { from -> ParcelFileDescriptor.AutoCloseOutputStream(destination).use { from.copyTo(it) } }
                if (cancel?.isCanceled == true) callback.onWriteCancelled() else callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (_: Exception) {
                callback.onWriteFailed(null)
            }
        }
    }
}
