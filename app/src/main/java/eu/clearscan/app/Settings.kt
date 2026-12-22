package eu.clearscan.app

import android.content.Context

/** Choices that outlive the app. */
class Settings(context: Context, name: String = "settings") {
    private val store = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    var autoShutter: Boolean
        get() = store.getBoolean("auto_shutter", true)
        set(value) = store.edit().putBoolean("auto_shutter", value).apply()
}
