package eu.clearscan.app.ui.camera

import androidx.camera.core.ImageCapture
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.clearscan.app.Settings
import eu.clearscan.app.core.geometry.AutoShutter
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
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
    private val settings: Settings,
) : ViewModel() {
    private val smoother = QuadSmoother()
    private val _frame = MutableStateFlow<LiveFrame?>(null)
    val frame: StateFlow<LiveFrame?> = _frame
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    /** Kept here because the camera screen is left after every photo. */
    val flash = MutableStateFlow(ImageCapture.FLASH_MODE_AUTO)

    private val shutter = AutoShutter()
    private val _auto = MutableStateFlow(settings.autoShutter)
    val auto: StateFlow<Boolean> = _auto
    private val _progress = MutableStateFlow(0f)

    /** How close the automatic shutter is to taking the photo, 0..1. */
    val progress: StateFlow<Float> = _progress
    // No replay: without a camera on the screen the moment is simply over.
    private val _shoot = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val shoot: SharedFlow<Unit> = _shoot

    /** False while a dialog covers the camera. */
    @Volatile var autoAllowed = false

    private val _added = Channel<String>(Channel.BUFFERED)
    val added: Flow<String> = _added.receiveAsFlow()
    private val _problem = Channel<Unit>(Channel.CONFLATED)
    val problem: Flow<Unit> = _problem.receiveAsFlow()

    /** [image] as the sensor delivers it; [rotation] degrees clockwise make it upright. Called on one thread only. */
    fun analyse(image: GrayImage, rotation: Int, nowMillis: Long) {
        val found = detector.detect(image)?.rotated(rotation)
        val sideways = rotation % 180 != 0
        val aspect = if (sideways) image.height.toFloat() / image.width else image.width.toFloat() / image.height
        val quad = smoother.next(found, nowMillis)
        _frame.value = LiveFrame(quad, aspect)
        val progress = if (_auto.value && autoAllowed && !_busy.value) shutter.next(quad, nowMillis) else 0f
        if (progress == 1f) _shoot.tryEmit(Unit)
        _progress.value = progress
    }

    fun setAuto(on: Boolean) {
        _auto.value = on
        settings.autoShutter = on
    }

    /** The page was deleted or is to be taken again, so the same sheet may come once more. */
    fun allowSameSheet() = shutter.allowSameSheet()

    /** The file for the next photo, or null while one is still being taken. */
    fun startPhoto(): File? {
        if (!_busy.compareAndSet(expect = false, update = true)) return null
        shutter.photoTaken()
        _progress.value = 0f
        return draft.newPhotoFile()
    }

    fun photoFailed(photo: File) {
        photo.delete()
        _busy.value = false
        _problem.trySend(Unit)
    }

    fun photoTaken(photo: File, replaceId: String? = null) {
        viewModelScope.launch {
            try {
                // Leaving the app right after the shutter must not cost the photo.
                _added.send(withContext(NonCancellable) { intake(photo, replaceId) })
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
