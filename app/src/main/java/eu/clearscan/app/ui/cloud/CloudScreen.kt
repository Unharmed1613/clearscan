package eu.clearscan.app.ui.cloud

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.clearscan.app.R
import eu.clearscan.app.cloud.CloudLink
import eu.clearscan.app.cloud.CloudService

class CloudActions(val connect: (CloudService) -> Unit, val disconnect: () -> Unit, val onlyWifi: (Boolean) -> Unit, val back: () -> Unit)

@Composable
fun CloudRoute(model: CloudViewModel, back: () -> Unit) {
    val link by model.link.collectAsStateWithLifecycle()
    BackHandler(onBack = back)
    CloudScreen(model.services, link, model.busy, CloudActions(model::connect, model::disconnect, model::setOnlyWifi, back))

    val context = LocalContext.current
    val window = rememberLauncherForActivityResult(StartIntentSenderForResult()) { model.googleAnswered(it.data) }
    val step = model.step ?: return
    LaunchedEffect(step) {
        val opened = try {
            when (step) {
                is SignInStep.Page -> context.startActivity(Intent(Intent.ACTION_VIEW, step.url.toUri()))
                is SignInStep.Window -> window.launch(IntentSenderRequest.Builder(step.window.intentSender).build())
            }
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
        model.stepTaken(opened)
    }
}

@Composable
fun CloudScreen(services: List<CloudService>, link: CloudLink?, busy: Boolean, actions: CloudActions) {
    var warning by rememberSaveable { mutableStateOf(false) }
    var disconnecting by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(actions.back) { Icon(painterResource(R.drawable.info_page_back), stringResource(R.string.info_page_back), tint = MaterialTheme.colorScheme.onSurface) }
            Text(
                stringResource(R.string.cloud), Modifier.padding(horizontal = 8.dp).semantics { heading() },
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge,
            )
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(bottom = 24.dp)) {
                Hint(stringResource(R.string.cloud_hint))
                if (link == null) {
                    if (services.isEmpty()) Hint(stringResource(R.string.cloud_none))
                    for (service in services) Entry(stringResource(R.string.cloud_connect, service.title)) {
                        if (service == CloudService.KOOFR) warning = true else actions.connect(service)
                    }
                } else {
                    val title = link.service.title
                    Hint(stringResource(R.string.cloud_connected, link.account?.let { "$title ($it)" } ?: title), MaterialTheme.colorScheme.onSurface)
                    Hint(stringResource(R.string.cloud_folder, if (link.service == CloudService.DROPBOX) "Apps/clearscan" else "clearscan"))
                    if (link.signInAgain) {
                        Hint(stringResource(R.string.cloud_signed_out), MaterialTheme.colorScheme.error)
                        Entry(stringResource(R.string.cloud_sign_in_again)) { actions.connect(link.service) }
                    }
                    Row(
                        Modifier.fillMaxWidth().toggleable(link.onlyWifi, role = Role.Switch, onValueChange = actions.onlyWifi).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
                        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.cloud_only_wifi), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
                        Switch(link.onlyWifi, null)
                    }
                    Entry(stringResource(R.string.cloud_disconnect)) { disconnecting = true }
                }
            }
        }
    }
    if (warning) Question(stringResource(R.string.cloud_connect, CloudService.KOOFR.title), stringResource(R.string.cloud_koofr_access), stringResource(R.string.cloud_continue), {
        warning = false
        actions.connect(CloudService.KOOFR)
    }) { warning = false }
    if (disconnecting && link != null) Question(stringResource(R.string.cloud_disconnect_title, link.service.title), stringResource(R.string.cloud_disconnect_text), stringResource(R.string.cloud_disconnect_confirm), {
        disconnecting = false
        actions.disconnect()
    }) { disconnecting = false }
}

@Composable
private fun Question(title: String, text: String, button: String, onYes: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = { TextButton(onYes) { Text(button) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
)

@Composable
private fun Hint(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Text(text, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), color = color, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun Entry(label: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) { Text(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge) }
