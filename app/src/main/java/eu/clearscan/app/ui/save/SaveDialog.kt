package eu.clearscan.app.ui.save

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R
import eu.clearscan.app.cloud.CloudService

/** Asks for the name of the scan. An empty field saves the [suggestion]. With a [cloud] it is uploaded unless the user objects. */
@Composable
fun SaveDialog(suggestion: String, cloud: CloudService?, onSave: (name: String, upload: Boolean) -> Unit, onDismiss: () -> Unit) {
    var upload by rememberSaveable { mutableStateOf(true) }
    NameDialog(R.string.save_pdf, R.string.save, suggestion, { onSave(it, upload && cloud != null) }, extra = {
        if (cloud != null) Row(
            Modifier.fillMaxWidth().toggleable(upload, role = Role.Checkbox) { upload = it }.heightIn(min = 48.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Checkbox(upload, null)
            Text(stringResource(R.string.upload_to, cloud.title), style = MaterialTheme.typography.bodyLarge)
        }
    }, onDismiss)
}

/** [old] stands in the field and is kept if the field is left empty. The keyboard stays away until the field is tapped. */
@Composable
fun NameDialog(title: Int, button: Int, old: String, onName: (String) -> Unit, extra: @Composable () -> Unit = {}, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(old) }
    fun done() = onName(name.trim().ifEmpty { old })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { done() }),
                    singleLine = true,
                )
                extra()
            }
        },
        confirmButton = { TextButton(::done) { Text(stringResource(button)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
