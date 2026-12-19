package eu.clearscan.app.core.geometry

import kotlin.math.hypot
import kotlin.math.sqrt

/** Focal length of a typical phone main camera, as a share of the image diagonal. */
private const val FOCAL_LENGTH = 0.6

private class Vec(val x: Double, val y: Double, val z: Double) {
    infix fun cross(o: Vec) = Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    infix fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
    operator fun times(k: Double) = Vec(x * k, y * k, z * k)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
}

/**
 * Width / height of the real paper, seen at an angle (Zhang & He, "Whiteboard scanning and image enhancement").
 * The focal length is assumed: with a tilt around one axis only, it cannot be derived from the photo.
 */
fun paperRatio(quad: Quad, imageWidth: Int, imageHeight: Int): Float {
    // The whole image is not a tilted sheet, it is the photo itself.
    if (quad == Quad.FULL) return imageWidth.toFloat() / imageHeight
    val f = FOCAL_LENGTH * hypot(imageWidth.toDouble(), imageHeight.toDouble())
    fun vec(c: Corner) = Vec((c.x - 0.5) * imageWidth, (c.y - 0.5) * imageHeight, 1.0)
    val m1 = vec(quad.topLeft)
    val m2 = vec(quad.topRight)
    val m3 = vec(quad.bottomLeft)
    val m4 = vec(quad.bottomRight)
    val k2 = ((m1 cross m4) dot m3) / ((m2 cross m4) dot m3)
    val k3 = ((m1 cross m4) dot m2) / ((m3 cross m4) dot m2)
    val n2 = m2 * k2 - m1
    val n3 = m3 * k3 - m1
    fun length(n: Vec) = sqrt((n.x * n.x + n.y * n.y) / (f * f) + n.z * n.z)
    val ratio = length(n2) / length(n3)
    if (ratio.isFinite() && ratio in 0.02..50.0) return ratio.toFloat()
    val width = hypot(m2.x - m1.x, m2.y - m1.y) + hypot(m4.x - m3.x, m4.y - m3.y)
    val height = hypot(m3.x - m1.x, m3.y - m1.y) + hypot(m4.x - m2.x, m4.y - m2.y)
    return (width / height).coerceIn(0.02, 50.0).toFloat()
}
