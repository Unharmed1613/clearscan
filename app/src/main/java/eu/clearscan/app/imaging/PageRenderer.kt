package eu.clearscan.app.imaging

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import eu.clearscan.app.core.geometry.PagePlan
import eu.clearscan.app.core.geometry.paperRatio
import eu.clearscan.app.core.geometry.planPage
import eu.clearscan.app.core.pdf.PageImage
import eu.clearscan.app.draft.DraftPage
import eu.clearscan.app.draft.PageFilter
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.IOException
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

class RenderedPage(val plan: PagePlan, val image: PageImage)

/** Turns a photo and its corners into a flat, clean page. */
class PageRenderer {

    /** Width and height after the EXIF rotation. */
    fun uprightSize(photo: File): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photo.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Photo cannot be read")
        val sideways = ExifInterface(photo).rotationDegrees % 180 != 0
        return if (sideways) bounds.outHeight to bounds.outWidth else bounds.outWidth to bounds.outHeight
    }

    /** Upright brightness image for [DocumentDetector]. */
    fun luma(photo: File, longSide: Int = 1280): GrayImage = withMats {
        val gray = read(photo, longSide, color = false).owned()
        shrink(gray, longSide)
        GrayImage(ByteArray(gray.total().toInt()).also { gray.get(0, 0, it) }, gray.cols(), gray.rows(), gray.cols())
    }

    /** The upright photo as it was taken. */
    fun photo(photo: File, longSide: Int): Bitmap = withMats {
        val image = read(photo, longSide, color = true).owned()
        shrink(image, longSide)
        toBitmap(image)
    }

    /** The page for the PDF. */
    fun render(photo: File, page: DraftPage): RenderedPage = withMats {
        val plan = plan(page)
        val flat = flatten(photo, page, plan.image.width * DPI / MM_PER_INCH, plan.image.height * DPI / MM_PER_INCH).owned()
        val image = if (page.filter == PageFilter.BLACK_WHITE) pack(flat) else encode(flat)
        RenderedPage(plan, image)
    }

    /** The page for the screen, white margins included. */
    fun preview(photo: File, page: DraftPage, longSide: Int): Bitmap = withMats {
        val plan = plan(page)
        val scale = longSide / max(plan.widthMm, plan.heightMm)
        val sheet = Mat((plan.heightMm * scale).roundToInt(), (plan.widthMm * scale).roundToInt(), CvType.CV_8UC3, Scalar(255.0, 255.0, 255.0)).owned()
        val flat = flatten(photo, page, plan.image.width * scale, plan.image.height * scale).owned()
        if (flat.channels() == 1) Imgproc.cvtColor(flat, flat, Imgproc.COLOR_GRAY2BGR)
        val x = (plan.image.left * scale).roundToInt()
        val y = (plan.image.top * scale).roundToInt()
        val box = Rect(x, y, minOf((plan.image.width * scale).roundToInt(), sheet.cols() - x), minOf((plan.image.height * scale).roundToInt(), sheet.rows() - y))
        Imgproc.resize(flat, sheet.submat(box).owned(), box.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
        toBitmap(sheet)
    }

    /** The turned page decides between portrait and landscape. */
    private fun plan(page: DraftPage): PagePlan {
        val ratio = paperRatio(page.quad, page.width, page.height)
        return planPage(page.format, if (page.rotation % 180 == 0) ratio else 1 / ratio)
    }

    /** Cuts out the sheet, cleans and turns it. At most [width] x [height] pixels, fewer if the photo has fewer. */
    private fun flatten(photo: File, page: DraftPage, width: Float, height: Float): Mat {
        val turned = page.rotation % 180 != 0
        val wantedWidth = (if (turned) height else width).toDouble()
        val wantedHeight = (if (turned) width else height).toDouble()
        val corners = page.quad.corners.map { Point(it.x.toDouble() * page.width, it.y.toDouble() * page.height) }
        fun side(a: Int, b: Int) = hypot(corners[a].x - corners[b].x, corners[a].y - corners[b].y)
        val paperWidth = max(side(0, 1), side(3, 2))
        val paperHeight = max(side(0, 3), side(1, 2))
        val scale = minOf(1.0, paperWidth / wantedWidth, paperHeight / wantedHeight)
        val w = (wantedWidth * scale).roundToInt().coerceAtLeast(1).toDouble()
        val h = (wantedHeight * scale).roundToInt().coerceAtLeast(1).toDouble()
        return withMats {
            val needed = max(page.width, page.height) * max(w / paperWidth, h / paperHeight)
            val source = read(photo, needed.roundToInt(), color = true).owned()
            val from = MatOfPoint2f(*page.quad.corners.map { Point(it.x.toDouble() * source.cols(), it.y.toDouble() * source.rows()) }.toTypedArray()).owned()
            // The outermost strip falls off the page, so a corner that is slightly off does not leave a line of table.
            val dx = w * TRIM
            val dy = h * TRIM
            val to = MatOfPoint2f(Point(-dx, -dy), Point(w + dx, -dy), Point(w + dx, h + dy), Point(-dx, h + dy)).owned()
            val flat = mat()
            Imgproc.warpPerspective(source, flat, Imgproc.getPerspectiveTransform(from, to).owned(), Size(w, h), Imgproc.INTER_LINEAR, Core.BORDER_REPLICATE)
            source.release()
            val clean = if (page.filter == PageFilter.NONE) flat else Filters.whiten(flat).owned()
            if (page.filter == PageFilter.GRAY || page.filter == PageFilter.BLACK_WHITE) Imgproc.cvtColor(clean, clean, Imgproc.COLOR_BGR2GRAY)
            val toned = if (page.filter == PageFilter.BLACK_WHITE) Filters.blackWhite(clean).owned() else clean
            val result = Mat()
            when (page.rotation) {
                90 -> Core.rotate(toned, result, Core.ROTATE_90_CLOCKWISE)
                180 -> Core.rotate(toned, result, Core.ROTATE_180)
                270 -> Core.rotate(toned, result, Core.ROTATE_90_COUNTERCLOCKWISE)
                else -> toned.copyTo(result)
            }
            result
        }
    }

    /** Decodes the photo upright, at a reduced size if that still has [longSide] pixels. */
    private fun read(photo: File, longSide: Int, color: Boolean): Mat {
        val (width, height) = uprightSize(photo)
        val factor = listOf(8, 4, 2).firstOrNull { max(width, height) / it >= longSide } ?: 1
        val mode = when (factor) {
            8 -> if (color) Imgcodecs.IMREAD_REDUCED_COLOR_8 else Imgcodecs.IMREAD_REDUCED_GRAYSCALE_8
            4 -> if (color) Imgcodecs.IMREAD_REDUCED_COLOR_4 else Imgcodecs.IMREAD_REDUCED_GRAYSCALE_4
            2 -> if (color) Imgcodecs.IMREAD_REDUCED_COLOR_2 else Imgcodecs.IMREAD_REDUCED_GRAYSCALE_2
            else -> if (color) Imgcodecs.IMREAD_COLOR else Imgcodecs.IMREAD_GRAYSCALE
        }
        val image = Imgcodecs.imread(photo.path, mode)
        if (image.empty()) throw IOException("Photo cannot be read")
        return image
    }

    private fun shrink(image: Mat, longSide: Int) {
        val scale = longSide.toDouble() / max(image.cols(), image.rows())
        if (scale < 1) Imgproc.resize(image, image, Size((image.cols() * scale).roundToInt().toDouble(), (image.rows() * scale).roundToInt().toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
    }

    private fun encode(image: Mat): PageImage.Jpeg = withMats {
        var bytes = ByteArray(0)
        for (quality in QUALITIES) {
            val buffer = MatOfByte().owned()
            if (!Imgcodecs.imencode(".jpg", image, buffer, MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, quality).owned())) throw IOException("JPEG encoding failed")
            bytes = buffer.toArray()
            if (bytes.size <= MAX_BYTES) break
        }
        PageImage.Jpeg(bytes, image.cols(), image.rows(), gray = image.channels() == 1)
    }

    private fun pack(image: Mat): PageImage.Bilevel {
        val width = image.cols()
        val stride = (width + 7) / 8
        val packed = ByteArray(stride * image.rows())
        val row = ByteArray(width)
        for (y in 0 until image.rows()) {
            image.get(y, 0, row)
            for (x in 0 until width) {
                if (row[x].toInt() != 0) packed[y * stride + x / 8] = (packed[y * stride + x / 8].toInt() or (0x80 shr (x % 8))).toByte()
            }
        }
        return PageImage.Bilevel(packed, width, image.rows())
    }

    private fun MatScope.toBitmap(bgr: Mat): Bitmap {
        val rgba = mat()
        Imgproc.cvtColor(bgr, rgba, Imgproc.COLOR_BGR2RGBA)
        return Bitmap.createBitmap(rgba.cols(), rgba.rows(), Bitmap.Config.ARGB_8888).also { Utils.matToBitmap(rgba, it) }
    }

    private companion object {
        const val DPI = 200f
        const val MM_PER_INCH = 25.4f

        /** Share of the width and height cut off on each side, about half a millimetre on A4. */
        const val TRIM = 0.0025
        const val MAX_BYTES = 1_000_000
        val QUALITIES = listOf(85, 75, 65, 50, 35)
    }
}
