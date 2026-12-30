package eu.clearscan.app.ui.scans

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.clearscan.app.R
import eu.clearscan.app.Settings
import eu.clearscan.app.cloud.CloudLink
import eu.clearscan.app.cloud.CloudUpload
import eu.clearscan.app.scans.Scan
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.share.ExportResult
import eu.clearscan.app.share.PdfExport
import eu.clearscan.app.viewer.StoredPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class ScansViewModel(private val app: Context, private val store: ScanStore, private val settings: Settings, private val cloud: CloudUpload) : ViewModel() {
    val scans: StateFlow<List<Scan>> = store.scans
    val link: StateFlow<CloudLink?> = cloud.link
    private val _loaded = MutableStateFlow(false)

    /** Until the list has been read, "no scans" would be a guess. */
    val loaded: StateFlow<Boolean> = _loaded
    private val _hint = MutableStateFlow(!settings.localHintSeen)
    val hint: StateFlow<Boolean> = _hint
    private val _messages = Channel<Int>(Channel.BUFFERED)

    /** String resources: what to tell the user. */
    val messages: Flow<Int> = _messages.receiveAsFlow()

    /** The viewer in the other process may have renamed or deleted something. */
    fun refresh() {
        viewModelScope.launch {
            store.refresh()
            _loaded.value = true
        }
    }

    fun rename(scan: Scan, name: String) = edit { store.rename(scan.id, name) }

    fun delete(scan: Scan) = edit { store.delete(scan.id) }

    fun upload(scan: Scan) = edit { cloud.queue(scan.id) }

    fun hintSeen() {
        settings.localHintSeen = true
        _hint.value = false
    }

    fun export(id: String, target: Uri) {
        viewModelScope.launch {
            val scan = withContext(Dispatchers.IO) { store.find(id) }
            val result = if (scan == null) ExportResult.FAILED else PdfExport(app).copy(StoredPdf(app, store, scan), target)
            _messages.send(
                when (result) {
                    ExportResult.DONE -> R.string.exported
                    ExportResult.NO_SPACE -> R.string.export_no_space
                    ExportResult.FAILED -> R.string.export_failed
                },
            )
        }
    }

    suspend fun address(scan: Scan): Uri = StoredPdf(app, store, scan).shareable()

    suspend fun thumbnail(scan: Scan): ImageBitmap? = withContext(Dispatchers.IO) {
        BitmapFactory.decodeFile(store.thumbnail(scan.id).path)?.asImageBitmap()
    }

    private fun edit(change: suspend () -> Unit) {
        viewModelScope.launch {
            try { change() } catch (_: IOException) { _messages.send(R.string.storage_failed) }
        }
    }
}
