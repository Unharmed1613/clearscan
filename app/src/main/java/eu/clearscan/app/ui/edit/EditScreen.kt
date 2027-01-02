package eu.clearscan.app.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.clearscan.app.R
import eu.clearscan.app.core.geometry.PageFormat
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.core.name.defaultName
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.PageFilter
import eu.clearscan.app.cloud.CloudService
import eu.clearscan.app.ui.save.SaveDialog
import java.time.LocalDate

class EditActions(
    val back: () -> Unit = {},
    val open: (id: String) -> Unit = {},
    val rotate: (DraftPage) -> Unit = {},
    val setCorners: (DraftPage, Quad) -> Unit = { _, _ -> },
    val setFormat: (DraftPage, PageFormat) -> Unit = { _, _ -> },
    val setFilter: (DraftPage, PageFilter) -> Unit = { _, _ -> },
    val setFilterForAll: (PageFilter) -> Unit = {},
    val move: (DraftPage, Int) -> Unit = { _, _ -> },
    val retake: (DraftPage) -> Unit = {},
    val undo: (DraftPage) -> Unit = {},
    val delete: (DraftPage) -> Unit = {},
    val addPage: () -> Unit = {},
    val save: () -> Unit = {},
)

@Composable
fun EditRoute(
    model: EditViewModel,
    pages: List<DraftPage>,
    pageId: String,
    open: (String) -> Unit,
    toCamera: () -> Unit,
    retake: (DraftPage) -> Unit,
    deleted: () -> Unit,
    cloud: CloudService?,
) {
    val saving by model.saving.collectAsStateWithLifecycle()
    val undoable by model.undoable.collectAsStateWithLifecycle(emptySet())
    var naming by rememberSaveable { mutableStateOf(false) }
    EditScreen(
        pages, pageId, model::image, saving,
        EditActions(
            back = toCamera,
            open = open,
            rotate = model::rotate,
            setCorners = model::setCorners,
            setFormat = model::setFormat,
            setFilter = model::setFilter,
            setFilterForAll = model::setFilterForAll,
            move = { page, by -> model.movePage(page.id, by) },
            retake = retake,
            undo = model::undo,
            delete = { page ->
                val i = pages.indexOf(page)
                val next = pages.getOrNull(i + 1) ?: pages.getOrNull(i - 1)
                model.remove(page)
                deleted()
                if (next != null) open(next.id) else toCamera()
            },
            addPage = toCamera,
            save = { naming = true },
        ),
        canUndo = pageId in undoable,
        preview = model::preview,
    )
    if (naming) SaveDialog(defaultName(LocalDate.now(), stringResource(R.string.letter)), cloud, { name, upload -> model.save(name, upload); naming = false }) { naming = false }
}

@Composable
fun EditScreen(
    pages: List<DraftPage>,
    pageId: String,
    load: suspend (DraftPage) -> ImageBitmap?,
    saving: Pair<Int, Int>?,
    actions: EditActions,
    canUndo: Boolean = false,
    preview: suspend (DraftPage) -> ImageBitmap? = load,
) {
    val index = pages.indexOfFirst { it.id == pageId }
    val page = pages.getOrNull(index) ?: return
    val enabled = saving == null
    // Only for the page it was asked about: shared photos can bring another one to the screen.
    var deleting by remember(pageId) { mutableStateOf(false) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var ordering by rememberSaveable { mutableStateOf(false) }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Tool(R.drawable.ic_back, R.string.back, enabled, actions.back)
                Row(Modifier.weight(1f), Arrangement.Center, Alignment.CenterVertically) {
                    if (pages.size > 1) Tool(R.drawable.ic_previous, R.string.previous_page, enabled && index > 0) { actions.open(pages[index - 1].id) }
                    val number = stringResource(R.string.page_of, index + 1, pages.size)
                    if (pages.size == 1) Text(number, style = MaterialTheme.typography.titleMedium)
                    else TextButton({ ordering = true }, Modifier.weight(1f, fill = false).heightIn(min = 48.dp), enabled) {
                        Text(number, color = LocalContentColor.current, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    }
                    if (pages.size > 1) Tool(R.drawable.ic_next, R.string.next_page, enabled && index < pages.lastIndex) { actions.open(pages[index + 1].id) }
                }
                Box {
                    var open by remember { mutableStateOf(false) }
                    Tool(R.drawable.ic_more, R.string.more, enabled) { open = true }
                    DropdownMenu(open, { open = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.retake)) }, { open = false; actions.retake(page) })
                        if (pages.size > 1) DropdownMenuItem({ Text(stringResource(R.string.page_order)) }, { open = false; ordering = true })
                        DropdownMenuItem({ Text(stringResource(R.string.delete_page)) }, { open = false; deleting = true })
                    }
                }
            }
            Photo(page, load, enabled, actions.setCorners, Modifier.weight(1f).fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                // As wide as the button on the other side, so the hint stays in the middle.
                Spacer(Modifier.width(48.dp))
                Text(
                    stringResource(
                        when {
                            page.format == PageFormat.A4 -> R.string.a4_hint
                            page.quad == Quad.FULL -> R.string.no_edge_hint
                            else -> R.string.corners_hint
                        },
                    ),
                    Modifier.weight(1f).padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Tool(R.drawable.ic_undo, R.string.undo, enabled && canUndo) { actions.undo(page) }
            }
            if (saving == null) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatChoice(page.format) { actions.setFormat(page, it) }
                    Row {
                        Tool(R.drawable.ic_rotate, R.string.rotate, true) { actions.rotate(page) }
                        IconButton({ filtering = true }) {
                            Icon(painterResource(page.filter.icon), stringResource(R.string.filter_is, stringResource(page.filter.label)))
                        }
                    }
                }
            } else {
                val (done, total) = saving
                Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.saving_page, minOf(done + 1, total), total), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator({ done.toFloat() / total.coerceAtLeast(1) }, Modifier.fillMaxWidth())
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
                // Little padding, so that large text does not break in the middle of a word.
                val padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                OutlinedButton(actions.addPage, Modifier.weight(1f).heightIn(min = 52.dp), enabled, contentPadding = padding) {
                    Text(stringResource(R.string.add_page), textAlign = TextAlign.Center)
                }
                Button(actions.save, Modifier.weight(1f).heightIn(min = 52.dp), enabled, contentPadding = padding) {
                    Text(stringResource(R.string.save_pdf), textAlign = TextAlign.Center)
                }
            }
        }
    }
    if (filtering) FilterSheet(
        page, preview, pages.size, { actions.setFilter(page, it) }, { actions.setFilterForAll(it); filtering = false }, { filtering = false },
    )
    if (ordering) PagesSheet(pages, preview, actions.move, { ordering = false; actions.open(it.id) }) { ordering = false }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        confirmButton = { TextButton({ deleting = false; actions.delete(page) }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } },
        text = { Text(stringResource(R.string.delete_page_question)) },
    )
}

@Composable
private fun FormatChoice(format: PageFormat, onChange: (PageFormat) -> Unit) {
    val choices = listOf(PageFormat.ORIGINAL to R.string.crop_free, PageFormat.A4 to R.string.crop_a4)
    val colors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.tertiaryContainer, activeContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    )
    SingleChoiceSegmentedButtonRow {
        choices.forEachIndexed { i, (choice, label) ->
            SegmentedButton(choice == format, { onChange(choice) }, SegmentedButtonDefaults.itemShape(i, choices.size), colors = colors, icon = {}) {
                Text(stringResource(label), maxLines = 1)
            }
        }
    }
}

private class Loaded(val photo: String, val rotation: Int, val image: ImageBitmap?)

@Composable
private fun Photo(page: DraftPage, load: suspend (DraftPage) -> ImageBitmap?, enabled: Boolean, setCorners: (DraftPage, Quad) -> Unit, modifier: Modifier) {
    val loaded by produceState<Loaded?>(null, page.photo, page.rotation) { value = Loaded(page.photo, page.rotation, load(page)) }
    Box(modifier, Alignment.Center) {
        // Right after a change the old picture is still there; corners of the new page must not be drawn on it.
        val shown = loaded?.takeIf { it.photo == page.photo && it.rotation == page.rotation }
        when {
            shown == null -> CircularProgressIndicator()
            shown.image == null -> Text(stringResource(R.string.photo_unreadable), Modifier.padding(32.dp), textAlign = TextAlign.Center)
            else -> CornerEditor(
                shown.image,
                page.quad.rotated(page.rotation),
                { setCorners(page, it.rotated((360 - page.rotation) % 360)) },
                Modifier.fillMaxSize(),
                enabled,
                keepShape = page.format == PageFormat.A4,
            )
        }
    }
}

@Composable
private fun Tool(icon: Int, label: Int, enabled: Boolean, onClick: () -> Unit) =
    IconButton(onClick, enabled = enabled) { Icon(painterResource(icon), stringResource(label)) }
