package eu.clearscan.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** Takes pictures from the "Share" menu of other apps and hands them on. Starts in the task of the other app, where a second main activity would work on the same draft. */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val photos = sharedPhotos(intent, "$packageName.files")
        if (photos.isNotEmpty()) {
            val request = importIntent(this, photos)
            try {
                startActivity(request)
            } catch (_: SecurityException) {
                // One of them was sent without the right to read it. The import counts those that cannot be opened.
                startActivity(request.apply { flags = flags and Intent.FLAG_GRANT_READ_URI_PERMISSION.inv() })
            }
        }
        finish()
    }
}
