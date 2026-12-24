package eu.clearscan.app.share

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.system.ErrnoException
import android.system.OsConstants
import androidx.core.net.toFile
import eu.clearscan.app.viewer.PdfSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

enum class ExportResult { DONE, NO_SPACE, FAILED }

/** Copies a PDF to the place the user chose. */
class PdfExport(context: Context) {
    private val resolver: ContentResolver = context.contentResolver

    suspend fun copy(source: PdfSource, target: Uri): ExportResult = withContext(Dispatchers.IO) {
        // The dialog has created an empty file. If the user picked an older file instead, it must survive a failure.
        var targetIsOurs = isEmpty(target)
        try {
            source.settle()
            source.stream().use { from ->
                val out = resolver.openOutputStream(target, "wt") ?: throw IOException("Target cannot be opened")
                // Opening has emptied an older file, from here on there is nothing left to protect.
                targetIsOurs = true
                out.use { from.copyTo(it) }
            }
            ExportResult.DONE
        } catch (e: Exception) {
            if (targetIsOurs) delete(target)
            when {
                e is CancellationException -> throw e
                e.isNoSpace() -> ExportResult.NO_SPACE
                else -> ExportResult.FAILED
            }
        }
    }

    private fun isEmpty(target: Uri): Boolean = try {
        resolver.openFileDescriptor(target, "r")?.use { it.statSize == 0L } ?: false
    } catch (_: Exception) {
        false
    }

    private fun delete(target: Uri) {
        try {
            if (target.scheme == ContentResolver.SCHEME_FILE) target.toFile().delete() else DocumentsContract.deleteDocument(resolver, target)
        } catch (_: Exception) {
            // Some providers do not allow it; nothing more can be done.
        }
    }
}

fun Throwable.isNoSpace(): Boolean = generateSequence(this) { it.cause }.take(8).any { it is ErrnoException && it.errno == OsConstants.ENOSPC }
