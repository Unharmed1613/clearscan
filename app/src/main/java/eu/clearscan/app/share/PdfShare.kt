package eu.clearscan.app.share

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import eu.clearscan.app.core.name.pdfFileName
import eu.clearscan.app.viewer.OpenPdfActivity
import java.io.File
import java.util.concurrent.TimeUnit

const val PDF_TYPE = "application/pdf"

/** Address under which other apps may read [file], called "[name].pdf" there. */
fun fileAddress(context: Context, file: File, name: String): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.files", file, pdfFileName(name, "PDF"))

fun shareIntent(uri: Uri): Intent = Intent(Intent.ACTION_SEND).setType(PDF_TYPE).putExtra(Intent.EXTRA_STREAM, uri).apply {
    clipData = ClipData.newRawUri(null, uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/** A choice without clearscan: as the default app it would only open the file again itself. */
fun otherAppIntent(context: Context, uri: Uri): Intent {
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, PDF_TYPE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(view, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, OpenPdfActivity::class.java)))
}

/** Mail and cloud apps often read a shared file only later, so copies stay for a day. */
fun removeOldShares(dir: File, now: Long) {
    dir.listFiles()?.filter { now - it.lastModified() > TimeUnit.DAYS.toMillis(1) }?.forEach { it.deleteRecursively() }
}
