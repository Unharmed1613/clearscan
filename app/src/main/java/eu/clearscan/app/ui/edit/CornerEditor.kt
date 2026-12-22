package eu.clearscan.app.ui.edit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eu.clearscan.app.R
import eu.clearscan.app.core.geometry.Corner
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.core.geometry.Sheet
import eu.clearscan.app.ui.theme.FrameBlue
import eu.clearscan.app.ui.theme.Navy
import kotlin.math.roundToInt

private const val ZOOM = 2.5f

private fun Rect.at(c: Corner) = Offset(left + c.x * width, top + c.y * height)
private fun Rect.cornerAt(p: Offset) = Corner((p.x - left) / width, (p.y - top) / height)

/** What the finger holds. */
private sealed interface Grip {
    data class OneCorner(val index: Int) : Grip
    /** The side from corner [index] to the next one. */
    data class Side(val index: Int) : Grip
    data object Whole : Grip
}

private fun middle(quad: Quad, side: Int): Corner {
    val a = quad.corners[side]
    val b = quad.corners[(side + 1) % 4]
    return Corner((a.x + b.x) / 2, (a.y + b.y) / 2)
}

private fun distanceToLine(p: Offset, a: Offset, b: Offset): Float {
    val ab = b - a
    val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / ab.getDistanceSquared()).coerceIn(0f, 1f)
    return (p - (a + ab * t)).getDistance()
}

private fun isInside(p: Offset, shape: List<Offset>) = shape.indices.all { i ->
    val a = shape[i]
    val b = shape[(i + 1) % shape.size]
    (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x) >= 0f
}

private fun gripAt(p: Offset, shape: List<Offset>, keepShape: Boolean, cornerReach: Float, sideReach: Float): Grip? {
    val corner = shape.indices.minBy { (shape[it] - p).getDistance() }
    if ((shape[corner] - p).getDistance() <= cornerReach) return Grip.OneCorner(corner)
    if (keepShape) return Grip.Whole.takeIf { isInside(p, shape) }
    val side = shape.indices.minBy { distanceToLine(p, shape[it], shape[(it + 1) % 4]) }
    return Grip.Side(side).takeIf { distanceToLine(p, shape[side], shape[(side + 1) % 4]) <= sideReach }
}

/**
 * The photo with a frame to drag by its corners and sides. With [keepShape] the corners change only the size,
 * and the frame moves as a whole. [onChange] is called when the finger is lifted.
 */
@Composable
fun CornerEditor(
    image: ImageBitmap,
    quad: Quad,
    onChange: (Quad) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keepShape: Boolean = false,
) {
    val label = stringResource(R.string.corners_description)
    val current by rememberUpdatedState(quad)
    val change by rememberUpdatedState(onChange)
    // The shape and what the finger holds while dragging.
    var dragged by remember { mutableStateOf<Pair<Quad, Grip>?>(null) }

    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        // The margin keeps handles on the photo's edge reachable.
        val margin = with(density) { 24.dp.toPx() }
        val reach = with(density) { 36.dp.toPx() }
        val sideReach = with(density) { 24.dp.toPx() }
        val photo = remember(image, area, margin) {
            val scale = minOf((area.width - 2 * margin) / image.width, (area.height - 2 * margin) / image.height).coerceAtLeast(0.01f)
            val size = Size(image.width * scale, image.height * scale)
            Rect(Offset((area.width - size.width) / 2, (area.height - size.height) / 2), size)
        }
        Canvas(
            Modifier.fillMaxSize().testTag("corners").semantics { contentDescription = label }.systemGestureExclusion()
                .pointerInput(photo, enabled, keepShape) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = current
                        val grip = gripAt(down.position, start.corners.map(photo::at), keepShape, reach, sideReach) ?: return@awaitEachGesture
                        down.consume()
                        val sheet = Sheet(start)
                        var shape = start
                        dragged = shape to grip
                        try {
                            drag(down.id) { pointer ->
                                pointer.consume()
                                // Relative to where the finger went down, so nothing jumps under it.
                                fun from(c: Corner) = photo.cornerAt(photo.at(c) + (pointer.position - down.position))
                                shape = when (grip) {
                                    is Grip.OneCorner -> {
                                        val to = from(start.corners[grip.index])
                                        if (keepShape) sheet.scaled(grip.index, to) else shape.moved(grip.index, to)
                                    }
                                    is Grip.Side -> sheet.sideMoved(grip.index, from(middle(start, grip.index)))
                                    Grip.Whole -> sheet.moved(photo.cornerAt(down.position), photo.cornerAt(pointer.position))
                                }
                                dragged = shape to grip
                            }
                            if (shape != start) change(shape)
                        } finally {
                            dragged = null
                        }
                    }
                },
        ) {
            drawPhoto(image, photo)
            val shown = dragged?.first ?: quad
            val outline = outline(shown, photo)
            // Everything that will be cut off is dimmed.
            drawPath(
                Path().apply { fillType = PathFillType.EvenOdd; addRect(photo); addPath(outline) },
                Color.Black.copy(alpha = 0.45f),
            )
            drawPath(outline, FrameBlue, style = Stroke(2.5.dp.toPx()))
            if (!keepShape) repeat(4) { i ->
                val a = photo.at(shown.corners[i])
                val b = photo.at(shown.corners[(i + 1) % 4])
                val half = (b - a) / (b - a).getDistance() * 12.dp.toPx()
                val at = photo.at(middle(shown, i))
                val extra = if (dragged?.second == Grip.Side(i)) 3.dp.toPx() else 0f
                drawLine(Navy, at - half, at + half, 10.dp.toPx() + extra, StrokeCap.Round)
                drawLine(Color.White, at - half, at + half, 6.dp.toPx() + extra, StrokeCap.Round)
            }
            shown.corners.forEachIndexed { i, c ->
                val at = photo.at(c)
                val radius = if (dragged?.second == Grip.OneCorner(i)) 14.dp.toPx() else 11.dp.toPx()
                drawCircle(Navy, radius + 2.dp.toPx(), at)
                drawCircle(Color.White, radius, at)
                drawCircle(FrameBlue, radius - 4.dp.toPx(), at)
            }
        }

        dragged?.let { (shape, grip) ->
            val point = when (grip) {
                is Grip.OneCorner -> photo.at(shape.corners[grip.index])
                is Grip.Side -> photo.at(middle(shape, grip.index))
                Grip.Whole -> return@let
            }
            // On the side away from the finger.
            val side = if (point.x < area.width / 2) Alignment.TopEnd else Alignment.TopStart
            Box(Modifier.align(side).size(128.dp).testTag("magnifier").clip(CircleShape).border(3.dp, Color.White, CircleShape)) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color.Black)
                    withTransform({
                        translate(center.x - point.x * ZOOM, center.y - point.y * ZOOM)
                        scale(ZOOM, ZOOM, Offset.Zero)
                    }) {
                        drawPhoto(image, photo)
                        drawPath(outline(shape, photo), FrameBlue, style = Stroke(2.dp.toPx() / ZOOM))
                    }
                    drawCircle(FrameBlue, 3.dp.toPx(), center)
                }
            }
        }
    }
}

private fun outline(quad: Quad, photo: Rect) = Path().apply {
    quad.corners.forEachIndexed { i, c -> photo.at(c).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
    close()
}

private fun DrawScope.drawPhoto(image: ImageBitmap, photo: Rect) = drawImage(
    image,
    dstOffset = IntOffset(photo.left.roundToInt(), photo.top.roundToInt()),
    dstSize = IntSize(photo.width.roundToInt(), photo.height.roundToInt()),
)
