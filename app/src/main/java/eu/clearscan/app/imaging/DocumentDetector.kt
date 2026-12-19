package eu.clearscan.app.imaging

import eu.clearscan.app.core.geometry.Quad

/** Brightness values of an upright image, one byte per pixel. */
class GrayImage(val bytes: ByteArray, val width: Int, val height: Int, val rowStride: Int)

interface DocumentDetector {
    /** The corners of the sheet in 0..1 of the image, or null if there is none. */
    fun detect(image: GrayImage): Quad?
}
