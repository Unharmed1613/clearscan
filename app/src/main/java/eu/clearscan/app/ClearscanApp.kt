package eu.clearscan.app

import android.app.Application
import android.content.Context
import android.os.Build
import eu.clearscan.app.share.removeOldShares
import eu.clearscan.app.viewer.sharedDir
import eu.clearscan.app.viewer.viewDir
import java.io.File
import kotlin.concurrent.thread

class ClearscanApp : Application() {
    /** For the main process only, see [eu.clearscan.app.viewer.ViewerActivity]. */
    val graph by lazy { Graph(this) }

    override fun onCreate() {
        super.onCreate()
        if (processName().endsWith(":viewer")) removeCopies()
    }

    /** Copies of PDFs from other apps that a killed viewer left behind. */
    private fun removeCopies() {
        // Listed before the first activity starts, so the file it is about to copy is not among them.
        val old = viewDir(this).listFiles().orEmpty()
        thread {
            old.forEach { it.delete() }
            removeOldShares(sharedDir(this), System.currentTimeMillis())
        }
    }

    private fun processName(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) getProcessName()
        else File("/proc/self/cmdline").readText().substringBefore('\u0000')
}

val Context.graph: Graph get() = (applicationContext as ClearscanApp).graph
