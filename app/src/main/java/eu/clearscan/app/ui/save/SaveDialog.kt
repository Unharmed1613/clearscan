package eu.clearscan.app.ui.save

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import eu.clearscan.app.R

/** Asks for the name of the scan. An empty field saves the [suggestion]. */
@Composable
fun SaveDialog(suggestion: String, onSave: (String) -> Unit, onDismiss: () -> Unit) =
    NameDialog(R.string.save_pdf, R.string.save, suggestion, onSave, onDismiss)

/** [old] stands in the field and is kept if the field is left empty. The keyboard stays away until the field is tapped. */
@Composable
fun NameDialog(title: Int, button: Int, old: String, onName: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(old) }
    fun done() = onName(name.trim().ifEmpty { old })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                name, { name = it },
                label = { Text(stringResource(R.string.name)) },
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }),
                singleLine = true,
            )
        },
        confirmButton = { TextButton(::done) { Text(stringResource(button)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
