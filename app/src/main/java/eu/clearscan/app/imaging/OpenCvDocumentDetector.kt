package eu.clearscan.app.imaging

import eu.clearscan.app.core.geometry.Corner
import eu.clearscan.app.core.geometry.Quad
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfFloat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** Finds the sheet as the largest four-sided shape whose sides lie on real edges in the image. */
class OpenCvDocumentDetector : DocumentDetector {

    override fun detect(image: GrayImage): Quad? = withMats {
        val full = Mat(image.height, image.width, CvType.CV_8UC1).owned()
        if (image.rowStride == image.width) {
            full.put(0, 0, image.bytes, 0, image.width * image.height)
        } else {
            for (y in 0 until image.height) full.put(y, 0, image.bytes, y * image.rowStride, image.width)
        }
        val scale = minOf(1.0, LONG_SIDE / max(image.width, image.height))
        val small = mat()
        Imgproc.resize(full, small, Size((image.width * scale).roundToInt().toDouble(), (image.height * scale).roundToInt().toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        Imgproc.GaussianBlur(small, small, Size(5.0, 5.0), 0.0)

        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0)).owned()
        val median = median(small)
        // Thresholds from the median find the sheet in any light; the fixed low ones find faint edges on a light table.
        val edgeMaps = listOf(median * 0.66 to median * 1.33, 15.0 to 45.0).map { (low, high) ->
            val edges = mat()
            Imgproc.Canny(small, edges, low, high)
            Imgproc.dilate(edges, edges, kernel)
            edges
        }
        val bright = mat()
        Imgproc.threshold(small, bright, 0.0, 255.0, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU)

        // Contours of dilated edges run outside the real edge, those of the bright area on it.
        val candidates = edgeMaps.flatMap { quads(it, inset = 1.5) } + quads(bright, inset = 0.0)
        val support = ByteArray(small.cols() * small.rows()).also { edgeMaps[1].get(0, 0, it) }
        candidates
            .map { it to support(it, support, small.cols(), small.rows()) }
            .filter { it.second >= MIN_SUPPORT }
            .maxByOrNull { (quad, share) -> area(quad) * share }
            ?.let { (quad, _) ->
                Quad.ordered(quad.map { Corner((it.x / small.cols()).toFloat().coerceIn(0f, 1f), (it.y / small.rows()).toFloat().coerceIn(0f, 1f)) })
            }
            ?.takeIf { it.isValid() }
    }

    private fun MatScope.median(image: Mat): Double {
        val histogram = mat()
        Imgproc.calcHist(listOf(image), MatOfInt(0).owned(), mat(), histogram, MatOfInt(256).owned(), MatOfFloat(0f, 256f).owned())
        val counts = FloatArray(256).also { histogram.get(0, 0, it) }
        val half = image.total() / 2f
        var sum = 0f
        return counts.indexOfFirst { sum += it; sum >= half }.toDouble()
    }

    private fun MatScope.quads(binary: Mat, inset: Double): List<List<Point>> {
        val contours = mutableListOf<MatOfPoint>()
        Imgproc.findContours(binary, contours, mat(), Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_NONE)
        val imageArea = binary.cols().toDouble() * binary.rows()
        val result = mutableListOf<List<Point>>()
        for (contour in contours) {
            contour.owned()
            val box = Imgproc.boundingRect(contour)
            if (box.width.toDouble() * box.height < MIN_AREA * imageArea) continue
            val points = contour.toArray()
            val hull = MatOfInt().owned().also { Imgproc.convexHull(contour, it) }
            // The hull bridges a finger or a gap in the edge.
            for (outline in listOf(points, hull.toArray().map { points[it] }.toTypedArray())) {
                val curve = MatOfPoint2f(*outline).owned()
                val corners = MatOfPoint2f().owned()
                Imgproc.approxPolyDP(curve, corners, 0.02 * Imgproc.arcLength(curve, true), true)
                val quad = corners.toArray().toList()
                if (quad.size != 4 || !isSheetLike(quad, imageArea)) continue
                val fitted = fitSides(quad, points, inset)
                result += if (isSheetLike(fitted, imageArea)) fitted else quad
            }
        }
        return result
    }

    private fun MatScope.isSheetLike(quad: List<Point>, imageArea: Double): Boolean =
        area(quad) in MIN_AREA * imageArea..MAX_AREA * imageArea &&
            Imgproc.isContourConvex(MatOfPoint(*quad.toTypedArray()).owned()) &&
            quad.indices.all { angle(quad[(it + 3) % 4], quad[it], quad[(it + 1) % 4]) in 45.0..135.0 }

    /** Replaces the rough corners by the crossings of lines fitted through each side, moved [inset] pixels inwards. */
    private fun MatScope.fitSides(quad: List<Point>, contour: Array<Point>, inset: Double): List<Point> {
        val cx = quad.sumOf { it.x } / 4
        val cy = quad.sumOf { it.y } / 4
        val lines = quad.indices.map { i ->
            val a = quad[i]; val b = quad[(i + 1) % 4]
            val dx = b.x - a.x; val dy = b.y - a.y
            val length = hypot(dx, dy)
            val near = contour.filter { p ->
                val along = ((p.x - a.x) * dx + (p.y - a.y) * dy) / (length * length)
                along in 0.1..0.9 && abs((p.x - a.x) * dy - (p.y - a.y) * dx) / length <= 4.0
            }
            if (near.size < 20) return quad
            val line = mat()
            Imgproc.fitLine(MatOfPoint2f(*near.toTypedArray()).owned(), line, Imgproc.DIST_HUBER, 0.0, 0.01, 0.01)
            val v = FloatArray(4).also { line.get(0, 0, it) }
            var nx = -v[1].toDouble(); var ny = v[0].toDouble()
            if ((cx - v[2]) * nx + (cy - v[3]) * ny < 0) { nx = -nx; ny = -ny }
            // Normal form: nx * x + ny * y = d
            Triple(nx, ny, nx * v[2] + ny * v[3] + inset)
        }
        return quad.indices.map { i ->
            val (a1, b1, d1) = lines[(i + 3) % 4]
            val (a2, b2, d2) = lines[i]
            val det = a1 * b2 - a2 * b1
            if (abs(det) < 1e-6) return quad
            Point((d1 * b2 - d2 * b1) / det, (a1 * d2 - a2 * d1) / det)
        }
    }

    /** Share of the outline that lies on an edge. */
    private fun support(quad: List<Point>, edges: ByteArray, width: Int, height: Int): Double {
        var hits = 0
        var total = 0
        for (i in quad.indices) {
            val a = quad[i]; val b = quad[(i + 1) % 4]
            val steps = hypot(b.x - a.x, b.y - a.y).toInt().coerceAtLeast(1)
            for (s in 0 until steps) {
                val x = (a.x + (b.x - a.x) * s / steps).roundToInt()
                val y = (a.y + (b.y - a.y) * s / steps).roundToInt()
                total++
                if (x in 0 until width && y in 0 until height && edges[y * width + x].toInt() != 0) hits++
            }
        }
        return hits.toDouble() / total
    }

    private fun area(q: List<Point>) =
        abs(q.indices.sumOf { i -> val a = q[i]; val b = q[(i + 1) % q.size]; a.x * b.y - b.x * a.y }) / 2

    private fun angle(a: Point, corner: Point, b: Point): Double {
        val ux = a.x - corner.x; val uy = a.y - corner.y
        val vx = b.x - corner.x; val vy = b.y - corner.y
        val cos = (ux * vx + uy * vy) / (hypot(ux, uy) * hypot(vx, vy))
        return Math.toDegrees(acos(cos.coerceIn(-1.0, 1.0)))
    }

    private companion object {
        const val LONG_SIDE = 640.0
        const val MIN_AREA = 0.15

        /** A strongly textured table makes the image border itself look like an outline. */
        const val MAX_AREA = 0.97
        const val MIN_SUPPORT = 0.7
    }
}
