package eu.clearscan.app.core.geometry

import kotlin.math.abs

/**
 * Takes the photo once the sheet has been still for [stillMillis]. After a photo it waits until the sheet
 * was gone or clearly moved, so the same page is not taken twice.
 */
class AutoShutter(private val stillMillis: Long = 1000) {
    private var still: Quad? = null
    private var stillSince = 0L
    private var lastFrame = Long.MIN_VALUE / 2

    private var waiting = false
    private var taken: Quad? = null
    private var goneSince: Long? = null

    /** Progress 0..1 for the live frame [quad]. Returns 1 exactly once: take the photo now. */
    @Synchronized
    fun next(quad: Quad?, nowMillis: Long): Float {
        // The camera was closed in between. The phone is held differently now, so old positions mean nothing.
        if (nowMillis - lastFrame > PAUSE_MILLIS) {
            still = null
            taken = null
            goneSince = null
        }
        lastFrame = nowMillis
        if (waiting && !sheetChanged(quad, nowMillis)) return 0f
        waiting = false

        if (quad == null || quad.isCutOff()) {
            still = null
            return 0f
        }
        val start = still
        if (start == null || distance(start, quad) > STILL) {
            still = quad
            stillSince = nowMillis
            return 0f
        }
        val progress = (nowMillis - stillSince).toFloat() / stillMillis
        if (progress < 1f) return progress
        photoTaken()
        taken = quad
        return 1f
    }

    /** Also for photos taken by hand. */
    @Synchronized
    fun photoTaken() {
        waiting = true
        still = null
        taken = null
        goneSince = null
    }

    /** The photo was thrown away, so the same sheet may be taken again. */
    @Synchronized
    fun allowSameSheet() { waiting = false }

    private fun sheetChanged(quad: Quad?, nowMillis: Long): Boolean {
        if (quad == null) {
            val since = goneSince ?: nowMillis.also { goneSince = it }
            return nowMillis - since >= GONE_MILLIS
        }
        goneSince = null
        val old = taken ?: quad.also { taken = it }
        return distance(old, quad) > MOVED
    }

    /** Touches the edge of the picture: part of the sheet is probably outside. */
    private fun Quad.isCutOff() = corners.any { it.x !in EDGE..1 - EDGE || it.y !in EDGE..1 - EDGE }

    private fun distance(a: Quad, b: Quad) =
        a.corners.zip(b.corners).maxOf { (p, q) -> maxOf(abs(p.x - q.x), abs(p.y - q.y)) }

    private companion object {
        const val STILL = 0.025f
        const val MOVED = 0.15f
        const val EDGE = 0.005f
        const val GONE_MILLIS = 500L
        const val PAUSE_MILLIS = 700L
    }
}
