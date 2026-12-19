package eu.clearscan.app.imaging

import org.opencv.android.OpenCVLoader
import org.opencv.core.Mat

/** Loads the native library once, on first use. */
internal object OpenCv {
    private val loaded by lazy { OpenCVLoader.initLocal() }
    fun ensureLoaded() = check(loaded) { "OpenCV could not be loaded" }
}

/** Collects native images and frees them together; the garbage collector would be far too late. */
internal class MatScope {
    private val mats = mutableListOf<Mat>()
    fun <T : Mat> T.owned(): T = also { mats += it }
    fun mat(): Mat = Mat().owned()
    fun release() = mats.forEach { it.release() }
}

internal inline fun <T> withMats(block: MatScope.() -> T): T {
    OpenCv.ensureLoaded()
    val scope = MatScope()
    try { return scope.block() } finally { scope.release() }
}
