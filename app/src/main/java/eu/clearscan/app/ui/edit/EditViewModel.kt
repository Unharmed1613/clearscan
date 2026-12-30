package eu.clearscan.app.ui.edit

import android.graphics.Bitmap
import android.graphics.Matrix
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
import eu.clearscan.app.draft.PageFilter
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.save.SaveResult
import eu.clearscan.app.save.SaveScan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

/** [text] is a string resource. [scanId] names the scan that has just been saved, if there is one. */
data class Message(val text: Int, val scanId: String? = null)

class EditViewModel(
    private val draft: DraftStore,
    private val renderer: PageRenderer,
    private val saveScan: SaveScan,
    /** Has the scan with this id uploaded. */
    private val upload: suspend (scanId: String) -> Unit = {},
) : ViewModel() {
    private val _saving = MutableStateFlow<Pair<Int, Int>?>(null)

    /** Finished pages and all pages while the scan is saved, else null. */
    val saving: StateFlow<Pair<Int, Int>?> = _saving
    private val _finished = Channel<Message>(Channel.BUFFERED)

    /** What to tell the user after saving or when an edit failed. */
    val finished: Flow<Message> = _finished.receiveAsFlow()

    /** Page id to its earlier states, the latest one last. Kept until the app is closed. */
    private val history = MutableStateFlow<Map<String, List<DraftPage>>>(emptyMap())

    /** Keeps the draft and [history] in step when edits follow each other quickly. */
    private val editing = Mutex()
    private val previewing = Mutex()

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

    fun setFilter(page: DraftPage, filter: PageFilter) = change(page) { it.copy(filter = filter) }

    /** Can be taken back on each page by itself. */
    fun setFilterForAll(filter: PageFilter) = edit { draft.pages.value.forEach { apply(it) { stored -> stored.copy(filter = filter) } } }

    /** [by] is -1 or 1. */
    fun movePage(id: String, by: Int) = edit { draft.moveBy(id, by) }

    /** Takes back the last change to [page]. */
    fun undo(page: DraftPage) = edit {
        val steps = history.value[page.id] ?: return@edit
        draft.update(page.id) { steps.last() }
        remember(page.id, steps.dropLast(1))
    }

    fun remove(page: DraftPage) = edit { draft.remove(page.id); remember(page.id, emptyList()) }

    /** Done when the draft is empty, so that new pages can follow. */
    fun discard(): Job = edit { draft.clear(); history.value = emptyMap() }

    /** An edit of one page that can be taken back. */
    private fun change(page: DraftPage, edit: (DraftPage) -> DraftPage) = edit { apply(page, edit) }

    private suspend fun apply(page: DraftPage, edit: (DraftPage) -> DraftPage) {
        var before: DraftPage? = null
        draft.update(page.id) { stored -> edit(stored).also { if (it != stored) before = stored } }
        before?.let { remember(page.id, history.value[page.id].orEmpty() + it) }
    }

    private fun remember(id: String, steps: List<DraftPage>) {
        history.value = if (steps.isEmpty()) history.value - id else history.value + (id to steps)
    }

    /** With a full storage the draft cannot be written; the last stored state stays. */
    private fun edit(change: suspend () -> Unit): Job = viewModelScope.launch {
        try { editing.withLock { change() } } catch (_: IOException) { _finished.send(Message(R.string.storage_failed)) }
    }

    /** The photo turned as the page will be, or null if it cannot be read. */
    suspend fun image(page: DraftPage): ImageBitmap? = load {
        val photo = renderer.photo(draft.photoFile(page), LONG_SIDE)
        val turn = Matrix().apply { postRotate(page.rotation.toFloat()) }
        val turned = if (page.rotation == 0) photo else Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, turn, true)
        turned.asImageBitmap()
    }

    /** The page as it will be in the PDF. One at a time: choices that are out of date by then never start. */
    suspend fun preview(page: DraftPage): ImageBitmap? =
        previewing.withLock { load { renderer.preview(draft.photoFile(page), page, PREVIEW_SIDE).asImageBitmap() } }

    private suspend fun load(image: () -> ImageBitmap): ImageBitmap? = withContext(Dispatchers.Default) {
        try {
            image()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun save(name: String, toCloud: Boolean = false) {
        if (!_saving.compareAndSet(null, 0 to draft.pages.value.size)) return
        viewModelScope.launch {
            try {
                val result = saveScan(name) { done, total -> _saving.value = done to total }
                // The scan is saved in any case. If this fails, the list offers the upload.
                if (toCloud && result is SaveResult.Done) try { upload(result.scan.id) } catch (_: IOException) { }
                _finished.send(
                    when (result) {
                        is SaveResult.Done -> Message(R.string.saved, result.scan.id)
                        SaveResult.NoSpace -> Message(R.string.no_space)
                        SaveResult.Failed -> Message(R.string.save_failed)
                    },
                )
            } finally {
                _saving.value = null
            }
        }
    }

    private companion object {
        const val LONG_SIDE = 1600
        const val PREVIEW_SIDE = 1000
    }
}
