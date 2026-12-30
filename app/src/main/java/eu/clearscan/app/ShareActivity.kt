package eu.clearscan.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** Takes pictures from the "Share" menu of other apps and hands them on. Starts in the task of the other app, where a second main activity would work on the same draft. */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val photos = sharedPhotos(intent, "$packageName.files")
        photos.forEach {
            // The right is only lent to this activity. The main activity gives it back after the import.
            // Without one the photo cannot be opened later, which the import tells.
            runCatching { grantUriPermission(packageName, it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        if (photos.isNotEmpty()) startActivity(importIntent(this, photos))
        finish()
    }
}
