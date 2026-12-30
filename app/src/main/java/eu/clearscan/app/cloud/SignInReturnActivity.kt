package eu.clearscan.app.cloud

import android.app.Activity
import android.os.Bundle
import eu.clearscan.app.cloudIntent
import eu.clearscan.app.graph
import kotlinx.coroutines.launch

/** Where the browser goes after the sign-in. Hands the answer over and leads back to the cloud page. */
class SignInReturnActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val answer = intent.data
        // Any app can start this with an address of any shape.
        if (answer != null && answer.isHierarchical) {
            val state = answer.getQueryParameter("state")
            val code = answer.getQueryParameter("code")
            val graph = graph
            graph.scope.launch { graph.cloud.finishSignIn(state, code) }
        }
        startActivity(cloudIntent(this))
        finish()
    }
}
