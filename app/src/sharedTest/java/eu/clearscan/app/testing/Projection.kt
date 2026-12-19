package eu.clearscan.app.testing

import eu.clearscan.app.core.geometry.Corner
import eu.clearscan.app.core.geometry.Quad
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pinhole camera with focal length 0.6 * image diagonal looking at a sheet that is turned in its plane by [rotate]
 * degrees and tilted around both axes. [fill] is the share of the image height a sheet without tilt covers.
 */
fun projectSheet(
    tiltX: Float, tiltY: Float, rotate: Float, imageWidth: Int, imageHeight: Int,
    paperWidth: Float = 210f, paperHeight: Float = 297f, fill: Float = 0.7f,
): Quad {
    val f = 0.6 * hypot(imageWidth.toDouble(), imageHeight.toDouble())
    val distance = f * paperHeight / (fill * imageHeight)
    val ax = Math.toRadians(tiltX.toDouble())
    val ay = Math.toRadians(tiltY.toDouble())
    val az = Math.toRadians(rotate.toDouble())
    fun point(px: Double, py: Double): Corner {
        val x0 = px * cos(az) - py * sin(az)
        val y0 = px * sin(az) + py * cos(az)
        val y1 = y0 * cos(ax)
        val z1 = y0 * sin(ax)
        val x2 = x0 * cos(ay) + z1 * sin(ay)
        val z2 = -x0 * sin(ay) + z1 * cos(ay) + distance
        return Corner(
            ((f * x2 / z2 + imageWidth / 2.0) / imageWidth).toFloat(),
            ((f * y1 / z2 + imageHeight / 2.0) / imageHeight).toFloat(),
        )
    }
    val w = paperWidth / 2.0
    val h = paperHeight / 2.0
    return Quad(point(-w, -h), point(w, -h), point(w, h), point(-w, h))
}

fun projectA4(tiltX: Float, tiltY: Float): Quad = projectSheet(tiltX, tiltY, 0f, 3000, 4000)
