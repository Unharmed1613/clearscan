package eu.clearscan.app.ui.scans

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R
import eu.clearscan.app.share.PDF_TYPE

/** The app Android opens PDFs with, without asking. */
sealed interface DefaultPdfApp {
    data object None : DefaultPdfApp
    data object Clearscan : DefaultPdfApp
    data class Other(val label: String, val packageName: String) : DefaultPdfApp
}

fun defaultPdfApp(context: Context): DefaultPdfApp {
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://eu.clearscan.app/example.pdf"), PDF_TYPE)
    val manager = context.packageManager
    val app = manager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo ?: return DefaultPdfApp.None
    return when {
        app.packageName == context.packageName -> DefaultPdfApp.Clearscan
        // Android's own "Open with" question.
        app.packageName == "android" || app.name.endsWith("ResolverActivity") -> DefaultPdfApp.None
        else -> DefaultPdfApp.Other(app.loadLabel(manager).toString(), app.packageName)
    }
}

@Composable
fun DefaultAppHelp(current: DefaultPdfApp, openSettings: (packageName: String) -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.default_app)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
            if (current is DefaultPdfApp.Clearscan) {
                Text(stringResource(R.string.default_is_clearscan))
            } else {
                if (current is DefaultPdfApp.Other) Text(stringResource(R.string.default_other, current.label))
                Text(stringResource(R.string.default_steps))
            }
        }
    },
    confirmButton = {
        if (current is DefaultPdfApp.Other) TextButton({ openSettings(current.packageName) }) { Text(stringResource(R.string.default_settings)) }
        else TextButton(onDismiss) { Text(stringResource(android.R.string.ok)) }
    },
    dismissButton = if (current is DefaultPdfApp.Other) { { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } } } else null,
)
