package eu.clearscan.app

import android.content.Context

/** Choices that outlive the app. */
class Settings(context: Context, name: String = "settings") {
    private val store = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    var autoShutter: Boolean
        get() = store.getBoolean("auto_shutter", true)
        set(value) = store.edit().putBoolean("auto_shutter", value).apply()

    /** The user knows that scans are only on this phone. */
    var localHintSeen: Boolean
        get() = store.getBoolean("local_hint_seen", false)
        set(value) = store.edit().putBoolean("local_hint_seen", value).apply()
}
