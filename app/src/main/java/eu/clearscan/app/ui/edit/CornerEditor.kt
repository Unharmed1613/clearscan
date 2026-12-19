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
import eu.clearscan.app.ui.theme.FrameBlue
import eu.clearscan.app.ui.theme.Navy
import kotlin.math.roundToInt

private const val ZOOM = 2.5f

private fun Rect.at(c: Corner) = Offset(left + c.x * width, top + c.y * height)

/** The photo with four corners to drag. [onChange] is called when a corner is let go. */
@Composable
fun CornerEditor(image: ImageBitmap, quad: Quad, onChange: (Quad) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val label = stringResource(R.string.corners_description)
    val current by rememberUpdatedState(quad)
    val change by rememberUpdatedState(onChange)
    // The shape and the corner under the finger while dragging.
    var dragged by remember { mutableStateOf<Pair<Quad, Int>?>(null) }

    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        // The margin keeps handles on the photo's edge reachable.
        val margin = with(density) { 24.dp.toPx() }
        val reach = with(density) { 36.dp.toPx() }
        val photo = remember(image, area, margin) {
            val scale = minOf((area.width - 2 * margin) / image.width, (area.height - 2 * margin) / image.height).coerceAtLeast(0.01f)
            val size = Size(image.width * scale, image.height * scale)
            Rect(Offset((area.width - size.width) / 2, (area.height - size.height) / 2), size)
        }
        Canvas(
            Modifier.fillMaxSize().testTag("corners").semantics { contentDescription = label }.systemGestureExclusion()
                .pointerInput(photo, enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = current
                        val index = start.corners.indices.minBy { (photo.at(start.corners[it]) - down.position).getDistance() }
                        val corner = photo.at(start.corners[index])
                        if ((corner - down.position).getDistance() > reach) return@awaitEachGesture
                        down.consume()
                        var shape = start
                        dragged = shape to index
                        try {
                            drag(down.id) { pointer ->
                                pointer.consume()
                                // Relative to where the finger went down, so the corner does not jump under it.
                                val to = corner + (pointer.position - down.position)
                                shape = shape.moved(index, Corner((to.x - photo.left) / photo.width, (to.y - photo.top) / photo.height))
                                dragged = shape to index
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
            shown.corners.forEachIndexed { i, c ->
                val at = photo.at(c)
                val radius = if (dragged?.second == i) 14.dp.toPx() else 11.dp.toPx()
                drawCircle(Navy, radius + 2.dp.toPx(), at)
                drawCircle(Color.White, radius, at)
                drawCircle(FrameBlue, radius - 4.dp.toPx(), at)
            }
        }

        dragged?.let { (shape, index) ->
            val point = photo.at(shape.corners[index])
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
