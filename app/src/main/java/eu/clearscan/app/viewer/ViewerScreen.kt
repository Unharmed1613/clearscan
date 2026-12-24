package eu.clearscan.app.viewer

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R
import eu.clearscan.app.core.viewer.PageBounds
import eu.clearscan.app.core.viewer.PageLayout
import eu.clearscan.app.core.viewer.PageSize
import eu.clearscan.app.core.viewer.ViewerAnchor
import eu.clearscan.app.core.viewer.ViewerTransform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** [rename] and [delete] are null for files that are not the app's own scans; their entries are left out then. */
class ViewerActions(
    val back: () -> Unit = {},
    val share: () -> Unit = {},
    val print: () -> Unit = {},
    val export: () -> Unit = {},
    val rename: (() -> Unit)? = null,
    val delete: (() -> Unit)? = null,
)

@Composable
fun ViewerScreen(name: String, pages: PdfPages, sizes: List<PageSize>, canPrint: Boolean, actions: ViewerActions) {
    val position = rememberSaveable(saver = ViewerPosition.Saver) { ViewerPosition(null) }
    var jumping by rememberSaveable { mutableStateOf(false) }
    var printBlocked by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding()) {
        ViewerBar(name, actions.back) { close ->
            Entry(R.string.share) { close(); actions.share() }
            Entry(R.string.print) { close(); if (canPrint) actions.print() else printBlocked = true }
            Entry(R.string.export) { close(); actions.export() }
            actions.rename?.let { Entry(R.string.rename) { close(); it() } }
            actions.delete?.let { Entry(R.string.delete) { close(); it() } }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).clipToBounds()) {
            val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
            val width = constraints.maxWidth.coerceAtLeast(1)
            val height = constraints.maxHeight.coerceAtLeast(1)
            val layout = remember(sizes, width, height, gap) { PageLayout(sizes, width, height, gap).also { position.use(it, width, height) } }
            Pages(pages, sizes, layout, position, width, height)
            val current by remember(layout) { derivedStateOf { layout.currentPage(position.transform) } }
            val jump = stringResource(R.string.go_to_page)
            Surface(
                { jumping = true },
                Modifier.align(Alignment.BottomCenter).padding(12.dp).heightIn(min = 48.dp).semantics { onClick(jump) { jumping = true; true } },
                shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            ) {
                Box(Modifier.padding(horizontal = 20.dp), Alignment.Center) {
                    Text(stringResource(R.string.page_number, current + 1, sizes.size), style = MaterialTheme.typography.labelLarge)
                }
            }
            if (jumping) JumpDialog(sizes.size, { position.move(layout.toPage(it, position.transform)); jumping = false }) { jumping = false }
        }
    }
    if (printBlocked) AlertDialog(
        onDismissRequest = { printBlocked = false },
        confirmButton = { TextButton({ printBlocked = false }) { Text(stringResource(android.R.string.ok)) } },
        text = { Text(stringResource(R.string.print_protected)) },
    )
}

/** Name of the file, the way back and, if there is something to choose, the menu. [entries] get a function that closes it. */
@Composable
fun ViewerBar(name: String, back: () -> Unit, entries: (@Composable (close: () -> Unit) -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    val tint = MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(back) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.go_back), tint = tint) }
        Text(
            name, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() }, color = tint,
            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium,
        )
        if (entries != null) Box {
            IconButton({ open = true }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more), tint = tint) }
            DropdownMenu(open, { open = false }) { entries { open = false } }
        }
    }
}

@Composable
private fun Entry(label: Int, onClick: () -> Unit) = DropdownMenuItem({ Text(stringResource(label)) }, onClick)

/** Where the user is in the document. Survives turning the phone, because it is saved as an anchor and not in pixels. */
private class ViewerPosition(private var anchor: ViewerAnchor?) {
    private var layout: PageLayout? = null
    private var window = IntSize.Zero
    var transform by mutableStateOf(ViewerTransform())
        private set

    fun use(next: PageLayout, width: Int, height: Int) {
        val old = layout
        val sameWindow = window == IntSize(width, height)
        val at = if (old != null) old.anchor(transform) else anchor
        layout = next
        window = IntSize(width, height)
        // The real page sizes arrive a moment after the first page; whoever is still at the top stays there.
        val untouched = old != null && sameWindow && transform.y <= 0f && transform.zoom == 1f
        transform = if (at == null || untouched) next.clamp(ViewerTransform()) else next.restore(at)
    }

    fun move(to: ViewerTransform) { transform = to }

    companion object {
        val Saver = Saver<ViewerPosition, List<Float>>(
            save = { p -> (p.layout?.anchor(p.transform) ?: p.anchor)?.let { listOf(it.page.toFloat(), it.fraction, it.xFraction, it.zoom) } ?: emptyList() },
            restore = { ViewerPosition(if (it.size == 4) ViewerAnchor(it[0].toInt(), it[1], it[2], it[3]) else null) },
        )
    }
}

/** A sharp cut-out: [area] of the page when it is [pageWidth] pixels wide. */
private class Detail(val image: ImageBitmap, val area: IntRect, val pageWidth: Float)

/** [image] is null if the page cannot be rendered. */
private class Rendered(val image: ImageBitmap?)

@Composable
private fun Pages(pages: PdfPages, sizes: List<PageSize>, layout: PageLayout, position: ViewerPosition, width: Int, height: Int) {
    val details = remember(pages, width) { mutableStateMapOf<Int, Detail>() }
    val cache = remember(pages, width) {
        object : LruCache<Int, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt().coerceAtLeast(1)) {
            override fun sizeOf(key: Int, value: Bitmap) = (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    // Sharp again as soon as the page rests. A new movement cancels what is not finished yet.
    LaunchedEffect(layout, pages) {
        snapshotFlow { position.transform }.collectLatest { t ->
            val visible = layout.visible(t)
            details.keys.filter { it !in visible }.forEach { details.remove(it) }
            delay(150)
            for (i in visible) {
                val bounds = layout.bounds(i, t)
                val basePixels = width.toDouble() * layout.bounds(i, ViewerTransform()).height
                if (t.zoom <= 1f && basePixels <= MAX_BASE_PIXELS) { details.remove(i); continue }
                val area = bounds.windowPart(width, height) ?: continue
                val image = attempt { pages.render(i, bounds.width.roundToInt(), area) }
                if (image != null) details[i] = Detail(image.asImageBitmap(), area, bounds.width)
            }
        }
    }

    val shown by remember(layout) {
        derivedStateOf { layout.visible(position.transform).let { (it.first - 1).coerceAtLeast(0)..(it.last + 1).coerceAtMost(sizes.lastIndex) } }
    }
    Box(Modifier.fillMaxSize().testTag("pages").viewerGestures(layout, position).scrolling(layout, position, height)) {
        for (i in shown) key(i) {
            val base by produceState(cache[i]?.let { Rendered(it.asImageBitmap()) }, pages, width) {
                if (value == null) value = Rendered(attempt { pages.render(i, width) }?.also { cache.put(i, it) }?.asImageBitmap())
            }
            Page(i, sizes.size, { layout.bounds(i, position.transform) }, width, height, base) { details[i] }
        }
    }
}

/** The node covers only the part in the window: a page can be longer than Compose allows a node to be. */
@Composable
private fun Page(index: Int, count: Int, bounds: () -> PageBounds, width: Int, height: Int, base: Rendered?, detail: () -> Detail?) {
    val unreadable = base != null && base.image == null
    val description = stringResource(R.string.page_of, index + 1, count) + if (unreadable) ". " + stringResource(R.string.page_unreadable) else ""
    Box(
        Modifier
            .layout { measurable, _ ->
                val part = bounds().let { b -> b.windowPart(width, height)?.translate(b.left.roundToInt(), b.top.roundToInt()) } ?: IntRect.Zero
                val placeable = measurable.measure(Constraints.fixed(part.width, part.height))
                layout(part.width, part.height) { placeable.place(part.left.coerceAtLeast(0), part.top.coerceAtLeast(0)) }
            }
            .clipToBounds()
            .drawBehind { drawPage(bounds(), base?.image, detail()) }
            .semantics(mergeDescendants = true) { contentDescription = description },
        Alignment.Center,
    ) {
        if (unreadable) {
            Text(stringResource(R.string.page_unreadable), Modifier.padding(24.dp), color = Color(0xFF43505C), textAlign = TextAlign.Center)
        }
    }
}

private fun DrawScope.drawPage(bounds: PageBounds, base: ImageBitmap?, detail: Detail?) {
    // The node starts at the window edge if the page starts before it.
    val left = minOf(bounds.left, 0f)
    val top = minOf(bounds.top, 0f)
    drawRect(Color.White, Offset(left, top), Size(bounds.width, bounds.height))
    if (base != null) {
        drawImage(
            base, dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize(bounds.width.roundToInt(), bounds.height.roundToInt()), filterQuality = FilterQuality.Medium,
        )
    }
    if (detail != null) {
        val scale = bounds.width / detail.pageWidth
        val from = Offset(left + detail.area.left * scale, top + detail.area.top * scale)
        drawImage(
            detail.image, dstOffset = IntOffset(from.x.roundToInt(), from.y.roundToInt()),
            dstSize = IntSize(ceil(detail.area.width * scale).toInt(), ceil(detail.area.height * scale).toInt()),
        )
    }
}

/** The part of the page in the window, in pixels of the page, or null if there is none. */
private fun PageBounds.windowPart(windowWidth: Int, windowHeight: Int): IntRect? {
    val part = IntRect(
        floor(maxOf(0f, -left)).toInt(), floor(maxOf(0f, -top)).toInt(),
        ceil(minOf(width, windowWidth - left)).toInt(), ceil(minOf(height, windowHeight - top)).toInt(),
    )
    return part.takeIf { it.width > 0 && it.height > 0 }
}

private suspend fun attempt(render: suspend () -> Bitmap): Bitmap? = try {
    render()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
} catch (_: OutOfMemoryError) {
    null
}

/** For TalkBack, which scrolls without touching. */
private fun Modifier.scrolling(layout: PageLayout, position: ViewerPosition, height: Int) = semantics {
    val end = layout.clamp(position.transform.copy(y = Float.MAX_VALUE)).y
    verticalScrollAxisRange = ScrollAxisRange({ position.transform.y.coerceAtLeast(0f) }, { end.coerceAtLeast(0f) })
    scrollBy { _, y ->
        val before = position.transform
        position.move(layout.clamp(before.copy(y = before.y + y.coerceIn(-height.toFloat(), height.toFloat()))))
        position.transform != before
    }
}

/** Drag with run-out, two fingers, double tap. */
@Composable
private fun Modifier.viewerGestures(layout: PageLayout, position: ViewerPosition): Modifier {
    val scope = rememberCoroutineScope()
    val running = remember { arrayOfNulls<Job>(1) }
    return this
        .pointerInput(layout) {
            detectTapGestures(onDoubleTap = { at ->
                val t = position.transform
                position.move(layout.zoomBy(t, (if (t.zoom > 1.01f) 1f else DOUBLE_TAP_ZOOM) / t.zoom, at.x, at.y))
            })
        }
        .pointerInput(layout) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                running[0]?.cancel()
                val tracker = VelocityTracker()
                var fingers = 1
                var moving = false
                var travelled = Offset.Zero
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size != fingers) {
                        fingers = pressed.size
                        tracker.resetTracking()
                    }
                    val pan = event.calculatePan()
                    travelled += pan
                    if (!moving && (fingers > 1 || travelled.getDistance() > viewConfiguration.touchSlop)) moving = true
                    if (!moving) continue
                    if (fingers == 1) tracker.addPosition(pressed[0].uptimeMillis, pressed[0].position)
                    var t = position.transform
                    if (fingers > 1) {
                        val centre = event.calculateCentroid()
                        if (centre != Offset.Unspecified) t = layout.zoomBy(t, event.calculateZoom(), centre.x, centre.y)
                    }
                    position.move(layout.clamp(t.copy(x = t.x - pan.x, y = t.y - pan.y)))
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
                if (!moving || fingers != 1) return@awaitEachGesture
                val limit = viewConfiguration.maximumFlingVelocity
                val speed = tracker.calculateVelocity(androidx.compose.ui.unit.Velocity(limit, limit))
                // Pages are read straight down: a slightly slanted swipe must not drift sideways.
                val x = if (abs(speed.x) < abs(speed.y) / 2) 0f else speed.x
                running[0] = scope.launch {
                    var last = Offset.Zero
                    AnimationState(Offset.VectorConverter, Offset.Zero, AnimationVector2D(x, speed.y)).animateDecay(splineBasedDecay(this@pointerInput)) {
                        val step = value - last
                        last = value
                        val before = position.transform
                        position.move(layout.clamp(before.copy(x = before.x - step.x, y = before.y - step.y)))
                        if (step != Offset.Zero && position.transform == before) cancelAnimation()
                    }
                }
            }
        }
}

private const val DOUBLE_TAP_ZOOM = 2.5f

/** Beyond this a whole page is rendered smaller than the window, see [PdfPages.render]. */
private const val MAX_BASE_PIXELS = 16_000_000.0
