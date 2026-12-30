package eu.clearscan.app.ui.cloud

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.clearscan.app.cloud.CloudLink
import eu.clearscan.app.cloud.CloudMessage
import eu.clearscan.app.cloud.CloudService
import eu.clearscan.app.cloud.CloudUpload
import eu.clearscan.app.cloud.GoogleAccess
import eu.clearscan.app.cloud.GoogleGrant
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.IOException

/** Where the person has to go to sign in. */
sealed interface SignInStep {
    data class Page(val url: String) : SignInStep
    class Window(val window: PendingIntent) : SignInStep
}

class CloudViewModel(private val cloud: CloudUpload, private val google: GoogleAccess) : ViewModel() {
    /** Google lets nobody in without its Play services. */
    val services: List<CloudService> = cloud.config.services.filter { it != CloudService.GOOGLE_DRIVE || google.available() }
    val link: StateFlow<CloudLink?> = cloud.link

    /** Something is under way that a second tap must not start again. */
    var busy by mutableStateOf(false)
        private set
    var step by mutableStateOf<SignInStep?>(null)
        private set

    fun connect(service: CloudService) = work {
        if (service == CloudService.GOOGLE_DRIVE) take(google.authorize()) else step = SignInStep.Page(cloud.signInPage(service))
    }

    fun googleAnswered(answer: Intent?) = work { take(google.grantFrom(answer)) }

    private suspend fun take(grant: GoogleGrant?) {
        when (grant) {
            is GoogleGrant.Granted -> cloud.finishGoogle(grant.token)
            is GoogleGrant.Ask -> step = SignInStep.Window(grant.window)
            null -> cloud.tell(CloudMessage.NOT_CONNECTED)
        }
    }

    /** The page or window is open, or could not be opened. */
    fun stepTaken(opened: Boolean) {
        step = null
        if (!opened) cloud.tell(CloudMessage.NOT_CONNECTED)
    }

    fun disconnect() = work { cloud.disconnect() }

    fun setOnlyWifi(on: Boolean) = work { cloud.setOnlyWifi(on) }

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { block() } catch (_: IOException) { cloud.tell(CloudMessage.NOT_CONNECTED) } finally { busy = false }
        }
    }
}
