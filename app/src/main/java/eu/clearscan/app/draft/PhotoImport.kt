package eu.clearscan.app.draft

import android.content.ContentResolver
import android.content.res.AssetFileDescriptor
import android.net.Uri
import android.os.CancellationSignal
import eu.clearscan.app.imaging.makeReadable
import eu.clearscan.app.share.isNoSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

/** [ids] are the new pages. With [noSpace] the photos after them were not tried any more. */
data class ImportResult(val ids: List<String>, val unreadable: Int, val noSpace: Boolean)

/** Takes photos from elsewhere into the draft, one after the other. The originals are only read. */
class PhotoImport(private val resolver: ContentResolver, private val draft: DraftStore, private val intake: PhotoIntake) {
    /** Outlives a cancelled import: another app may keep a read waiting for as long as it likes. */
    private val copies = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** [onPhoto] is told before each photo, starting with number 1, and [onPage] after each new page. When cancelled, finished pages stay. */
    suspend operator fun invoke(photos: List<Uri>, onPage: (id: String) -> Unit = {}, onPhoto: (number: Int, total: Int) -> Unit): ImportResult {
        val ids = mutableListOf<String>()
        var unreadable = 0
        photos.forEachIndexed { i, uri ->
            currentCoroutineContext().ensureActive()
            onPhoto(i + 1, photos.size)
            try {
                ids += take(uri).also(onPage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.isNoSpace()) return ImportResult(ids, unreadable, noSpace = true)
                // The app the photo comes from may throw anything.
                unreadable++
            }
        }
        return ImportResult(ids, unreadable, noSpace = false)
    }

    private suspend fun take(uri: Uri): String {
        val photo = draft.newPhotoFile()
        copy(uri, photo)
        var id: String? = null
        try {
            withContext(Dispatchers.Default) { makeReadable(photo) }
            // A page that is already stored must not lose its photo.
            return withContext(NonCancellable) { intake(photo).also { id = it } }
        } finally {
            if (id == null) photo.delete()
        }
    }

    private suspend fun copy(uri: Uri, photo: File) {
        val signal = CancellationSignal()
        val opened = AtomicReference<AssetFileDescriptor>()
        val copying = copies.async {
            try {
                val source = resolver.openAssetFileDescriptor(uri, "r", signal) ?: throw FileNotFoundException("No file")
                opened.set(source)
                source.createInputStream().use { input ->
                    // Cancelled while it was being opened.
                    signal.throwIfCanceled()
                    photo.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var size = 0L
                        while (true) {
                            val count = input.read(buffer)
                            signal.throwIfCanceled()
                            if (count < 0) break
                            size += count
                            if (size > MAX_BYTES) throw IOException("Photo is too large")
                            output.write(buffer, 0, count)
                        }
                    }
                }
            } catch (e: Throwable) {
                photo.delete()
                throw e
            }
        }
        try {
            copying.await()
        } catch (e: CancellationException) {
            signal.cancel()
            // Wakes a read that is still waiting for the other app.
            copies.launch { runCatching { opened.get()?.close() } }
            copying.invokeOnCompletion { photo.delete() }
            throw e
        }
    }

    private companion object { const val MAX_BYTES = 200_000_000L }
}
