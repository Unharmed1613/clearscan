package eu.clearscan.app.ui.camera

import androidx.camera.core.ImageCapture
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.core.geometry.QuadSmoother
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.draft.PhotoIntake
import eu.clearscan.app.imaging.DocumentDetector
import eu.clearscan.app.imaging.GrayImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The sheet in the live picture, and width / height of the upright picture. */
data class LiveFrame(val quad: Quad?, val aspect: Float)

class CameraViewModel(
    private val draft: DraftStore,
    private val detector: DocumentDetector,
    private val intake: PhotoIntake,
) : ViewModel() {
    private val smoother = QuadSmoother()
    private val _frame = MutableStateFlow<LiveFrame?>(null)
    val frame: StateFlow<LiveFrame?> = _frame
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    /** Kept here because the camera screen is left after every photo. */
    val flash = MutableStateFlow(ImageCapture.FLASH_MODE_AUTO)
    private val _added = Channel<String>(Channel.BUFFERED)
    val added: Flow<String> = _added.receiveAsFlow()
    private val _problem = Channel<Unit>(Channel.CONFLATED)
    val problem: Flow<Unit> = _problem.receiveAsFlow()

    /** [image] as the sensor delivers it; [rotation] degrees clockwise make it upright. Called on one thread only. */
    fun analyse(image: GrayImage, rotation: Int, nowMillis: Long) {
        val found = detector.detect(image)?.rotated(rotation)
        val sideways = rotation % 180 != 0
        val aspect = if (sideways) image.height.toFloat() / image.width else image.width.toFloat() / image.height
        _frame.value = LiveFrame(smoother.next(found, nowMillis), aspect)
    }

    /** The file for the next photo, or null while one is still being taken. */
    fun startPhoto(): File? = if (_busy.compareAndSet(expect = false, update = true)) draft.newPhotoFile() else null

    fun photoFailed(photo: File) {
        photo.delete()
        _busy.value = false
        _problem.trySend(Unit)
    }

    fun photoTaken(photo: File) {
        viewModelScope.launch {
            try {
                // Leaving the app right after the shutter must not cost the photo.
                _added.send(withContext(NonCancellable) { intake(photo) })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _problem.send(Unit)
            } finally {
                _busy.value = false
            }
        }
    }
}
