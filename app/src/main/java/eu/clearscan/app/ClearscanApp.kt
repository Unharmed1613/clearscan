package eu.clearscan.app

import android.app.Application
import android.content.Context

class ClearscanApp : Application() {
    val graph by lazy { Graph(this) }
}

val Context.graph: Graph get() = (applicationContext as ClearscanApp).graph
