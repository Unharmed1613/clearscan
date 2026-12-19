package eu.clearscan.app.core.geometry

import kotlinx.serialization.Serializable
import kotlin.math.atan2

/** A point in an upright image, 0..1 in both directions. */
@Serializable
data class Corner(val x: Float, val y: Float)

/** The four corners of a sheet, clockwise from the top left. */
@Serializable
data class Quad(val topLeft: Corner, val topRight: Corner, val bottomRight: Corner, val bottomLeft: Corner) {
    val corners: List<Corner> get() = listOf(topLeft, topRight, bottomRight, bottomLeft)

    /** Convex, clockwise, inside the image and not tiny. */
    fun isValid(): Boolean {
        val c = corners
        if (c.any { it.x !in 0f..1f || it.y !in 0f..1f }) return false
        val turnsClockwise = c.indices.all { i ->
            val a = c[i]; val b = c[(i + 1) % 4]; val d = c[(i + 2) % 4]
            (b.x - a.x) * (d.y - b.y) - (b.y - a.y) * (d.x - b.x) > 0f
        }
        return turnsClockwise && area() >= MIN_AREA
    }

    /** Moves one corner. A position that would make the shape invalid is ignored. */
    fun moved(index: Int, to: Corner): Quad {
        val c = corners.toMutableList()
        c[index] = Corner(to.x.coerceIn(0f, 1f), to.y.coerceIn(0f, 1f))
        return of(c).takeIf { it.isValid() } ?: this
    }

    /** The same sheet after the image has been turned clockwise by [degrees] (0, 90, 180 or 270). */
    fun rotated(degrees: Int): Quad = when (degrees) {
        90 -> of(listOf(bottomLeft, topLeft, topRight, bottomRight).map { Corner(1 - it.y, it.x) })
        180 -> of(listOf(bottomRight, bottomLeft, topLeft, topRight).map { Corner(1 - it.x, 1 - it.y) })
        270 -> of(listOf(topRight, bottomRight, bottomLeft, topLeft).map { Corner(it.y, 1 - it.x) })
        else -> this
    }

    private fun area(): Float {
        val c = corners
        return c.indices.sumOf { i -> val a = c[i]; val b = c[(i + 1) % 4]; (a.x * b.y - b.x * a.y).toDouble() }.toFloat() / 2
    }

    companion object {
        private const val MIN_AREA = 0.01f
        val FULL = Quad(Corner(0f, 0f), Corner(1f, 0f), Corner(1f, 1f), Corner(0f, 1f))

        private fun of(c: List<Corner>) = Quad(c[0], c[1], c[2], c[3])

        fun ordered(points: List<Corner>): Quad {
            require(points.size == 4)
            val cx = points.map { it.x }.average()
            val cy = points.map { it.y }.average()
            val clockwise = points.sortedBy { atan2(it.y - cy, it.x - cx) }
            val first = clockwise.indices.minBy { clockwise[it].x + clockwise[it].y }
            return of(List(4) { clockwise[(first + it) % 4] })
        }
    }
}
