package eu.clearscan.app

import android.content.ActivityNotFoundException
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearscan.app.ui.camera.CameraRoute
import eu.clearscan.app.ui.camera.CameraViewModel
import eu.clearscan.app.ui.edit.EditRoute
import eu.clearscan.app.ui.edit.EditViewModel
import eu.clearscan.app.ui.edit.viewPdf
import eu.clearscan.app.ui.theme.ClearscanTheme
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = graph
        setContent { ClearscanTheme { App(graph, ::showBars) } }
    }

    /** The camera is black in either theme and needs light status icons. */
    private fun showBars(onCamera: Boolean) {
        val style = if (onCamera) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(style, style)
    }
}

@Composable
private fun App(graph: Graph, showBars: (onCamera: Boolean) -> Unit) {
    val context = LocalContext.current
    val camera = viewModel { CameraViewModel(graph.draft, graph.detector, graph.intake, graph.settings) }
    val edit = viewModel { EditViewModel(graph.draft, graph.renderer, graph.savePdf) }
    val pages by graph.draft.pages.collectAsStateWithLifecycle()
    val saving by edit.saving.collectAsStateWithLifecycle()
    // The page being checked; null is the camera.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    // If the system restored the page the user was on, there is nothing to ask.
    var askAboutDraft by remember { mutableStateOf(graph.draftFromLastRun && editing == null && pages.isNotEmpty()) }
    LaunchedEffect(Unit) { if (!askAboutDraft) graph.draftFromLastRun = false }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { camera.added.collect { editing = it } }
    LaunchedEffect(Unit) { camera.problem.collect { snackbar.showSnackbar(context.getString(R.string.photo_failed)) } }
    LaunchedEffect(Unit) {
        // The latest message replaces an older one, so "Open" always belongs to the PDF just saved.
        edit.finished.collectLatest { message ->
            val pdf = message.pdf
            if (pdf == null) {
                snackbar.showSnackbar(context.getString(message.text))
                return@collectLatest
            }
            editing = null
            val answer = snackbar.showSnackbar(context.getString(message.text), context.getString(R.string.open_pdf), duration = SnackbarDuration.Long)
            if (answer == SnackbarResult.ActionPerformed) {
                try {
                    context.startActivity(viewPdf(pdf))
                } catch (_: ActivityNotFoundException) {
                    snackbar.showSnackbar(context.getString(R.string.no_viewer))
                }
            }
        }
    }

    val page = pages.find { it.id == editing }
    LaunchedEffect(page == null) { showBars(page == null) }
    Box(Modifier.fillMaxSize()) {
        if (page == null) {
            CameraRoute(camera, pageCount = pages.size, active = !askAboutDraft, openPages = { editing = pages.lastOrNull()?.id })
        } else {
            BackHandler { if (saving == null) editing = null }
            EditRoute(edit, pages, page.id, open = { editing = it }, toCamera = { editing = null }, deleted = camera::photoDeleted)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 112.dp))
    }

    if (askAboutDraft) {
        fun answered() { askAboutDraft = false; graph.draftFromLastRun = false }
        AlertDialog(
            // Only the two buttons decide: a stray tap must not discard a scan.
            onDismissRequest = {},
            title = { Text(stringResource(R.string.resume_title)) },
            text = { Text(pluralStringResource(R.plurals.resume_text, pages.size, pages.size)) },
            confirmButton = { TextButton({ editing = pages.lastOrNull()?.id; answered() }) { Text(stringResource(R.string.resume_continue)) } },
            dismissButton = { TextButton({ edit.discard(); answered() }) { Text(stringResource(R.string.resume_discard)) } },
        )
    }
}
