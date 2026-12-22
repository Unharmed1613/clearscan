package eu.clearscan.app

import android.content.Context
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.draft.PhotoIntake
import eu.clearscan.app.imaging.OpenCvDocumentDetector
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.save.SavePdf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/** The app's objects, wired by hand. */
class Graph(context: Context) {
    val settings = Settings(context)
    val detector = OpenCvDocumentDetector()
    val renderer = PageRenderer()
    val draft = DraftStore(File(context.filesDir, "draft"))
    val intake = PhotoIntake(draft, detector, renderer)
    val savePdf = SavePdf(context, draft, renderer, File(context.noBackupFilesDir, "save"))

    init {
        CoroutineScope(Dispatchers.IO).launch { savePdf.removeLeftovers() }
    }

    /** The app was closed with an unsaved scan. Asked about once, not again when the user comes back to the running app. */
    var draftFromLastRun = draft.pages.value.isNotEmpty()
}
