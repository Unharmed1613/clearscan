package eu.clearscan.app.draft

import eu.clearscan.app.core.geometry.Quad
import eu.clearscan.app.imaging.DocumentDetector
import eu.clearscan.app.imaging.PageRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Takes a new photo into the draft. The corners are found again here, on far more pixels than the live frame has. */
class PhotoIntake(private val draft: DraftStore, private val detector: DocumentDetector, private val renderer: PageRenderer) {

    /** Returns the id of the new page, which takes the place of [replaceId] if there is one. A photo that cannot be read is deleted and the exception passed on. */
    suspend operator fun invoke(photo: File, replaceId: String? = null): String {
        val page = try {
            withContext(Dispatchers.Default) {
                val (width, height) = renderer.uprightSize(photo)
                val quad = detector.detect(renderer.luma(photo)) ?: Quad.FULL
                DraftPage(UUID.randomUUID().toString(), photo.name, width, height, quad)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            photo.delete()
            throw e
        }
        if (replaceId == null) draft.add(page) else draft.replace(replaceId, page)
        return page.id
    }
}
