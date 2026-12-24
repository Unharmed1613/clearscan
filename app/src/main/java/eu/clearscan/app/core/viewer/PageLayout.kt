package eu.clearscan.app.core.viewer

/** Page size in points. */
data class PageSize(val width: Int, val height: Int)

/** [x] and [y] are the top left of the window in zoomed content pixels. At zoom 1 a page is as wide as the window. */
data class ViewerTransform(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f)

/** The centre of the window, independent of its size: [fraction] of the height of [page], [xFraction] of its width. */
data class ViewerAnchor(val page: Int, val fraction: Float, val xFraction: Float, val zoom: Float)

/** A page in window pixels. */
data class PageBounds(val left: Float, val top: Float, val width: Float, val height: Float)

/** Pages below each other, all as wide as the window, [gap] pixels apart. */
class PageLayout(sizes: List<PageSize>, private val windowWidth: Int, private val windowHeight: Int, gap: Int) {
    private val heights = DoubleArray(sizes.size) { i ->
        val size = sizes[i]
        windowWidth.toDouble() * size.height.coerceAtLeast(1) / size.width.coerceAtLeast(1)
    }
    private val tops = DoubleArray(sizes.size)
    private val contentHeight: Double

    init {
        require(sizes.isNotEmpty())
        var y = 0.0
        for (i in sizes.indices) {
            tops[i] = y
            y += heights[i] + gap
        }
        contentHeight = y - gap
    }

    fun clamp(t: ViewerTransform): ViewerTransform {
        val zoom = t.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val height = (contentHeight * zoom).toFloat()
        val y = if (height <= windowHeight) (height - windowHeight) / 2 else t.y.coerceIn(0f, height - windowHeight)
        return ViewerTransform(zoom, t.x.coerceIn(0f, windowWidth * zoom - windowWidth), y)
    }

    /** Keeps the point at [focusX], [focusY] in the window where it is. */
    fun zoomBy(t: ViewerTransform, factor: Float, focusX: Float, focusY: Float): ViewerTransform {
        val zoom = (t.zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val real = zoom / t.zoom
        return clamp(ViewerTransform(zoom, (t.x + focusX) * real - focusX, (t.y + focusY) * real - focusY))
    }

    /** The pages of which something is in the window. */
    fun visible(t: ViewerTransform): IntRange {
        val first = pageAt(t.y.toDouble() / t.zoom)
        val last = pageAt((t.y.toDouble() + windowHeight - 1) / t.zoom)
        // The window may start in the gap below a page.
        val start = if (first < last && tops[first] + heights[first] <= t.y / t.zoom) first + 1 else first
        return start..last
    }

    fun bounds(index: Int, t: ViewerTransform) = PageBounds(
        -t.x, (tops[index] * t.zoom - t.y).toFloat(), windowWidth * t.zoom, (heights[index] * t.zoom).toFloat(),
    )

    /** The page at the centre; at the ends of the document the first or last page. The first one if all of it fits. */
    fun currentPage(t: ViewerTransform): Int {
        val end = contentHeight * t.zoom - windowHeight
        return when {
            end <= 0 || t.y <= 0 -> 0
            t.y >= end - 1 -> tops.lastIndex
            else -> centrePage(t)
        }
    }

    /** [index] at the upper edge of the window, as far as the document allows. */
    fun toPage(index: Int, t: ViewerTransform): ViewerTransform = clamp(t.copy(y = (tops[index] * t.zoom).toFloat()))

    fun anchor(t: ViewerTransform): ViewerAnchor {
        val xFraction = (t.x + windowWidth / 2f) / (windowWidth * t.zoom)
        // The beginning stays the beginning, also in a window of another height.
        if (t.y <= 0) return ViewerAnchor(0, 0f, xFraction, t.zoom)
        val page = centrePage(t)
        val y = (t.y + windowHeight / 2.0) / t.zoom
        return ViewerAnchor(page, ((y - tops[page]) / heights[page]).toFloat(), xFraction, t.zoom)
    }

    fun restore(anchor: ViewerAnchor): ViewerTransform {
        val page = anchor.page.coerceIn(tops.indices)
        val zoom = anchor.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val x = anchor.xFraction * windowWidth * zoom - windowWidth / 2f
        val y = (tops[page] + anchor.fraction * heights[page]) * zoom - windowHeight / 2.0
        return clamp(ViewerTransform(zoom, x, y.toFloat()))
    }

    private fun centrePage(t: ViewerTransform) = pageAt((t.y + windowHeight / 2.0) / t.zoom)

    /** The last page that starts at or above [y], the first one if there is none. */
    private fun pageAt(y: Double): Int {
        val found = tops.binarySearch(y)
        return (if (found >= 0) found else -found - 2).coerceAtLeast(0)
    }

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 5f
    }
}
