package eu.clearscan.app.ui.edit

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R
import eu.clearscan.app.draft.DraftPage

/** The order of the pages. Buttons instead of dragging, so that it works the same with TalkBack. [move] gets -1 or 1. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PagesSheet(
    pages: List<DraftPage>,
    preview: suspend (DraftPage) -> ImageBitmap?,
    move: (DraftPage, Int) -> Unit,
    open: (DraftPage) -> Unit,
    onDismiss: () -> Unit,
) = ModalBottomSheet(onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
    Text(
        stringResource(R.string.page_order), Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        itemsIndexed(pages, key = { _, page -> page.id }) { i, page ->
            val image by produceState<ImageBitmap?>(null, page) { value = preview(page) }
            Row(
                Modifier.animateItem().fillMaxWidth().clickable { open(page) }.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(56.dp, 76.dp).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    image?.let { Image(it, null, Modifier.fillMaxSize()) }
                }
                Text(stringResource(R.string.page_title, i + 1), Modifier.weight(1f).padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge)
                IconButton({ move(page, -1) }, enabled = i > 0) { Icon(painterResource(R.drawable.ic_up), stringResource(R.string.move_forward, i + 1)) }
                IconButton({ move(page, 1) }, enabled = i < pages.lastIndex) { Icon(painterResource(R.drawable.ic_down), stringResource(R.string.move_back, i + 1)) }
            }
        }
    }
}
