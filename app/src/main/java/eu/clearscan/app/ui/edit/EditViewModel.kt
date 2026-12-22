package eu.clearscan.app.ui.edit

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
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class EditViewModel(
    private val draft: DraftStore,
    private val renderer: PageRenderer,
    private val savePdf: SavePdf,
) : ViewModel() {
    private val _saving = MutableStateFlow<Pair<Int, Int>?>(null)

    /** Finished pages and all pages while the PDF is written, else null. */
    val saving: StateFlow<Pair<Int, Int>?> = _saving
    private val _finished = Channel<Int>(Channel.BUFFERED)

    /** Text resource to show after saving or when an edit failed. */
    val finished: Flow<Int> = _finished.receiveAsFlow()

    fun rotate(page: DraftPage) = edit { draft.update(page.id) { it.copy(rotation = (it.rotation + 90) % 360) } }

    /** [quad] refers to the photo before turning, like [DraftPage.quad]. */
    fun setCorners(page: DraftPage, quad: Quad) = edit { draft.update(page.id) { it.copy(quad = quad, freeQuad = null) } }

    /** Back from an untouched A4 frame, the free cut-out returns as it was. */
    fun setFormat(page: DraftPage, format: PageFormat) = edit {
        draft.update(page.id) {
            when {
                it.format == format -> it
                format == PageFormat.A4 -> it.copy(format = format, quad = it.quad.toA4(it.width, it.height), freeQuad = it.quad)
                else -> it.copy(format = format, quad = it.freeQuad ?: it.quad, freeQuad = null)
            }
        }
    }

    fun remove(page: DraftPage) = edit { draft.remove(page.id) }

    fun discard() = edit { draft.clear() }

    /** With a full storage the draft cannot be written; the last stored state stays. */
    private fun edit(change: suspend () -> Unit) {
        viewModelScope.launch {
            try { change() } catch (_: IOException) { _finished.send(R.string.storage_failed) }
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
                        SavePdfResult.Done -> R.string.saved
                        SavePdfResult.NoSpace -> R.string.no_space
                        SavePdfResult.Failed -> R.string.save_failed
                    },
                )
            } finally {
                _saving.value = null
            }
        }
    }

    private companion object { const val LONG_SIDE = 1600 }
}
