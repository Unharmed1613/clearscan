package eu.clearscan.app.ui.scans

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.clearscan.app.R
import eu.clearscan.app.cloud.CloudLink
import eu.clearscan.app.scans.Scan
import eu.clearscan.app.scans.Upload
import eu.clearscan.app.scans.UploadState
import eu.clearscan.app.scans.keptAt
import eu.clearscan.app.share.PDF_TYPE
import eu.clearscan.app.share.shareIntent
import eu.clearscan.app.ui.InfoButton
import eu.clearscan.app.ui.save.NameDialog
import eu.clearscan.app.viewer.viewScan
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class ScansActions(
    val open: (Scan) -> Unit = {},
    val share: (Scan) -> Unit = {},
    val export: (Scan) -> Unit = {},
    val rename: (Scan, String) -> Unit = { _, _ -> },
    val delete: (Scan) -> Unit = {},
    val upload: (Scan) -> Unit = {},
    val scan: () -> Unit = {},
    val hintSeen: () -> Unit = {},
    val defaultApp: () -> Unit = {},
    val info: () -> Unit = {},
    val cloud: () -> Unit = {},
)

/** [tell] shows a string resource to the user. */
@Composable
fun ScansRoute(model: ScansViewModel, justSaved: String?, toCamera: () -> Unit, openInfo: () -> Unit, openCloud: () -> Unit, tell: (Int) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scans by model.scans.collectAsStateWithLifecycle()
    val loaded by model.loaded.collectAsStateWithLifecycle()
    val link by model.link.collectAsStateWithLifecycle()
    val hint by model.hint.collectAsStateWithLifecycle()
    // Survives the file dialog even if Android removes the app in the meantime.
    var exporting by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF_TYPE)) { target ->
        val id = exporting
        exporting = null
        if (target != null && id != null) model.export(id, target)
    }
    var helping by rememberSaveable { mutableStateOf(false) }
    var defaultApp by remember { mutableStateOf<DefaultPdfApp>(DefaultPdfApp.None) }
    LifecycleResumeEffect(helping) {
        model.refresh()
        // Asked again after a visit to the settings.
        if (helping) defaultApp = defaultPdfApp(context)
        onPauseOrDispose { }
    }
    if (loaded) ScansScreen(
        scans, justSaved, hint && link == null, model::thumbnail,
        ScansActions(
            open = { context.startActivity(viewScan(context, it.id)) },
            share = { scope.launch { context.startActivity(Intent.createChooser(shareIntent(model.address(it)), null)) } },
            export = {
                exporting = it.id
                try { picker.launch("${it.name}.pdf") } catch (_: ActivityNotFoundException) { tell(R.string.no_picker) }
            },
            rename = model::rename,
            delete = model::delete,
            upload = model::upload,
            scan = toCamera,
            hintSeen = model::hintSeen,
            defaultApp = { helping = true },
            info = openInfo,
            cloud = openCloud,
        ),
        link,
    )
    if (helping) DefaultAppHelp(
        defaultApp,
        { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", it, null))) },
    ) { helping = false }
}

/** The scan with the id [justSaved] offers what most people want to do next. */
@Composable
fun ScansScreen(scans: List<Scan>, justSaved: String?, showHint: Boolean, thumbnail: suspend (Scan) -> ImageBitmap?, actions: ScansActions, link: CloudLink? = null) {
    var renaming by remember { mutableStateOf<Scan?>(null) }
    var deleting by remember { mutableStateOf<Scan?>(null) }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.tab_scans), Modifier.weight(1f).semantics { heading() },
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge,
            )
            InfoButton(actions.info, MaterialTheme.colorScheme.onSurfaceVariant)
            Menu(stringResource(R.string.more)) { close ->
                Entry(R.string.cloud) { close(); actions.cloud() }
                Entry(R.string.default_app) { close(); actions.defaultApp() }
            }
        }
        if (scans.isEmpty()) Empty(actions.scan) else {
            val list = rememberLazyListState()
            // The new scan is on top, wherever the list was before.
            LaunchedEffect(justSaved) { if (justSaved != null) list.scrollToItem(0) }
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 16.dp)) {
                if (showHint) item("hint") { Hint(actions.hintSeen) }
                items(scans, key = { it.id }) { scan ->
                    SwipeToDelete({ deleting = scan }) {
                        Row(scan, scan.id == justSaved, thumbnail, actions, link, { renaming = scan }, { deleting = scan })
                    }
                }
            }
        }
    }
    renaming?.let { scan ->
        NameDialog(R.string.rename_title, R.string.rename, scan.name, { actions.rename(scan, it); renaming = null }) { renaming = null }
    }
    deleting?.let { scan -> DeleteDialog(scan.name, scan.keptAt, { actions.delete(scan); deleting = null }) { deleting = null } }
}

/** [keptAt] is the cloud service that keeps its copy. */
@Composable
fun DeleteDialog(name: String, keptAt: String?, onDelete: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.delete_scan_title, name)) },
    text = { Text(stringResource(R.string.delete_scan_text) + keptAt?.let { " " + stringResource(R.string.delete_scan_cloud, it) }.orEmpty()) },
    confirmButton = { TextButton(onDelete) { Text(stringResource(R.string.delete)) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
)

/**
 * A swipe to either side only asks. The row goes back to its place, for the answer may be no.
 * Not Material's SwipeToDismissBox: it lets a row that is pulled aside slowly slide back without a word.
 */
@Composable
private fun SwipeToDelete(ask: () -> Unit, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val far = with(LocalDensity.current) { 96.dp.toPx() }
    val fast = with(LocalDensity.current) { 600.dp.toPx() }
    Box(
        Modifier.draggable(
            rememberDraggableState { by -> scope.launch { offset.snapTo(offset.value + by) } },
            Orientation.Horizontal,
            onDragStopped = { speed ->
                val x = offset.value
                // A flick counts as well, unless it goes back.
                if (abs(x) > far || abs(speed) > fast && speed * x > 0) ask()
                offset.animateTo(0f)
            },
        ),
    ) {
        if (offset.value != 0f) Box(
            Modifier.matchParentSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp),
            if (offset.value < 0) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft,
        ) { Icon(painterResource(R.drawable.ic_delete), null, tint = MaterialTheme.colorScheme.onErrorContainer) }
        Box(Modifier.absoluteOffset { IntOffset(offset.value.roundToInt(), 0) }.background(MaterialTheme.colorScheme.surface)) { content() }
    }
}

@Composable
private fun Row(scan: Scan, fresh: Boolean, thumbnail: suspend (Scan) -> ImageBitmap?, actions: ScansActions, link: CloudLink?, rename: () -> Unit, delete: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, scan.id) { value = thumbnail(scan) }
    Column(Modifier.fillMaxWidth().clickable { actions.open(scan) }.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape(4.dp)
            Box(Modifier.size(56.dp, 76.dp).clip(shape).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)) {
                image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(scan.name, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(details(scan), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                uploadLine(scan.upload, link)?.let { (text, problem) ->
                    Text(text, color = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Menu(stringResource(R.string.more_for, scan.name)) { close ->
                // Right after saving the two buttons below say the same.
                if (!fresh) {
                    Entry(R.string.share) { close(); actions.share(scan) }
                    Entry(R.string.export) { close(); actions.export(scan) }
                }
                val upload = scan.upload?.takeIf { it.linkId == link?.id }
                if (link != null && upload == null) Entry(stringResource(R.string.upload_to, link.service.title)) { close(); actions.upload(scan) }
                if (upload?.state == UploadState.FULL || upload?.state == UploadState.FAILED) Entry(R.string.upload_again) { close(); actions.upload(scan) }
                Entry(R.string.rename) { close(); rename() }
                Entry(R.string.delete) { close(); delete() }
            }
        }
        if (fresh) FlowRow(Modifier.padding(top = 8.dp, end = 12.dp), Arrangement.spacedBy(8.dp)) {
            Button({ actions.share(scan) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.share)) }
            FilledTonalButton({ actions.export(scan) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.export)) }
        }
    }
}

/** The text, and whether it is a problem. A copy in the cloud stays true after disconnecting, the rest concerns only the connection it was meant for. */
@Composable
private fun uploadLine(upload: Upload?, link: CloudLink?): Pair<String, Boolean>? {
    if (upload == null || upload.state != UploadState.DONE && upload.linkId != link?.id) return null
    val text = when (upload.state) {
        UploadState.WAITING -> if (link?.signInAgain == true) R.string.upload_signed_out else R.string.upload_waiting
        UploadState.DONE -> R.string.upload_done
        UploadState.FULL -> R.string.upload_full
        UploadState.FAILED -> R.string.upload_failed
    }
    return stringResource(text, upload.service.title) to (text != R.string.upload_waiting && text != R.string.upload_done)
}

@Composable
private fun details(scan: Scan): String {
    val date = DateUtils.formatDateTime(LocalContext.current, scan.createdAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH)
    return if (scan.pageCount == 0) date else date + " · " + pluralStringResource(R.plurals.pages, scan.pageCount, scan.pageCount)
}

@Composable
private fun Menu(label: String, entries: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(painterResource(R.drawable.ic_more), label, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        DropdownMenu(open, { open = false }) { entries { open = false } }
    }
}

@Composable
private fun Entry(label: Int, onClick: () -> Unit) = Entry(stringResource(label), onClick)

@Composable
private fun Entry(label: String, onClick: () -> Unit) = DropdownMenuItem({ Text(label) }, onClick)

@Composable
private fun Hint(seen: () -> Unit) = Surface(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), RoundedCornerShape(12.dp), MaterialTheme.colorScheme.secondaryContainer,
) {
    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
        Text(stringResource(R.string.local_hint), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
        TextButton(seen, Modifier.align(Alignment.End)) { Text(stringResource(R.string.understood)) }
    }
}

@Composable
private fun Empty(scan: () -> Unit) = Box(Modifier.fillMaxSize(), Alignment.Center) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(32.dp).widthIn(max = 420.dp), Arrangement.spacedBy(24.dp), Alignment.CenterHorizontally) {
        Text(stringResource(R.string.no_scans), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Button(scan, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.scan_letter)) }
    }
}
