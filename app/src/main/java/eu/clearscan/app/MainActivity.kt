package eu.clearscan.app

import android.graphics.Color
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearscan.app.cloud.CloudMessage
import eu.clearscan.app.info.InfoScreen
import eu.clearscan.app.info.ThisApp
import eu.clearscan.app.ui.MainTab
import eu.clearscan.app.ui.MainTabs
import eu.clearscan.app.ui.camera.CameraRoute
import eu.clearscan.app.ui.camera.CameraViewModel
import eu.clearscan.app.ui.camera.Retake
import eu.clearscan.app.ui.cloud.CloudRoute
import eu.clearscan.app.ui.cloud.CloudViewModel
import eu.clearscan.app.ui.edit.EditRoute
import eu.clearscan.app.ui.edit.EditViewModel
import eu.clearscan.app.ui.photos.ImportDialog
import eu.clearscan.app.ui.photos.ImportViewModel
import eu.clearscan.app.ui.scans.ScansRoute
import eu.clearscan.app.ui.scans.ScansViewModel
import eu.clearscan.app.ui.theme.ClearscanTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Not answered yet, the oldest first. */
    private val requests = mutableStateListOf<Request>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Some launchers and the Play Store start the app a second time on top of an open scan. Going back to it is enough.
        if (!isTaskRoot && intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) return finish()
        enableEdgeToEdge()
        // After turning the screen or a restart by Android the intent is still the old one.
        if (savedInstanceState == null) receive(intent)
        val graph = graph
        setContent { ClearscanTheme { App(graph, requests, ::showBars) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) { requestOf(intent, "$packageName.files")?.let { requests += it } }

    /** The camera is black in either theme and needs light status icons. */
    private fun showBars(onCamera: Boolean) {
        val style = if (onCamera) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(style, style)
    }
}

@Composable
private fun App(graph: Graph, requests: MutableList<Request>, showBars: (onCamera: Boolean) -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val camera = viewModel { CameraViewModel(graph.draft, graph.detector, graph.intake, graph.settings) }
    val edit = viewModel { EditViewModel(graph.draft, graph.renderer, graph.saveScan, graph.cloud::queue) }
    val scans = viewModel { ScansViewModel(context.applicationContext, graph.scans, graph.settings, graph.cloud) }
    val cloud = viewModel { CloudViewModel(graph.cloud, graph.google) }
    val link by graph.cloud.link.collectAsStateWithLifecycle()
    val imports = viewModel { ImportViewModel(graph.photoImport, edit.saving, release = { photos ->
        val app = context.applicationContext
        photos.forEach { runCatching { app.revokeUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
    }) }
    val pages by graph.draft.pages.collectAsStateWithLifecycle()
    val saving by edit.saving.collectAsStateWithLifecycle()
    // The page being checked; null is the camera or the list.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    // The page the next photo takes the place of.
    var replacing by rememberSaveable { mutableStateOf<String?>(null) }
    // The list of scans instead of the camera, while no page is being checked.
    var listing by rememberSaveable { mutableStateOf(false) }
    // The info page, on top of camera or list.
    var informing by rememberSaveable { mutableStateOf(false) }
    // The page for the cloud service, on top of the list.
    var clouding by rememberSaveable { mutableStateOf(false) }
    // The scan that offers sharing directly, until the user leaves the list.
    var justSaved by rememberSaveable { mutableStateOf<String?>(null) }
    // If the system restored the page the user was on, there is nothing to ask.
    var askAboutDraft by remember { mutableStateOf(graph.draftFromLastRun && editing == null && replacing == null && !informing && !clouding && pages.isNotEmpty()) }
    LaunchedEffect(Unit) { if (!askAboutDraft) graph.draftFromLastRun = false }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { camera.added.collect { editing = it; replacing = null } }
    LaunchedEffect(Unit) { camera.problem.collect { snackbar.showSnackbar(resources.getString(R.string.photo_failed)) } }
    LaunchedEffect(Unit) {
        edit.finished.collectLatest { message ->
            if (message.scanId != null) {
                justSaved = message.scanId
                editing = null
                listing = true
            }
            snackbar.showSnackbar(resources.getString(message.text))
        }
    }
    val waiting by imports.waiting.collectAsStateWithLifecycle()
    val progress by imports.progress.collectAsStateWithLifecycle()
    // The question about the last scan comes first, its answer decides what the photos are added to.
    LaunchedEffect(waiting, askAboutDraft) { if (waiting && !askAboutDraft) imports.start() }
    LaunchedEffect(Unit) {
        imports.finished.collect { result ->
            result.ids.firstOrNull()?.let {
                editing = it
                replacing = null
                listing = false
                informing = false
                clouding = false
                justSaved = null
            }
            val problem = when {
                result.noSpace -> resources.getString(R.string.import_no_space)
                result.unreadable > 0 -> resources.getQuantityString(R.plurals.import_unreadable, result.unreadable, result.unreadable)
                else -> null
            }
            if (problem != null) scope.launch { snackbar.showSnackbar(problem) }
        }
    }
    // The camera keeps running behind the picker and must not take a photo by itself.
    var picking by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) {
        picking = false
        imports.add(it)
    }
    fun pickPhotos() = try {
        picking = true
        picker.launch(PickVisualMediaRequest.Builder().setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly).setOrderedSelection(true).build())
    } catch (_: ActivityNotFoundException) {
        picking = false
        scope.launch { snackbar.showSnackbar(resources.getString(R.string.no_photo_app)) }
        Unit
    }
    LaunchedEffect(Unit) {
        graph.cloud.message.filterNotNull().collect {
            graph.cloud.messageShown()
            val text = when (it) { CloudMessage.CONNECTED -> R.string.cloud_now_connected; CloudMessage.NOT_CONNECTED -> R.string.cloud_not_connected }
            scope.launch { snackbar.showSnackbar(resources.getString(text)) }
        }
    }
    LaunchedEffect(Unit) { scans.messages.collectLatest { snackbar.showSnackbar(resources.getString(it)) } }

    val page = pages.find { it.id == editing }
    val onCamera = page == null && !listing && !informing && !clouding && saving == null
    LaunchedEffect(onCamera) { showBars(onCamera) }
    fun toCamera() { listing = false; justSaved = null; editing = null }
    LaunchedEffect(Unit) {
        while (true) {
            when (val request = snapshotFlow { requests.firstOrNull() }.filterNotNull().first()) {
                is Request.Import -> imports.add(request.photos)
                // Whatever is under way goes on. The draft stays in any case.
                Request.Scan -> if (saving == null && progress == null && !waiting && !askAboutDraft && replacing == null) {
                    informing = false
                    clouding = false
                    toCamera()
                }
                Request.Cloud -> if (saving == null && replacing == null) {
                    informing = false
                    listing = true
                    clouding = true
                }
            }
            // Until the screen knows of the photos, the camera must not start or ask for its permission.
            repeat(2) { withFrameNanos { } }
            requests.removeAt(0)
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (informing) {
            InfoScreen(ThisApp, onBack = { informing = false })
        } else if (clouding) {
            CloudRoute(cloud) { clouding = false }
        } else if (page != null) {
            BackHandler { if (saving == null) toCamera() }
            EditRoute(
                edit, pages, page.id, open = { editing = it }, toCamera = ::toCamera,
                retake = { camera.allowSameSheet(); replacing = it.id; editing = null; listing = false },
                deleted = camera::allowSameSheet,
                cloud = link?.service,
            )
        } else if (listing) {
            BackHandler { toCamera() }
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    ScansRoute(scans, justSaved, ::toCamera, openInfo = { informing = true }, openCloud = { clouding = true }, tell = { scope.launch { snackbar.showSnackbar(resources.getString(it)) } })
                }
                MainTabs(MainTab.SCANS) { toCamera() }
            }
        } else if (saving != null) {
            // The draft is already empty, the list comes in a moment. Without this the camera would flash up.
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
        } else {
            val retake = pages.indexOfFirst { it.id == replacing }.takeIf { it >= 0 }?.let { Retake(pages[it].id, it + 1) }
            fun cancelRetake() { editing = replacing; replacing = null }
            BackHandler(retake != null) { cancelRetake() }
            CameraRoute(
                camera, pages.size, active = !picking && !askAboutDraft && requests.isEmpty() && !waiting && progress == null,
                openPages = { editing = pages.lastOrNull()?.id }, openScans = { listing = true }, openInfo = { informing = true }, importPhotos = ::pickPhotos,
                retake, ::cancelRetake,
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 112.dp))
    }

    progress?.let { ImportDialog(it, imports::cancel) }
    if (askAboutDraft) {
        fun answered() { askAboutDraft = false; graph.draftFromLastRun = false }
        AlertDialog(
            // Only the two buttons decide: a stray tap must not discard a scan.
            onDismissRequest = {},
            title = { Text(stringResource(R.string.resume_title)) },
            text = { Text(pluralStringResource(R.plurals.resume_text, pages.size, pages.size)) },
            confirmButton = { TextButton({ editing = pages.lastOrNull()?.id; answered() }) { Text(stringResource(R.string.resume_continue)) } },
            dismissButton = { TextButton({ scope.launch { edit.discard().join(); answered() } }) { Text(stringResource(R.string.resume_discard)) } },
        )
    }
}
