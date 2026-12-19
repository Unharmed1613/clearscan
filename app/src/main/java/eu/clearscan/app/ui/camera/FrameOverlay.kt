package eu.clearscan.app.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.ui.theme.FrameBlue
import eu.clearscan.app.ui.theme.Navy

@Composable
fun FrameOverlay(quad: Quad?, modifier: Modifier) = Canvas(modifier) {
    if (quad == null) return@Canvas
    val path = Path().apply {
        quad.corners.forEachIndexed { i, c ->
            val x = c.x * size.width
            val y = c.y * size.height
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(path, FrameBlue.copy(alpha = 0.16f))
    // The dark line underneath keeps the frame visible on white paper.
    drawPath(path, Navy.copy(alpha = 0.6f), style = Stroke(5.dp.toPx(), join = StrokeJoin.Round))
    drawPath(path, FrameBlue, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
}
