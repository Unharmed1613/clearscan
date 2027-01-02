package eu.clearscan.app.ui.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.clearscan.app.R
import eu.clearscan.app.imaging.GrayImage
import eu.clearscan.app.ui.InfoButton
import eu.clearscan.app.ui.MainTab
import eu.clearscan.app.ui.MainTabs
import eu.clearscan.app.ui.theme.FrameBlue
import kotlinx.coroutines.CancellationException
import java.util.concurrent.Executors

private fun Context.mayUseCamera() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/**
 * [active] is false while a dialog covers the first start. With [retake] the next photo takes the place of that page;
 * then there is no way to other places but [cancelRetake].
 */
@Composable
fun CameraRoute(
    model: CameraViewModel,
    pageCount: Int,
    active: Boolean,
    openPages: () -> Unit,
    openScans: () -> Unit,
    openInfo: () -> Unit,
    importPhotos: () -> Unit,
    retake: Retake? = null,
    cancelRetake: () -> Unit = {},
) {
    val busy by model.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    var granted by remember { mutableStateOf(context.mayUseCamera()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    // Coming back from the settings.
    LifecycleResumeEffect(Unit) {
        granted = context.mayUseCamera()
        onPauseOrDispose { }
    }
    LaunchedEffect(active) { model.autoAllowed = active }
    LaunchedEffect(granted, active) {
        if (!granted && active && !asked) {
            asked = true
            ask.launch(Manifest.permission.CAMERA)
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.navigationBars), Alignment.Center) {
            if (granted) {
                LiveCamera(model, if (retake == null) pageCount else 0, openPages, importPhotos, retake?.id)
            } else {
                Message(stringResource(R.string.permission_title), stringResource(R.string.permission_text), stringResource(R.string.permission_button)) {
                    // Android shows its question again only while it offers a rationale; afterwards only the settings help.
                    if (activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true) {
                        ask.launch(Manifest.permission.CAMERA)
                    } else {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }
                }
                if (pageCount > 0) PagesButton(pageCount, openPages, Modifier.align(Alignment.BottomStart).safeDrawingPadding().padding(24.dp))
                // Works without the camera.
                if (retake == null) PhotosButton(importPhotos, Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(24.dp))
            }
            if (retake == null) InfoButton(openInfo, Color.White, Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(4.dp), enabled = !busy)
        }
        // Leaving would abort the photo being taken.
        if (retake == null) MainTabs(MainTab.CAMERA, enabled = !busy) { openScans() } else RetakeBar(retake.number, !busy, cancelRetake)
    }
}

/** The page that is taken again: its id and the number the user knows it by. */
class Retake(val id: String, val number: Int)

@Composable
private fun RetakeBar(number: Int, enabled: Boolean, cancel: () -> Unit) = Row(
    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).heightIn(min = 80.dp).padding(start = 24.dp, end = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(stringResource(R.string.retake_page, number), Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium)
    TextButton(cancel, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text(stringResource(R.string.cancel)) }
}

@Composable
private fun Message(title: String, text: String, button: String, onClick: () -> Unit) {
    Column(Modifier.safeDrawingPadding().padding(32.dp).widthIn(max = 420.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(text, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick, colors = ButtonDefaults.buttonColors(Color.White, Color.Black)) { Text(button) }
    }
}

@Composable
private fun PagesButton(count: Int, onClick: () -> Unit, modifier: Modifier, enabled: Boolean = true) =
    FilledTonalButton(onClick, modifier, enabled, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        Text(pluralStringResource(R.plurals.pages, count, count), textAlign = TextAlign.Center)
    }

@Composable
private fun PhotosButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean = true) = IconButton(
    onClick, modifier, enabled, colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White, disabledContentColor = Color.White.copy(alpha = 0.5f)),
) { Icon(painterResource(R.drawable.ic_photos), stringResource(R.string.import_photos)) }

@Composable
private fun LiveCamera(model: CameraViewModel, pageCount: Int, openPages: () -> Unit, importPhotos: () -> Unit, replaceId: String?) {
    val replacing by rememberUpdatedState(replaceId)
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val frame by model.frame.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val auto by model.auto.collectAsStateWithLifecycle()
    val progress by model.progress.collectAsStateWithLifecycle()
    val preview = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
    val capture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setResolutionSelector(fourByThree()).build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val flash by model.flash.collectAsStateWithLifecycle()
    val analyser = remember { Executors.newSingleThreadExecutor() }

    // Closing the camera would abort the photo being taken.
    BackHandler(busy) { }
    LaunchedEffect(flash) { capture.flashMode = flash }
    LaunchedEffect(attempt) {
        failed = false
        try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            val view = Preview.Builder().setResolutionSelector(fourByThree()).build().apply { surfaceProvider = preview.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(fourByThree(Size(960, 720)))
                .build()
            analysis.setAnalyzer(analyser) { image ->
                image.use { model.analyse(it.luma(), it.imageInfo.rotationDegrees, SystemClock.elapsedRealtime()) }
            }
            provider.unbindAll()
            camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, view, analysis, capture)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    DisposableEffect(camera) {
        val state = camera?.cameraInfo?.cameraState
        state?.observe(owner) {
            if (it.error != null) failed = true else if (it.type == CameraState.Type.OPEN) failed = false
        }
        onDispose { state?.removeObservers(owner) }
    }
    DisposableEffect(Unit) {
        onDispose {
            val provider = ProcessCameraProvider.getInstance(context)
            if (provider.isDone) runCatching { provider.get().unbindAll() }
            analyser.shutdown()
        }
    }

    fun shoot() {
        val photo = model.startPhoto() ?: return
        val replace = replacing
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(photo).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) = model.photoTaken(photo, replace)
                override fun onError(exception: ImageCaptureException) = model.photoFailed(photo)
            },
        )
    }

    LaunchedEffect(Unit) { model.shoot.collect { if (camera != null && !failed) shoot() } }

    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp)) {
            if (camera?.cameraInfo?.hasFlashUnit() == true) FlashButton(flash, { model.flash.value = it }, Modifier.align(Alignment.CenterStart))
            // The info button of CameraRoute sits in the corner, except while a page is taken again.
            AutoButton(auto, model::setAuto, Modifier.align(Alignment.CenterEnd).padding(end = if (replaceId == null) 48.dp else 8.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            // Preview, analysis and photo share one shape, so the corners fit the picture without conversion.
            Box(Modifier.aspectRatio(frame?.aspect ?: 0.75f)) {
                AndroidView({ preview }, Modifier.fillMaxSize())
                if (!failed) FrameOverlay(frame?.quad, Modifier.fillMaxSize())
            }
            if (failed) Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
                Message(stringResource(R.string.camera_failed_title), stringResource(R.string.camera_failed_text), stringResource(R.string.try_again)) { attempt++ }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 24.dp)) {
            // With large text the button wraps instead of running under the shutter.
            val beside = (maxWidth - 92.dp) / 2 - 8.dp
            if (pageCount > 0) PagesButton(pageCount, openPages, Modifier.align(Alignment.CenterStart).widthIn(max = beside), enabled = !busy)
            if (progress > 0f && !busy) {
                CircularProgressIndicator(
                    { progress }, Modifier.align(Alignment.Center).size(92.dp).clearAndSetSemantics { },
                    color = FrameBlue, strokeWidth = 5.dp, trackColor = Color.Transparent,
                )
            }
            if (replaceId == null) PhotosButton(importPhotos, Modifier.align(Alignment.CenterEnd), enabled = !busy)
            Shutter(enabled = !busy && !failed && camera != null, busy = busy, ::shoot, Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun Shutter(enabled: Boolean, busy: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val label = stringResource(R.string.take_photo)
    Box(
        modifier.size(76.dp).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape)
            .background(Color.White.copy(alpha = if (enabled) 1f else 0.35f))
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) { if (busy) CircularProgressIndicator(Modifier.size(32.dp), color = Color.White) }
}

@Composable
private fun AutoButton(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier) {
    val label = stringResource(R.string.auto_shutter)
    FilterChip(
        on, { onChange(!on) }, { Text(stringResource(R.string.auto)) },
        modifier.semantics { contentDescription = label },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent, labelColor = Color.White,
            selectedContainerColor = Color.White, selectedLabelColor = Color.Black,
        ),
        border = FilterChipDefaults.filterChipBorder(true, on, borderColor = Color.White.copy(alpha = 0.6f)),
    )
}

@Composable
private fun FlashButton(mode: Int, onChange: (Int) -> Unit, modifier: Modifier) {
    val (icon, label, next) = when (mode) {
        ImageCapture.FLASH_MODE_AUTO -> Triple(R.drawable.ic_flash_auto, R.string.flash_auto, ImageCapture.FLASH_MODE_ON)
        ImageCapture.FLASH_MODE_ON -> Triple(R.drawable.ic_flash_on, R.string.flash_on, ImageCapture.FLASH_MODE_OFF)
        else -> Triple(R.drawable.ic_flash_off, R.string.flash_off, ImageCapture.FLASH_MODE_AUTO)
    }
    IconButton({ onChange(next) }, modifier) { Icon(painterResource(icon), stringResource(label), tint = Color.White) }
}

private fun fourByThree(size: Size? = null) = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO))
    .apply { if (size != null) setResolutionStrategy(ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)) }
    .build()

private fun ImageProxy.luma(): GrayImage {
    val plane = planes[0]
    val bytes = ByteArray(plane.buffer.remaining()).also { plane.buffer.get(it) }
    return GrayImage(bytes, width, height, plane.rowStride)
}
