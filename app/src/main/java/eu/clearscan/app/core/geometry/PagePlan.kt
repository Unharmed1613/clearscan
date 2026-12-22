package eu.clearscan.app.core.geometry

import kotlin.math.abs

/** [ORIGINAL] is the page cut freely: as large as the cut-out, without margins. */
enum class PageFormat { A4, ORIGINAL }

data class MmRect(val left: Float, val top: Float, val width: Float, val height: Float)

/** Page size and where the paper sits on it, in millimetres from the top left. */
data class PagePlan(val widthMm: Float, val heightMm: Float, val image: MmRect, val suggestOriginal: Boolean)

internal const val SHORT_MM = 210f
internal const val LONG_MM = 297f

/** Paper this close to A4 is A4; the rest is measuring error. */
private const val A4_TOLERANCE = 0.06f

/** [ratio] is width / height, portrait or landscape. */
internal fun isA4(ratio: Float): Boolean {
    val upright = if (ratio > 1f) 1f / ratio else ratio
    return abs(upright / (SHORT_MM / LONG_MM) - 1f) <= A4_TOLERANCE
}

/** [ratio] is width / height of the paper. */
fun planPage(format: PageFormat, ratio: Float): PagePlan {
    val landscape = ratio > 1f
    val pageWidth = if (landscape) LONG_MM else SHORT_MM
    val pageHeight = if (landscape) SHORT_MM else LONG_MM
    if (isA4(ratio)) {
        return PagePlan(pageWidth, pageHeight, MmRect(0f, 0f, pageWidth, pageHeight), suggestOriginal = false)
    }
    if (format == PageFormat.ORIGINAL) {
        val width = if (landscape) LONG_MM else LONG_MM * ratio
        val height = if (landscape) LONG_MM / ratio else LONG_MM
        return PagePlan(width, height, MmRect(0f, 0f, width, height), suggestOriginal = false)
    }
    val width = minOf(pageWidth, pageHeight * ratio)
    val height = minOf(pageHeight, pageWidth / ratio)
    val image = MmRect((pageWidth - width) / 2, (pageHeight - height) / 2, width, height)
    return PagePlan(pageWidth, pageHeight, image, suggestOriginal = true)
}
