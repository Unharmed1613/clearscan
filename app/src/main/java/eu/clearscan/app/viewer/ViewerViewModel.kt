package eu.clearscan.app.viewer

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.clearscan.app.R
import eu.clearscan.app.core.viewer.PageSize
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.scans.keptAt
import eu.clearscan.app.share.ExportResult
import eu.clearscan.app.share.PdfExport
import eu.clearscan.app.share.isNoSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException

enum class Reason { DAMAGED, GONE, PASSWORD_UNSUPPORTED, NO_SPACE }

sealed interface ViewerState {
    data object Loading : ViewerState
    class Password(val wrong: Boolean) : ViewerState

    /** [protected]: a password was needed. */
    class Ready(val pages: PdfPages, val sizes: List<PageSize>, val protected: Boolean) : ViewerState
    class Failed(val reason: Reason) : ViewerState
}

/** What the screen has to do once something is finished. Waits while the phone is being turned. */
sealed interface ViewerEvent {
    /** [text] is a string resource. */
    data class Tell(val text: Int) : ViewerEvent
    data class Share(val uri: Uri) : ViewerEvent
    data class OpenElsewhere(val uri: Uri) : ViewerEvent
    data object Deleted : ViewerEvent
}

/** One of the app's own scans, which can be renamed and deleted. */
class OwnScan(private val context: Context, private val store: ScanStore, private val id: String) {
    fun keptAt(): String? = store.find(id)?.keptAt

    fun source(): PdfSource? = store.find(id)?.let { StoredPdf(context, store, it) }
    suspend fun rename(name: String): PdfSource? = store.rename(id, name)?.let { StoredPdf(context, store, it) }
    suspend fun delete() = store.delete(id)
}

/** Holds the open PDF while the phone is turned. [source] is null if there is nothing to show. */
class ViewerViewModel(source: PdfSource?, private val export: PdfExport, val own: OwnScan? = null) : ViewModel() {
    var source: PdfSource? = source
        private set

    private val _state = MutableStateFlow<ViewerState>(ViewerState.Loading)
    val state: StateFlow<ViewerState> = _state
    private val _name = MutableStateFlow("")
    val name: StateFlow<String> = _name

    private val _events = Channel<ViewerEvent>(Channel.BUFFERED)
    val events: Flow<ViewerEvent> = _events.receiveAsFlow()

    init { open(null) }

    /** [password] is only passed on, never kept. */
    fun open(password: String?) {
        _state.value = ViewerState.Loading
        viewModelScope.launch {
            _state.value = try {
                load(password)
            } catch (e: CancellationException) {
                throw e
            } catch (e: PdfProblem.Password) {
                if (e.supported) ViewerState.Password(wrong = password != null) else ViewerState.Failed(Reason.PASSWORD_UNSUPPORTED)
            } catch (_: PdfProblem.Damaged) {
                ViewerState.Failed(Reason.DAMAGED)
            } catch (e: Exception) {
                ViewerState.Failed(if (e.isNoSpace()) Reason.NO_SPACE else Reason.GONE)
            }
            (_state.value as? ViewerState.Ready)?.let { measure(it) }
        }
    }

    private suspend fun load(password: String?): ViewerState {
        val source = source ?: return ViewerState.Failed(Reason.GONE)
        _name.value = withContext(Dispatchers.IO) { source.name }
        // Not interrupted in between, otherwise nobody would close the file.
        val pages = withContext(NonCancellable) { PdfPages.open(source.descriptor(), password) }
        if (!viewModelScope.isActive) {
            withContext(NonCancellable + Dispatchers.IO) { pages.close() }
            throw CancellationException()
        }
        val first = sizeOr(pages, 0, A4)
        return ViewerState.Ready(pages, List(pages.count) { first }, protected = password != null)
    }

    /** Until all pages are measured they count as large as the first one, so that it appears at once. */
    private suspend fun measure(ready: ViewerState.Ready) {
        val first = ready.sizes[0]
        val sizes = List(ready.pages.count) { sizeOr(ready.pages, it, first) }
        if (sizes != ready.sizes) _state.value = ViewerState.Ready(ready.pages, sizes, ready.protected)
    }

    private suspend fun sizeOr(pages: PdfPages, index: Int, other: PageSize) = try {
        pages.size(index)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        other
    }

    fun rename(name: String) = change {
        val renamed = own?.rename(name) ?: throw IOException("Scan is gone")
        source = renamed
        _name.value = renamed.name
    }

    fun delete() = change {
        own?.delete()
        _events.send(ViewerEvent.Deleted)
    }

    private fun change(change: suspend () -> Unit) {
        viewModelScope.launch {
            try { change() } catch (_: IOException) { _events.send(ViewerEvent.Tell(R.string.storage_failed)) }
        }
    }

    fun share() = pass { ViewerEvent.Share(it) }

    fun openElsewhere() = pass { ViewerEvent.OpenElsewhere(it) }

    private fun pass(event: (Uri) -> ViewerEvent) {
        viewModelScope.launch {
            val uri = try {
                source?.shareable()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            _events.send(if (uri == null) ViewerEvent.Tell(R.string.share_failed) else event(uri))
        }
    }

    fun export(target: Uri) {
        viewModelScope.launch {
            _events.send(
                ViewerEvent.Tell(
                    when (source?.let { export.copy(it, target) } ?: ExportResult.FAILED) {
                        ExportResult.DONE -> R.string.exported
                        ExportResult.NO_SPACE -> R.string.export_no_space
                        ExportResult.FAILED -> R.string.export_failed
                    },
                ),
            )
        }
    }

    /** [viewModelScope] is over by now, and closing may have to wait for a page. */
    override fun onCleared() {
        val pages = (_state.value as? ViewerState.Ready)?.pages
        CoroutineScope(Dispatchers.IO).launch {
            pages?.close()
            (source as? Closeable)?.close()
        }
    }

    private companion object { val A4 = PageSize(595, 842) }
}
