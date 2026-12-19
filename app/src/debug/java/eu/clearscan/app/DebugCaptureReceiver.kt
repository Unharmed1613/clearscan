package eu.clearscan.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * Adds files/debug.jpg to the draft as if the camera had taken it:
 * adb push letter.jpg /data/local/tmp/ ; adb shell run-as eu.clearscan.app.debug cp /data/local/tmp/letter.jpg files/debug.jpg
 * adb shell am broadcast -n eu.clearscan.app.debug/eu.clearscan.app.DebugCaptureReceiver
 */
class DebugCaptureReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val photo = context.graph.draft.newPhotoFile()
                File(context.filesDir, "debug.jpg").copyTo(photo)
                context.graph.intake(photo)
            } catch (e: Exception) {
                Log.e("clearscan-debug", "Test photo not added", e)
            } finally {
                pending.finish()
            }
        }
    }
}
