package eu.clearscan.app

import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

private const val ACTION_IMPORT = "eu.clearscan.app.IMPORT"
private const val ACTION_SCAN = "eu.clearscan.app.SCAN"
private const val ACTION_CLOUD = "eu.clearscan.app.CLOUD"

/** What the main activity is started for, if it is more than opening the app. */
sealed interface Request {
    data class Import(val photos: List<Uri>) : Request
    data object Scan : Request

    /** Back from signing in to a cloud service. */
    data object Cloud : Request
}

/** Null for an ordinary start. Other apps can send these intents too, so the addresses are checked here again. */
fun requestOf(intent: Intent, ownAuthority: String): Request? = when {
    // Android repeats the intent when the app is opened from the recent apps. It has been answered already.
    intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 -> null
    intent.action == ACTION_SCAN -> Request.Scan
    intent.action == ACTION_CLOUD -> Request.Cloud
    intent.action == ACTION_IMPORT -> intent.clipData.addresses().allowed(ownAuthority).takeIf { it.isNotEmpty() }?.let { Request.Import(it) }
    else -> null
}

/**
 * Without the right to read [photos]: Android repeats this intent when the closed app is opened from the recent apps, and
 * would refuse to, as the right is long gone by then. See [ShareActivity].
 */
fun importIntent(context: Context, photos: List<Uri>): Intent = mainIntent(context, ACTION_IMPORT).apply {
    clipData = photos.firstOrNull()?.let { first -> ClipData.newRawUri(null, first).also { clip -> photos.drop(1).forEach { clip.addItem(ClipData.Item(it)) } } }
}

fun scanIntent(context: Context): Intent = mainIntent(context, ACTION_SCAN)

fun cloudIntent(context: Context): Intent = mainIntent(context, ACTION_CLOUD)

/** There is one main activity for the one draft: whatever lies on top of it is closed, it stays as it is. */
private fun mainIntent(context: Context, action: String) = Intent(action).setClass(context, MainActivity::class.java)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** The pictures another app shares, in its order. */
fun sharedPhotos(intent: Intent, ownAuthority: String): List<Uri> {
    val extras = try {
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
    } catch (_: RuntimeException) {
        // The other app decides what is in there.
        emptyList()
    }
    // Before Android 13 the list may hold anything.
    return (extras as List<*>).filterIsInstance<Uri>().ifEmpty { intent.clipData.addresses() }.allowed(ownAuthority)
}

private fun ClipData?.addresses(): List<Uri> = if (this == null) emptyList() else (0 until itemCount).mapNotNull { getItemAt(it).uri }

/** Never files or our own provider: the app may read those, whoever sends the address may not. */
private fun List<Uri>.allowed(ownAuthority: String) = distinct().filter {
    it.scheme == ContentResolver.SCHEME_CONTENT && it.authority?.substringAfterLast('@') != ownAuthority
}
