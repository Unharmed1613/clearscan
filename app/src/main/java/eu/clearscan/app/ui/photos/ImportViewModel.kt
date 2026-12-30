package eu.clearscan.app.ui.photos

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.clearscan.app.draft.ImportResult
import eu.clearscan.app.draft.PhotoImport
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** The photo being imported, starting with 1, and how many there are. */
data class ImportProgress(val number: Int, val total: Int)

/** Photos that were chosen or shared, until they are pages. To be called on the main thread. */
class ImportViewModel(
    private val import: PhotoImport,
    private val saving: StateFlow<Pair<Int, Int>?>,
    /** Told about photos that are not needed any more. */
    private val release: (List<Uri>) -> Unit = {},
) : ViewModel() {
    private val queue = ArrayDeque<List<Uri>>()
    private var job: Job? = null
    private val _waiting = MutableStateFlow(false)

    /** Photos have arrived, and [start] has not been called yet. */
    val waiting: StateFlow<Boolean> = _waiting
    private val _progress = MutableStateFlow<ImportProgress?>(null)

    /** Null while nothing is being imported. */
    val progress: StateFlow<ImportProgress?> = _progress
    private val _finished = Channel<ImportResult>(Channel.UNLIMITED)
    val finished: Flow<ImportResult> = _finished.receiveAsFlow()

    fun add(photos: List<Uri>) {
        if (photos.isEmpty()) return
        queue += photos
        _waiting.value = true
    }

    /** Imports what is waiting, once a scan that is just being saved is done: the new pages belong to the next one. */
    fun start() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            saving.first { it == null }
            while (queue.isNotEmpty()) {
                val photos = queue.removeFirst()
                _waiting.value = queue.isNotEmpty()
                run(photos)
            }
        }
    }

    /** Also drops what is still waiting. Pages that are finished stay. */
    fun cancel() {
        val dropped = queue.flatten()
        queue.clear()
        release(dropped)
        _waiting.value = false
        job?.cancel()
        job = null
    }

    private suspend fun run(photos: List<Uri>) {
        val ids = mutableListOf<String>()
        var result: ImportResult? = null
        try {
            result = import(photos, { ids += it }) { number, total -> _progress.value = ImportProgress(number, total) }
        } finally {
            _progress.value = null
            // The same photo can be shared twice.
            release(photos - queue.flatten().toSet())
            _finished.trySend(result ?: ImportResult(ids, 0, noSpace = false))
        }
    }
}
