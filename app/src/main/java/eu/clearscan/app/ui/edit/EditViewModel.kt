package eu.clearscan.app.ui.edit

import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.clearscan.app.R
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

class EditViewModel(
    private val draft: DraftStore,
    private val renderer: PageRenderer,
    private val savePdf: SavePdf,
) : ViewModel() {
    private val _saving = MutableStateFlow<Pair<Int, Int>?>(null)

    /** Finished pages and all pages while the PDF is written, else null. */
    val saving: StateFlow<Pair<Int, Int>?> = _saving
    private val _finished = Channel<Int>(Channel.BUFFERED)

    /** Text resource to show after saving. */
    val finished: Flow<Int> = _finished.receiveAsFlow()

    fun update(page: DraftPage) { viewModelScope.launch { draft.update(page) } }

    fun remove(page: DraftPage) { viewModelScope.launch { draft.remove(page.id) } }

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
