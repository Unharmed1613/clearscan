package eu.clearscan.app.ui.photos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R

/** Only the button cancels: a stray tap must not cost the remaining photos. */
@Composable
fun ImportDialog(progress: ImportProgress, onCancel: () -> Unit) = AlertDialog(
    onDismissRequest = {},
    title = { Text(stringResource(R.string.import_photos)) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.import_progress, progress.number, progress.total), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            LinearProgressIndicator({ (progress.number - 1f) / progress.total }, Modifier.fillMaxWidth().clearAndSetSemantics { })
        }
    },
    confirmButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
)
