package eu.clearscan.app.draft

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import eu.clearscan.app.appContext
import eu.clearscan.app.descriptor
import eu.clearscan.app.freshDir
import eu.clearscan.app.imaging.OpenCvDocumentDetector
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.save.SaveResult
import eu.clearscan.app.save.SaveScan
import eu.clearscan.app.scans.ScanStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Thirty camera-sized photos in one go must neither run out of memory nor change places. */
class ManyPhotosTest {
    private val root = freshDir("many-photos")
    private val draft = DraftStore(File(root, "draft"))
    private val scans = ScanStore(File(root, "scans"))
    private val heights = List(30) { 3000 + 30 * it }

    @After fun clean() { root.deleteRecursively() }

    @Test fun thirtyPhotosBecomeOnePdfInOrder() = runBlocking {
        val photos = heights.map { height ->
            val file = File(root, "$height.jpg")
            val image = Bitmap.createBitmap(3000, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 200, 200)) }
            file.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            image.recycle()
            Uri.fromFile(file)
        }
        val import = PhotoImport(appContext.contentResolver, draft, PhotoIntake(draft, OpenCvDocumentDetector(), PageRenderer()))
        val result = import(photos) { _, _ -> }
        assertEquals(30, result.ids.size); assertEquals(heights, draft.pages.value.map { it.height })

        val scan = (SaveScan(draft, PageRenderer(), scans, File(root, "work"))("Viele") { _, _ -> } as SaveResult.Done).scan
        PdfRenderer(scans.pdf(scan.id).descriptor()).use { pdf ->
            val shapes = List(pdf.pageCount) { i -> pdf.openPage(i).use { it.height.toFloat() / it.width } }
            assertEquals(30, shapes.size)
            shapes.zip(heights).forEach { (shape, height) -> assertEquals(height / 3000f, shape, 0.005f) }
        }
    }
}
