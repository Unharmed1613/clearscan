package eu.clearscan.app.ui.edit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.PageFilter

val PageFilter.label: Int
    get() = when (this) {
        PageFilter.COLOR -> R.string.filter_color
        PageFilter.GRAY -> R.string.filter_gray
        PageFilter.BLACK_WHITE -> R.string.filter_bw
        PageFilter.NONE -> R.string.filter_none
    }

val PageFilter.icon: Int
    get() = when (this) {
        PageFilter.COLOR -> R.drawable.ic_filter_color
        PageFilter.GRAY -> R.drawable.ic_filter_gray
        PageFilter.BLACK_WHITE -> R.drawable.ic_filter_bw
        PageFilter.NONE -> R.drawable.ic_filter_none
    }

/** The finished page and its four looks. [onAll] gives the filter of this page to all pages. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(
    page: DraftPage,
    preview: suspend (DraftPage) -> ImageBitmap?,
    pageCount: Int,
    onFilter: (PageFilter) -> Unit,
    onAll: (PageFilter) -> Unit,
    onDismiss: () -> Unit,
) = ModalBottomSheet(onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
    // The previous picture stays until the new one is ready. A newer choice cancels the one before.
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(page) { preview(page)?.let { image = it } }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.filter), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Box(Modifier.fillMaxWidth().height((LocalConfiguration.current.screenHeightDp * 0.45f).dp), Alignment.Center) {
            image?.let { Image(it, stringResource(R.string.filter_preview), Modifier.fillMaxSize()) } ?: CircularProgressIndicator()
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.selectableGroup(), Arrangement.spacedBy(12.dp)) {
                PageFilter.entries.forEach { filter -> Choice(filter, filter == page.filter) { onFilter(filter) } }
            }
            // The symbols alone do not say enough.
            Text(stringResource(page.filter.label), style = MaterialTheme.typography.bodyLarge)
        }
        if (pageCount > 1) OutlinedButton({ onAll(page.filter) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.filter_all)) }
    }
}

@Composable
private fun Choice(filter: PageFilter, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected, onClick, Modifier.size(56.dp).semantics { role = Role.RadioButton }, shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerHighest,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        border = if (selected) BorderStroke(2.dp, colors.primary) else null,
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(painterResource(filter.icon), stringResource(filter.label)) }
    }
}
