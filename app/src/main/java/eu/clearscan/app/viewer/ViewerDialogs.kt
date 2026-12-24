package eu.clearscan.app.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R

/** [onJump] gets the index of the page, starting at 0. */
@Composable
fun JumpDialog(count: Int, onJump: (Int) -> Unit, onDismiss: () -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val page = input.toIntOrNull()?.takeIf { it in 1..count }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.go_to_page)) },
        text = {
            OutlinedTextField(
                input, { input = it.trim() }, Modifier.focusRequester(focus),
                label = { Text(stringResource(R.string.page_range, count)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { page?.let { onJump(it - 1) } }),
                singleLine = true,
            )
        },
        confirmButton = { TextButton({ page?.let { onJump(it - 1) } }, enabled = page != null) { Text(stringResource(R.string.go)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
fun PasswordForm(wrong: Boolean, onOpen: (String) -> Unit) {
    // Not saveable: Android would write the password to its own storage.
    val input = remember { TextFieldState() }
    fun send() { if (input.text.isNotEmpty()) onOpen(input.text.toString()) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(32.dp).widthIn(max = 420.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.password_text), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        OutlinedSecureTextField(
            input,
            label = { Text(stringResource(R.string.password)) },
            supportingText = if (wrong) { { Text(stringResource(R.string.password_wrong)) } } else null,
            isError = wrong,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            onKeyboardAction = { send() },
        )
        Button(::send, enabled = input.text.isNotEmpty()) { Text(stringResource(R.string.open)) }
    }
}
