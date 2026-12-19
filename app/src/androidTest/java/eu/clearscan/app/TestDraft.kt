package eu.clearscan.app

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

val appContext: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

fun freshDir(name: String) = File(appContext.cacheDir, name).apply { deleteRecursively(); mkdirs() }
