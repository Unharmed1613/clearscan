package eu.clearscan.app.core.geometry

/**
 * Changes a frame within the plane of the paper: however tilted the photo is, right angles and,
 * for [scaled] and [moved], the proportions of the sheet stay. What would leave the photo stops at its edge.
 * All changes start from [start], so one instance serves one whole drag.
 */
class Sheet(private val start: Quad) {
    /** In the plane of the paper, where [start] is the square from 0 to 1. */
    private data class Area(val left: Double, val top: Double, val right: Double, val bottom: Double)
    private val whole = Area(0.0, 0.0, 1.0, 1.0)

    // x = (a u + b v + c) / (g u + h v + 1), y = (d u + e v + f) / (g u + h v + 1)
    private val a: Double; private val b: Double; private val c: Double
    private val d: Double; private val e: Double; private val f: Double
    private val g: Double; private val h: Double

    init {
        val x = start.corners.map { it.x.toDouble() }
        val y = start.corners.map { it.y.toDouble() }
        val dx1 = x[1] - x[2]; val dx2 = x[3] - x[2]; val dx3 = x[0] - x[1] + x[2] - x[3]
        val dy1 = y[1] - y[2]; val dy2 = y[3] - y[2]; val dy3 = y[0] - y[1] + y[2] - y[3]
        val det = dx1 * dy2 - dx2 * dy1
        g = (dx3 * dy2 - dx2 * dy3) / det
        h = (dx1 * dy3 - dx3 * dy1) / det
        a = x[1] - x[0] + g * x[1]; b = x[3] - x[0] + h * x[3]; c = x[0]
        d = y[1] - y[0] + g * y[1]; e = y[3] - y[0] + h * y[3]; f = y[0]
    }

    /** Pulls [corner] (0..3, clockwise from the top left) towards [to]; the opposite corner stays. */
    fun scaled(corner: Int, to: Corner): Quad {
        val (u, v) = onPaper(to)
        val isRight = corner == 1 || corner == 2
        val isBottom = corner == 2 || corner == 3
        val size = ((if (isRight) u else 1 - u) + (if (isBottom) v else 1 - v)) / 2
        return towards(
            whole,
            Area(
                left = if (isRight) 0.0 else 1 - size,
                top = if (isBottom) 0.0 else 1 - size,
                right = if (isRight) size else 1.0,
                bottom = if (isBottom) size else 1.0,
            ),
        ).quad()
    }

    /** Pulls one side (0 top, 1 right, 2 bottom, 3 left) to [to]; its ends slide along the neighbouring sides. */
    fun sideMoved(side: Int, to: Corner): Quad {
        val (u, v) = onPaper(to)
        return towards(
            whole,
            when (side) {
                0 -> whole.copy(top = v)
                1 -> whole.copy(right = u)
                2 -> whole.copy(bottom = v)
                else -> whole.copy(left = u)
            },
        ).quad()
    }

    /** Moves the whole frame as the finger went. One direction after the other, so it can slide along the edge of the photo. */
    fun moved(from: Corner, to: Corner): Quad {
        val (u0, v0) = onPaper(from)
        val (u1, v1) = onPaper(to)
        val across = towards(whole, whole.copy(left = u1 - u0, right = 1 + u1 - u0))
        return towards(across, across.copy(top = v1 - v0, bottom = 1 + v1 - v0)).quad()
    }

    private fun onPaper(p: Corner): Pair<Double, Double> {
        val m11 = a - g * p.x; val m12 = b - h * p.x; val r1 = p.x - c
        val m21 = d - g * p.y; val m22 = e - h * p.y; val r2 = p.y - f
        val det = m11 * m22 - m12 * m21
        return (r1 * m22 - r2 * m12) / det to (m11 * r2 - m21 * r1) / det
    }

    /** The last usable frame on the way from [from] (usable) to [to]. */
    private fun towards(from: Area, to: Area): Area {
        fun at(t: Double) = Area(
            from.left + (to.left - from.left) * t, from.top + (to.top - from.top) * t,
            from.right + (to.right - from.right) * t, from.bottom + (to.bottom - from.bottom) * t,
        )
        if (quadOrNull(to) != null) return to
        var good = 0.0
        var bad = 1.0
        repeat(20) {
            val middle = (good + bad) / 2
            if (quadOrNull(at(middle)) != null) good = middle else bad = middle
        }
        return at(good)
    }

    private fun Area.quad() = quadOrNull(this) ?: start

    private fun quadOrNull(area: Area): Quad? {
        fun point(u: Double, v: Double): Corner? {
            val w = g * u + h * v + 1
            if (!(w > 0)) return null
            val x = (a * u + b * v + c) / w
            val y = (d * u + e * v + f) / w
            // Rounding must not count as leaving the photo.
            if (x !in -ROUNDING..1 + ROUNDING || y !in -ROUNDING..1 + ROUNDING) return null
            return Corner(x.coerceIn(0.0, 1.0).toFloat(), y.coerceIn(0.0, 1.0).toFloat())
        }
        return Quad(
            point(area.left, area.top) ?: return null,
            point(area.right, area.top) ?: return null,
            point(area.right, area.bottom) ?: return null,
            point(area.left, area.bottom) ?: return null,
        ).takeIf { it.isValid() }
    }

    private companion object { const val ROUNDING = 1e-5 }
}

/**
 * A frame in the shape of A4. Paper that is A4 already keeps its corners; anything else gets an upright
 * frame around it, as far as the photo reaches.
 */
fun Quad.toA4(imageWidth: Int, imageHeight: Int): Quad {
    val ratio = paperRatio(this, imageWidth, imageHeight)
    if (isA4(ratio)) return this
    val a4 = if (ratio > 1f) LONG_MM / SHORT_MM else SHORT_MM / LONG_MM
    val left = corners.minOf { it.x } * imageWidth
    val right = corners.maxOf { it.x } * imageWidth
    val top = corners.minOf { it.y } * imageHeight
    val bottom = corners.maxOf { it.y } * imageHeight
    val width = minOf(maxOf(right - left, (bottom - top) * a4), imageWidth.toFloat(), imageHeight * a4)
    val height = width / a4
    val x = ((left + right - width) / 2).coerceIn(0f, maxOf(0f, imageWidth - width)) / imageWidth
    val y = ((top + bottom - height) / 2).coerceIn(0f, maxOf(0f, imageHeight - height)) / imageHeight
    val x2 = (x + width / imageWidth).coerceAtMost(1f)
    val y2 = (y + height / imageHeight).coerceAtMost(1f)
    return Quad(Corner(x, y), Corner(x2, y), Corner(x2, y2), Corner(x, y2))
}
