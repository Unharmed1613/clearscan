package eu.clearscan.app.viewer

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.ui.unit.IntRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Page size in points. */
data class PageSize(val width: Int, val height: Int)

sealed class PdfProblem : Exception() {
    /** [supported] is false where Android cannot open protected files. */
    class Password(val supported: Boolean) : PdfProblem()
    class Damaged : PdfProblem()
}

/** An open PDF. Android's renderer handles one call at a time, so every access waits for the one before. */
class PdfPages private constructor(private val renderer: PdfRenderer) : Closeable {
    private val lock = Mutex()
    private var closed = false
    val count: Int = renderer.pageCount

    suspend fun size(index: Int): PageSize = page(index) { PageSize(it.width, it.height) }

    /**
     * The page [widthPx] wide, or only [region] of it. White background.
     * A whole page that would take too much memory comes smaller, with the same proportions.
     */
    suspend fun render(index: Int, widthPx: Int, region: IntRect? = null): Bitmap = page(index) { page ->
        val wantedHeight = widthPx.toDouble() * page.height / page.width
        val shrink = if (region == null) minOf(1.0, sqrt(MAX_PIXELS / (widthPx * wantedHeight))) else 1.0
        val width = (widthPx * shrink).toInt().coerceAtLeast(1)
        val height = (wantedHeight * shrink).let { if (shrink < 1) it.toInt() else it.roundToInt() }.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(region?.width ?: width, region?.height ?: height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        val place = Matrix().apply {
            setScale(width.toFloat() / page.width, height.toFloat() / page.height)
            if (region != null) postTranslate(-region.left.toFloat(), -region.top.toFloat())
        }
        page.render(bitmap, null, place, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }

    private suspend fun <T> page(index: Int, use: (PdfRenderer.Page) -> T): T = withContext(Dispatchers.IO) {
        lock.withLock {
            check(!closed) { "PDF is closed" }
            renderer.openPage(index).use(use)
        }
    }

    /** Waits for a page that is just being rendered, so do not call it on the main thread. */
    override fun close() = runBlocking {
        lock.withLock {
            if (!closed) {
                closed = true
                renderer.close()
            }
        }
    }

    companion object {
        private const val MAX_PIXELS = 16_000_000.0

        /** Takes over [file]. Throws [PdfProblem]; [file] is closed in that case. */
        suspend fun open(file: ParcelFileDescriptor, password: String? = null): PdfPages = withContext(Dispatchers.IO) {
            val withPassword = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
            var renderer: PdfRenderer? = null
            try {
                renderer = if (withPassword && password != null) {
                    PdfRenderer(file, LoadParams.Builder().setPassword(password).build())
                } else {
                    PdfRenderer(file)
                }
                if (renderer.pageCount == 0) throw IOException("No pages")
                PdfPages(renderer)
            } catch (e: Exception) {
                // The renderer closes the file itself, also when it fails to open; closing twice does no harm.
                runCatching { renderer?.close() }
                runCatching { file.close() }
                throw when (e) {
                    is SecurityException -> PdfProblem.Password(withPassword)
                    is IOException, is IllegalStateException, is IllegalArgumentException -> PdfProblem.Damaged()
                    else -> e
                }
            }
        }
    }
}
