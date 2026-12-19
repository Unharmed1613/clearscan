package eu.clearscan.app.imaging

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.roundToInt

internal object Filters {
    private const val BACKGROUND_LONG_SIDE = 320.0

    /** Brightness that becomes pure white, and that becomes black, after the shadows are gone. */
    private const val WHITE = 240.0
    private const val BLACK = 25.0

    /**
     * Evens out shadows and makes the paper white by dividing every colour channel by the light on the paper.
     * Where the sheet is printed over a large area, that light is taken from the paper around it.
     */
    fun whiten(page: Mat): Mat {
        val result = Mat()
        withMats {
            val scale = minOf(1.0, BACKGROUND_LONG_SIDE / max(page.cols(), page.rows()))
            val small = mat()
            Imgproc.resize(page, small, Size((page.cols() * scale).roundToInt().coerceAtLeast(1).toDouble(), (page.rows() * scale).roundToInt().coerceAtLeast(1).toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
            // Closing removes writing and thin lines.
            Imgproc.morphologyEx(small, small, Imgproc.MORPH_CLOSE, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(15.0, 15.0)).owned())
            Imgproc.medianBlur(small, small, 21)

            // The brightest tone in a wide area is the paper there.
            val paper = mat()
            Imgproc.dilate(small, paper, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(121.0, 121.0)).owned())
            Imgproc.blur(paper, paper, Size(41.0, 41.0))
            val papers = split(paper)
            val tones = papers.map(::brightTone)
            // The second limit keeps a strongly coloured sheet coloured: only a mild tint is evened out.
            papers.forEachIndexed { i, channel -> Core.max(channel, Scalar(maxOf(tones[i] * 0.5, tones.max() * 0.4)), channel) }

            // A shadow darkens all channels alike and rarely by half. Anything else is print.
            val shares = split(small).mapIndexed { i, channel -> mat().also { Core.divide(channel, papers[i], it, 255.0) } }
            val low = mat()
            val high = mat()
            Core.min(shares[0], shares[1], low)
            Core.min(low, shares[2], low)
            Core.max(shares[0], shares[1], high)
            Core.max(high, shares[2], high)
            val dark = mat()
            Imgproc.threshold(low, dark, 255 * 0.5, 255.0, Imgproc.THRESH_BINARY_INV)
            val colourful = mat()
            Core.subtract(high, low, colourful)
            Imgproc.threshold(colourful, colourful, 255 * 0.15, 255.0, Imgproc.THRESH_BINARY)
            val print = mat()
            Core.max(dark, colourful, print)
            // Text inside a printed area looks like a patch of paper; the blurred edge of the area belongs to it as well.
            Imgproc.morphologyEx(print, print, Imgproc.MORPH_CLOSE, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(25.0, 25.0)).owned())
            Core.merge(papers, paper)
            paper.copyTo(small, print)
            Imgproc.blur(small, small, Size(5.0, 5.0))

            val background = mat()
            Imgproc.resize(small, background, page.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
            Core.divide(page, background, result, 255.0)
            result.convertTo(result, CvType.CV_8U, 255.0 / (WHITE - BLACK), -BLACK * 255.0 / (WHITE - BLACK))
        }
        return result
    }

    private fun MatScope.split(image: Mat): List<Mat> =
        mutableListOf<Mat>().also { Core.split(image, it) }.onEach { it.owned() }

    /** 0 and 255 only. */
    fun blackWhite(whitenedGray: Mat): Mat {
        val result = Mat()
        withMats {
            val block = (whitenedGray.cols() / 40).coerceAtLeast(5) or 1
            Imgproc.adaptiveThreshold(whitenedGray, result, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, block, 15.0)
            // The local threshold hollows out large dark areas; fill them.
            val notDark = mat()
            Imgproc.threshold(whitenedGray, notDark, 90.0, 255.0, Imgproc.THRESH_BINARY)
            Core.min(result, notDark, result)
        }
        return result
    }

    /** The tone 90 % of the pixels do not exceed: the paper, even with some noise. */
    private fun brightTone(channel: Mat): Double {
        val values = ByteArray(channel.total().toInt()).also { channel.get(0, 0, it) }
        val counts = IntArray(256)
        values.forEach { counts[it.toInt() and 0xFF]++ }
        var sum = 0
        return counts.indexOfFirst { sum += it; sum >= values.size * 0.9 }.toDouble()
    }
}
