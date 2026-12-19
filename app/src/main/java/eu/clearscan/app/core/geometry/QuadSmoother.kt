package eu.clearscan.app.core.geometry

import kotlin.math.abs

/** Calms the live frame: dampens jitter, follows real movement at once and bridges short gaps. */
class QuadSmoother(private val holdMillis: Long = 300) {
    private var shown: Quad? = null
    private var seenAt = 0L

    fun next(found: Quad?, nowMillis: Long): Quad? {
        val last = shown
        if (found == null) {
            if (nowMillis - seenAt > holdMillis) shown = null
            return shown
        }
        seenAt = nowMillis
        shown = if (last == null || distance(last, found) > JUMP) found else blend(last, found)
        return shown
    }

    private fun distance(a: Quad, b: Quad) =
        a.corners.zip(b.corners).maxOf { (p, q) -> maxOf(abs(p.x - q.x), abs(p.y - q.y)) }

    private fun blend(a: Quad, b: Quad): Quad {
        val c = a.corners.zip(b.corners).map { (p, q) -> Corner(p.x + (q.x - p.x) * WEIGHT, p.y + (q.y - p.y) * WEIGHT) }
        return Quad(c[0], c[1], c[2], c[3])
    }

    private companion object {
        const val JUMP = 0.05f
        const val WEIGHT = 0.5f
    }
}
