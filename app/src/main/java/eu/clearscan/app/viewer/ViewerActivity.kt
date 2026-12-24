package eu.clearscan.app.viewer

import android.content.ActivityNotFoundException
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearscan.app.R
import eu.clearscan.app.share.ExportResult
import eu.clearscan.app.share.PDF_TYPE
import eu.clearscan.app.share.PdfExport
import eu.clearscan.app.share.otherAppIntent
import eu.clearscan.app.share.shareIntent
import eu.clearscan.app.ui.theme.ClearscanTheme
import kotlinx.coroutines.launch

/**
 * Shows a PDF. Runs in the process ":viewer": a file that crashes Android's renderer must not take a scan with it.
 * Never use `graph` here, creating it cleans up behind the scan in progress.
 */
open class ViewerActivity : ComponentActivity() {
    /** The PDF named by the intent, or null if it does not name a valid one. */
    protected open fun source(): PdfSource? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ClearscanTheme {
                val model = viewModel { ViewerViewModel(source(), PdfExport(applicationContext)) }
                Viewer(model)
            }
        }
    }

    @Composable
    private fun Viewer(model: ViewerViewModel) {
        val state by model.state.collectAsStateWithLifecycle()
        val name by model.name.collectAsStateWithLifecycle()
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        fun tell(text: Int) { scope.launch { snackbar.showSnackbar(getString(text)) } }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF_TYPE)) { target ->
            if (target != null) scope.launch {
                val text = when (model.export(target)) {
                    ExportResult.DONE -> R.string.exported
                    ExportResult.NO_SPACE -> R.string.export_no_space
                    ExportResult.FAILED -> R.string.export_failed
                }
                snackbar.showSnackbar(getString(text))
            }
        }

        /** Hands the file to another app. */
        fun pass(intent: (android.net.Uri) -> Intent) {
            scope.launch {
                val uri = model.shareable()
                if (uri == null) snackbar.showSnackbar(getString(R.string.share_failed)) else startActivity(intent(uri))
            }
        }

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            when (val now = state) {
                ViewerState.Loading -> Framed(name) { CircularProgressIndicator() }
                is ViewerState.Password -> Framed(name) { PasswordForm(now.wrong, model::open) }
                is ViewerState.Failed -> Framed(name) {
                    Failure(now.reason) { pass { otherAppIntent(this@ViewerActivity, it) } }
                }
                is ViewerState.Ready -> ViewerScreen(
                    name, now.pages, now.sizes, canPrint = !now.protected,
                    ViewerActions(
                        back = ::finish,
                        share = { pass { Intent.createChooser(shareIntent(it), null) } },
                        print = { model.source?.let { printPdf(this@ViewerActivity, it, now.pages.count) } },
                        export = {
                            try { picker.launch("$name.pdf") } catch (_: ActivityNotFoundException) { tell(R.string.no_picker) }
                        },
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
private fun Failure(reason: Reason, openElsewhere: () -> Unit) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(32.dp).widthIn(max = 420.dp), Arrangement.spacedBy(24.dp), Alignment.CenterHorizontally,
) {
    val text = when (reason) {
        Reason.DAMAGED -> R.string.pdf_damaged
        Reason.GONE -> R.string.pdf_gone
        Reason.PASSWORD_UNSUPPORTED -> R.string.password_unsupported
        Reason.NO_SPACE -> R.string.view_no_space
    }
    Text(stringResource(text), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    if (reason == Reason.DAMAGED || reason == Reason.PASSWORD_UNSUPPORTED) Button(openElsewhere) { Text(stringResource(R.string.open_in_other_app)) }
}
