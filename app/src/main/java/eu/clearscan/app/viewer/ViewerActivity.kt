package eu.clearscan.app.viewer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearscan.app.R
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.scansDir
import eu.clearscan.app.share.PDF_TYPE
import eu.clearscan.app.share.PdfExport
import eu.clearscan.app.share.otherAppIntent
import eu.clearscan.app.share.shareIntent
import eu.clearscan.app.ui.save.NameDialog
import eu.clearscan.app.ui.scans.DeleteDialog
import eu.clearscan.app.ui.theme.ClearscanTheme
import kotlinx.coroutines.launch

internal const val EXTRA_SCAN = "scan"

/** Opens the scan with this [id] in the viewer. */
fun viewScan(context: Context, id: String): Intent = Intent(context, ViewerActivity::class.java).putExtra(EXTRA_SCAN, id)

/**
 * Shows a PDF. Runs in the process ":viewer": a file that crashes Android's renderer must not take a scan with it.
 * Never use `graph` here, creating it cleans up behind the scan in progress.
 */
open class ViewerActivity : ComponentActivity() {
    /** The PDF named by the intent, or null if it does not name a valid one. */
    protected open fun source(): PdfSource? = ownScan()?.source()

    /** The scan named by the intent, whether it still exists or not. */
    protected open fun ownScan(): OwnScan? =
        intent.getStringExtra(EXTRA_SCAN)?.let { OwnScan(applicationContext, ScanStore(scansDir(this)), it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        file = fileOf(intent)
        setContent {
            ClearscanTheme {
                // Another file starts from the beginning, also with its page and dialogs.
                key(file) {
                    val model = viewModel { ViewerViewModel(source(), PdfExport(applicationContext), ownScan()) }
                    Viewer(model)
                }
            }
        }
    }

    /** What is shown, as part of the saved state's key. */
    private var file by mutableStateOf("")
    private fun fileOf(intent: Intent) = intent.dataString ?: intent.getStringExtra(EXTRA_SCAN).orEmpty()

    /** Another app wants to show a file in the viewer that is already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (fileOf(intent) == file) return
        viewModelStore.clear()
        file = fileOf(intent)
    }

    @Composable
    private fun Viewer(model: ViewerViewModel) {
        val state by model.state.collectAsStateWithLifecycle()
        val name by model.name.collectAsStateWithLifecycle()
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        fun tell(text: Int) { scope.launch { snackbar.showSnackbar(getString(text)) } }

        val owner = LocalLifecycleOwner.current
        LaunchedEffect(model, owner) {
            // Only while the screen is visible: Android does not let an app in the background open another one.
            owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.events.collect { event ->
                    when (event) {
                        is ViewerEvent.Tell -> tell(event.text)
                        is ViewerEvent.Share -> startActivity(Intent.createChooser(shareIntent(event.uri), null))
                        is ViewerEvent.OpenElsewhere -> startActivity(otherAppIntent(this@ViewerActivity, event.uri))
                        ViewerEvent.Deleted -> finish()
                    }
                }
            }
        }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF_TYPE)) { if (it != null) model.export(it) }

        var renaming by rememberSaveable { mutableStateOf(false) }
        var deleting by rememberSaveable { mutableStateOf(false) }
        if (renaming) NameDialog(R.string.rename_title, R.string.rename, name, {
            renaming = false
            model.rename(it)
        }) { renaming = false }
        if (deleting) DeleteDialog(name, remember { model.own?.keptAt() }, {
            deleting = false
            model.delete()
        }) { deleting = false }

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            when (val now = state) {
                ViewerState.Loading -> Framed(name) { CircularProgressIndicator() }
                is ViewerState.Password -> Framed(name) { PasswordForm(now.wrong, model::open) }
                is ViewerState.Failed -> Framed(name) {
                    Failure(now.reason, model.own != null, model::openElsewhere)
                }
                is ViewerState.Ready -> ViewerScreen(
                    name, now.pages, now.sizes, canPrint = !now.protected,
                    ViewerActions(
                        back = ::finish,
                        share = model::share,
                        print = { model.source?.let { printPdf(this@ViewerActivity, it, now.pages.count) } },
                        export = {
                            try { picker.launch("$name.pdf") } catch (_: ActivityNotFoundException) { tell(R.string.no_picker) }
                        },
                        rename = if (model.own == null) null else { { renaming = true } },
                        delete = if (model.own == null) null else { { deleting = true } },
                    ),
                )
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 72.dp))
        }
    }

    /** What stands in for the pages while there are none. */
    @Composable
    private fun Framed(name: String, content: @Composable () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        ViewerBar(name, ::finish)
        Box(Modifier.fillMaxSize(), Alignment.Center) { content() }
    }
}

@Composable
private fun Failure(reason: Reason, own: Boolean, openElsewhere: () -> Unit) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(32.dp).widthIn(max = 420.dp), Arrangement.spacedBy(24.dp), Alignment.CenterHorizontally,
) {
    val text = when (reason) {
        Reason.DAMAGED -> R.string.pdf_damaged
        Reason.GONE -> if (own) R.string.scan_gone else R.string.pdf_gone
        Reason.PASSWORD_UNSUPPORTED -> R.string.password_unsupported
        Reason.NO_SPACE -> R.string.view_no_space
    }
    Text(stringResource(text), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    if (reason == Reason.DAMAGED || reason == Reason.PASSWORD_UNSUPPORTED) Button(openElsewhere) { Text(stringResource(R.string.open_in_other_app)) }
}
