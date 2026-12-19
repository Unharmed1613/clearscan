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
     * Evens out shadows and makes the paper white by dividing every colour channel by the paper behind the ink.
     * Areas darker than half the paper count as print, not as shadow, so a dark letterhead stays dark.
     */
    fun whiten(page: Mat): Mat {
        val result = Mat()
        withMats {
            val scale = minOf(1.0, BACKGROUND_LONG_SIDE / max(page.cols(), page.rows()))
            val small = mat()
            Imgproc.resize(page, small, Size((page.cols() * scale).roundToInt().coerceAtLeast(1).toDouble(), (page.rows() * scale).roundToInt().coerceAtLeast(1).toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(15.0, 15.0)).owned()
            Imgproc.morphologyEx(small, small, Imgproc.MORPH_CLOSE, kernel)
            Imgproc.medianBlur(small, small, 21)
            val channels = mutableListOf<Mat>()
            Core.split(small, channels)
            channels.forEach { it.owned() }
            val tones = channels.map(::brightTone)
            // The second limit keeps a strongly coloured sheet coloured: only a mild tint is evened out.
            channels.forEachIndexed { i, channel -> Core.max(channel, Scalar(maxOf(tones[i] * 0.5, tones.max() * 0.4)), channel) }
            Core.merge(channels, small)
            val background = mat()
            Imgproc.resize(small, background, page.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
            Core.divide(page, background, result, 255.0)
            result.convertTo(result, CvType.CV_8U, 255.0 / (WHITE - BLACK), -BLACK * 255.0 / (WHITE - BLACK))
        }
        return result
    }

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
