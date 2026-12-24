package eu.clearscan.app.ui.edit

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.clearscan.app.R
import eu.clearscan.app.core.geometry.PageFormat
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.core.geometry.toA4
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.save.SavePdf
import eu.clearscan.app.save.SavePdfResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/** [text] is a string resource. [pdf] is the file that has just been saved, if there is one to open. */
data class Message(val text: Int, val pdf: Uri? = null)

/** Shows [pdf] in the app the user has for PDFs, which may only read it. */
fun viewPdf(pdf: Uri): Intent =
    Intent(Intent.ACTION_VIEW).setDataAndType(pdf, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

class EditViewModel(
    private val draft: DraftStore,
    private val renderer: PageRenderer,
    private val savePdf: SavePdf,
) : ViewModel() {
    private val _saving = MutableStateFlow<Pair<Int, Int>?>(null)

    /** Finished pages and all pages while the PDF is written, else null. */
    val saving: StateFlow<Pair<Int, Int>?> = _saving
    private val _finished = Channel<Message>(Channel.BUFFERED)

    /** What to tell the user after saving or when an edit failed. */
    val finished: Flow<Message> = _finished.receiveAsFlow()

    /** Page id to its earlier states, the latest one last. Kept until the app is closed. */
    private val history = MutableStateFlow<Map<String, List<DraftPage>>>(emptyMap())

    /** Keeps the draft and [history] in step when edits follow each other quickly. */
    private val editing = Mutex()

    /** Ids of the pages with a change that can be taken back. */
    val undoable: Flow<Set<String>> = history.map { it.keys }

    fun rotate(page: DraftPage) = change(page) { it.copy(rotation = (it.rotation + 90) % 360) }

    /** [quad] refers to the photo before turning, like [DraftPage.quad]. */
    fun setCorners(page: DraftPage, quad: Quad) = change(page) { it.copy(quad = quad, freeQuad = null) }

    /** Back from an untouched A4 frame, the free cut-out returns as it was. */
    fun setFormat(page: DraftPage, format: PageFormat) = change(page) {
        when {
            it.format == format -> it
            format == PageFormat.A4 -> it.copy(format = format, quad = it.quad.toA4(it.width, it.height), freeQuad = it.quad)
            else -> it.copy(format = format, quad = it.freeQuad ?: it.quad, freeQuad = null)
        }
    }

    /** Takes back the last change to [page]. */
    fun undo(page: DraftPage) = edit {
        val steps = history.value[page.id] ?: return@edit
        draft.update(page.id) { steps.last() }
        remember(page.id, steps.dropLast(1))
    }

    fun remove(page: DraftPage) = edit { draft.remove(page.id); remember(page.id, emptyList()) }

    fun discard() = edit { draft.clear(); history.value = emptyMap() }

    /** An edit of one page that can be taken back. */
    private fun change(page: DraftPage, edit: (DraftPage) -> DraftPage) = edit {
        var before: DraftPage? = null
        draft.update(page.id) { stored -> edit(stored).also { if (it != stored) before = stored } }
        before?.let { remember(page.id, history.value[page.id].orEmpty() + it) }
    }

    private fun remember(id: String, steps: List<DraftPage>) {
        history.value = if (steps.isEmpty()) history.value - id else history.value + (id to steps)
    }

    /** With a full storage the draft cannot be written; the last stored state stays. */
    private fun edit(change: suspend () -> Unit) {
        viewModelScope.launch {
            try { editing.withLock { change() } } catch (_: IOException) { _finished.send(Message(R.string.storage_failed)) }
        }
    }

    /** The photo turned as the page will be, or null if it cannot be read. */
    suspend fun image(page: DraftPage): ImageBitmap? = withContext(Dispatchers.Default) {
        try {
            val photo = renderer.photo(draft.photoFile(page), LONG_SIDE)
            val turn = Matrix().apply { postRotate(page.rotation.toFloat()) }
            val turned = if (page.rotation == 0) photo else Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, turn, true)
            turned.asImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun save(target: Uri) {
        if (!_saving.compareAndSet(null, 0 to draft.pages.value.size)) return
        viewModelScope.launch {
            try {
                val result = savePdf(target) { done, total -> _saving.value = done to total }
                _finished.send(
                    when (result) {
                        SavePdfResult.Done -> Message(R.string.saved, target)
                        SavePdfResult.NoSpace -> Message(R.string.no_space)
                        SavePdfResult.Failed -> Message(R.string.save_failed)
                    },
                )
            } finally {
                _saving.value = null
            }
        }
    }

    private companion object { const val LONG_SIDE = 1600 }
}
