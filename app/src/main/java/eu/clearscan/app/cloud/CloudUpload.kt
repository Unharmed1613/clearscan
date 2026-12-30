package eu.clearscan.app.cloud

import eu.clearscan.app.scans.Scan
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.scans.Upload
import eu.clearscan.app.scans.UploadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/** What the person has to be told. */
enum class CloudMessage { CONNECTED, NOT_CONNECTED }

/** LATER: something is left that is worth another try. */
enum class RunResult { DONE, LATER }

/** The connection to the one service the person has chosen, and the scans that wait for it. */
class CloudUpload(
    val config: CloudConfig,
    private val store: LinkStore,
    private val oauth: OAuth,
    private val google: GoogleAccess,
    private val transport: Transport,
    private val scans: ScanStore,
    private val now: () -> Long,
    /** Has [run] called soon, once there is a network. */
    private val schedule: (onlyWifi: Boolean) -> Unit,
    private val cancelScheduled: () -> Unit,
) {
    private val running = Mutex()

    /** The scan whose upload was stopped, perhaps because it takes longer than Android allows. The others go first. */
    private var stopped: String? = null
    private val messages = MutableStateFlow<CloudMessage?>(null)

    val link: StateFlow<CloudLink?> = store.link
    val message: StateFlow<CloudMessage?> = messages.asStateFlow()

    fun tell(message: CloudMessage) { messages.value = message }

    fun messageShown() { messages.value = null }

    /** The page to sign in on. The answer comes to [finishSignIn]. */
    suspend fun signInPage(service: CloudService): String = withContext(Dispatchers.IO) { oauth.begin(service).also(store::begin).let(oauth::pageFor) }

    /** Takes what the browser came back with. */
    suspend fun finishSignIn(state: String?, code: String?) = withContext(Dispatchers.IO) {
        // Any app can send an answer, so one that nobody waits for is not worth a word.
        val signIn = try {
            state?.let(store::takeSignIn)
        } catch (_: IOException) {
            return@withContext tell(CloudMessage.NOT_CONNECTED)
        } ?: return@withContext
        if (code.isNullOrBlank() || !oauth.isFresh(signIn)) return@withContext tell(CloudMessage.NOT_CONNECTED)
        connect {
            val tokens = oauth.exchange(signIn, code)
            CloudLink(signIn.service, accessToken = tokens.access, refreshToken = tokens.refresh.orEmpty(), expiresAt = tokens.expiresAt)
        }
    }

    /** [token] is what Play services gave after the person agreed. */
    suspend fun finishGoogle(token: String) = withContext(Dispatchers.IO) {
        connect {
            val account = google.accountOf(token, transport)
            // Several accounts may be on the phone, so it has to work for this one without a question.
            google.forAccount(account).token(null)
            CloudLink(CloudService.GOOGLE_DRIVE, account = account)
        }
    }

    private suspend fun connect(newLink: suspend () -> CloudLink) {
        try {
            val new = newLink()
            val old = link.value
            // Signing in again goes on with the same connection, and with the scans that wait for it.
            val again = old != null && old.signInAgain && old.service == new.service && old.account == new.account
            store.connect(if (again) new.copy(id = old.id, onlyWifi = old.onlyWifi) else new)
        } catch (_: IOException) {
            return tell(CloudMessage.NOT_CONNECTED)
        }
        tell(CloudMessage.CONNECTED)
        resume()
    }

    /** Forgets the service. The PDFs stay there and on the phone. */
    suspend fun disconnect() = withContext(Dispatchers.IO) {
        cancelScheduled()
        store.disconnect()
    }

    suspend fun setOnlyWifi(on: Boolean) = withContext(Dispatchers.IO) {
        val link = link.value ?: return@withContext
        store.update(link.id) { it.copy(onlyWifi = on) }
        // An upload that is under way goes by the old choice, so it starts over.
        cancelScheduled()
        resume()
    }

    /** Has the scan uploaded to the connected service, now or as soon as it is possible. */
    suspend fun queue(scanId: String) {
        val link = link.value ?: return
        scans.setUpload(scanId, Upload(UploadState.WAITING, link.id, link.service))
        if (!link.signInAgain) schedule(link.onlyWifi)
    }

    /** Android forgets what is scheduled when the app is stopped by force. */
    suspend fun resume() {
        val link = link.value ?: return
        scans.refresh()
        if (!link.signInAgain && scans.scans.value.any { it.waitsFor(link) }) schedule(link.onlyWifi)
    }

    /** Uploads one scan after the other, the oldest first, also those that come in meanwhile. */
    suspend fun run(): RunResult = running.withLock {
        val tried = mutableSetOf<String>()
        var broken = false
        while (true) {
            val link = link.value
            if (link == null || link.signInAgain) return RunResult.DONE
            scans.refresh()
            val scan = scans.scans.value.filter { it.waitsFor(link) && it.id !in tried }.minWithOrNull(compareBy({ it.id == stopped }, { it.createdAt })) ?: break
            stopped = scan.id
            try {
                filesOf(link).upload(scan.id, scan.name, scans.pdf(scan.id))
                record(scan, link, UploadState.DONE)
            } catch (_: SignInNeededException) {
                store.update(link.id) { it.copy(signInAgain = true) }
                // Unless there is another connection by now, this ends the run.
            } catch (e: CloudException) {
                when {
                    e is CloudFullException -> record(scan, link, UploadState.FULL)
                    e.lasting -> record(scan, link, UploadState.FAILED)
                    else -> tried += scan.id
                }
            } catch (_: IOException) {
                // Twice in a row means that there is no network. Once may be due to the scan, or it has just been deleted.
                if (scans.find(scan.id) != null) {
                    tried += scan.id
                    if (broken) { stopped = null; return RunResult.LATER }
                    broken = true
                    stopped = null
                    continue
                }
            }
            broken = false
            stopped = null
        }
        return if (tried.isEmpty()) RunResult.DONE else RunResult.LATER
    }

    private suspend fun record(scan: Scan, link: CloudLink, state: UploadState) = scans.setUpload(scan.id, Upload(state, link.id, link.service))

    private fun filesOf(link: CloudLink): CloudFiles {
        val access = if (link.service == CloudService.GOOGLE_DRIVE) google.forAccount(link.account.orEmpty()) else OAuthAccess(link, store, oauth, now)
        return cloudFiles(link.service, access, transport)
    }
}

fun Scan.waitsFor(link: CloudLink) = upload?.state == UploadState.WAITING && upload.linkId == link.id
