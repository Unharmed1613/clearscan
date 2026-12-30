package eu.clearscan.app

import android.content.Context
import eu.clearscan.app.cloud.CloudConfig
import eu.clearscan.app.cloud.CloudUpload
import eu.clearscan.app.cloud.GoogleAccess
import eu.clearscan.app.cloud.HttpsTransport
import eu.clearscan.app.cloud.KeystoreSealer
import eu.clearscan.app.cloud.LinkStore
import eu.clearscan.app.cloud.OAuth
import eu.clearscan.app.cloud.PlayGoogleAccess
import eu.clearscan.app.cloud.UploadJob
import eu.clearscan.app.cloud.linkFile
import eu.clearscan.app.draft.DraftStore
import eu.clearscan.app.draft.PhotoImport
import eu.clearscan.app.draft.PhotoIntake
import eu.clearscan.app.imaging.OpenCvDocumentDetector
import eu.clearscan.app.imaging.PageRenderer
import eu.clearscan.app.save.SaveScan
import eu.clearscan.app.scans.ScanStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/** Also used by the viewer, which must not create a [Graph]. */
fun scansDir(context: Context) = File(context.filesDir, "scans")

/** The app's objects, wired by hand. For the main process only. */
class Graph(context: Context) {
    val settings = Settings(context)
    val detector = OpenCvDocumentDetector()
    val renderer = PageRenderer()
    val draft = DraftStore(File(context.filesDir, "draft"))
    val intake = PhotoIntake(draft, detector, renderer)
    val photoImport = PhotoImport(context.contentResolver, draft, intake)
    val scans = ScanStore(scansDir(context))
    val saveScan = SaveScan(draft, renderer, scans, File(context.noBackupFilesDir, "save"))

    /** For work that outlives the screen it was started on. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val google: GoogleAccess = PlayGoogleAccess(context)
    val cloud = CloudConfig.REGISTERED.let { config ->
        val oauth = OAuth(config, context.packageName, HttpsTransport, System::currentTimeMillis)
        CloudUpload(
            config, LinkStore(linkFile(context), KeystoreSealer), oauth, google, HttpsTransport, scans, System::currentTimeMillis,
            schedule = { UploadJob.schedule(context, it) }, cancelScheduled = { UploadJob.cancel(context) },
        )
    }

    init {
        scope.launch {
            saveScan.removeLeftovers()
            scans.removeLeftovers()
            cloud.resume()
        }
    }

    /** The app was closed with an unsaved scan. Asked about once, not again when the user comes back to the running app. */
    var draftFromLastRun = draft.pages.value.isNotEmpty()
}
