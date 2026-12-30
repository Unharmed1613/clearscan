package eu.clearscan.app.cloud

import android.content.Intent
import eu.clearscan.app.scans.Scan
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.scans.Upload
import eu.clearscan.app.scans.UploadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.URLDecoder

/** Enough of Dropbox to upload to. */
class FakeDropbox : Transport {
    val names = mutableListOf<String>()
    var before: (name: String) -> Unit = {}
    var answer: (name: String) -> HttpResponse = { HttpResponse(200, "{}") }

    override fun send(request: HttpRequest): HttpResponse {
        if (request.url.endsWith("/oauth2/token")) return HttpResponse(200, """{"access_token":"a","refresh_token":"r","expires_in":14400}""")
        val name = jsonOf(request.headers.getValue("Dropbox-API-Arg")).text("path")!!.removePrefix("/")
        before(name)
        return answer(name).also { if (it.ok) names += name }
    }
}

object NoGoogle : GoogleAccess {
    override fun available() = false
    override suspend fun authorize() = throw CloudException("None")
    override fun grantFrom(answer: Intent?): GoogleGrant? = null
    override fun forAccount(account: String) = Access { throw CloudException("None") }
}

class CloudUploadTest {
    @get:Rule val temp = TemporaryFolder()
    private val dropbox = FakeDropbox()
    private var now = 1_000L
    private var scheduled = 0
    private val scans by lazy { ScanStore(File(temp.root, "scans")) }
    private val links by lazy { LinkStore(File(temp.root, "link"), PlainSealer) }
    private val config = CloudConfig(dropboxAppKey = "key")
    private fun cloud(links: LinkStore = this.links) = CloudUpload(
        config, links, OAuth(config, "eu.test", dropbox) { now }, NoGoogle, dropbox, scans, { now }, schedule = { scheduled++ }, cancelScheduled = { scheduled = 0 },
    )
    private val cloud by lazy { cloud() }

    private suspend fun CloudUpload.begin() = URLDecoder.decode(signInPage(CloudService.DROPBOX).substringAfter("&state=").substringBefore("&"), "UTF-8")
    private suspend fun connect() = cloud.finishSignIn(cloud.begin(), "code")
    private suspend fun scan(name: String, at: Long): Scan {
        val work = temp.newFolder().apply { File(this, "scan.pdf").writeText(name); File(this, "thumb.jpg").writeText("t") }
        return scans.add(work, name, at, 1)
    }
    private fun state(scan: Scan) = scans.find(scan.id)?.upload?.state

    @Test fun answerWithKnownStateConnects() = runBlocking {
        connect()
        assertEquals(CloudService.DROPBOX, cloud.link.value!!.service)
        assertEquals(CloudMessage.CONNECTED, cloud.message.value)
    }

    /** Android may remove the app while the browser is in front. */
    @Test fun answerAfterARestartStillConnects() = runBlocking {
        val state = cloud.begin()
        val again = LinkStore(File(temp.root, "link"), PlainSealer)
        cloud(again).finishSignIn(state, "code")
        assertEquals(CloudService.DROPBOX, again.link.value!!.service)
    }

    @Test fun strangeAnswersConnectNothing() = runBlocking {
        val state = cloud.begin()
        cloud.finishSignIn("unknown", "code"); cloud.finishSignIn(null, null)
        assertNull(cloud.message.value)
        cloud.finishSignIn(state, null)
        assertEquals(CloudMessage.NOT_CONNECTED, cloud.message.value)
        val late = cloud.begin()
        now += OAuth.SIGN_IN_MILLIS + 1
        cloud.finishSignIn(late, "code")
        assertNull(cloud.link.value)
    }

    @Test fun nothingIsQueuedWithoutAService() = runBlocking {
        val a = scan("a", 1)
        cloud.queue(a.id)
        assertNull(state(a)); assertEquals(0, scheduled)
    }

    @Test fun uploadsOldestFirstUnderTheCurrentName() = runBlocking {
        connect()
        val b = scan("b", 2); val a = scan("a", 1); val other = scan("c", 3)
        cloud.queue(b.id); cloud.queue(a.id)
        assertTrue(scheduled >= 2)
        scans.rename(a.id, "new")
        assertEquals(RunResult.DONE, cloud.run())
        assertEquals(listOf("new.pdf", "b.pdf"), dropbox.names)
        assertEquals(listOf(UploadState.DONE, UploadState.DONE, null), listOf(state(a), state(b), state(other)))
    }

    @Test fun noNetworkKeepsItWaiting() = runBlocking {
        connect(); val a = scan("a", 1); cloud.queue(a.id)
        dropbox.answer = { throw IOException("No network") }
        assertEquals(RunResult.LATER, cloud.run())
        assertEquals(UploadState.WAITING, state(a))
        dropbox.answer = { HttpResponse(200, "{}") }
        assertEquals(RunResult.DONE, cloud.run())
        assertEquals(UploadState.DONE, state(a))
    }

    /** One scan the service stumbles over must not hold up the others. */
    @Test fun aPassingFaultLetsTheOthersThrough() = runBlocking {
        connect(); val a = scan("a", 1); val b = scan("b", 2); cloud.queue(a.id); cloud.queue(b.id)
        dropbox.answer = { if (it == "a.pdf") HttpResponse(500) else HttpResponse(200, "{}") }
        assertEquals(RunResult.LATER, cloud.run())
        assertEquals(listOf(UploadState.WAITING, UploadState.DONE), listOf(state(a), state(b)))
    }

    /** A connection may break at one scan each time, for example when the service hangs up on it. */
    @Test fun aScanThatAlwaysBreaksOffLetsTheOthersThrough() = runBlocking {
        connect(); val a = scan("a", 1); val b = scan("b", 2); cloud.queue(a.id); cloud.queue(b.id)
        dropbox.answer = { if (it == "a.pdf") throw IOException("Broken pipe") else HttpResponse(200, "{}") }
        assertEquals(RunResult.LATER, cloud.run())
        assertEquals(listOf(UploadState.WAITING, UploadState.DONE), listOf(state(a), state(b)))
    }

    @Test fun twoBreaksInARowMeanNoNetwork() = runBlocking {
        connect(); for (i in 1..4) cloud.queue(scan("s$i", i.toLong()).id)
        var tries = 0
        dropbox.answer = { tries++; throw IOException("No network") }
        assertEquals(RunResult.LATER, cloud.run())
        assertEquals(2, tries)
    }

    /** Android gives a job limited time. The scan that used it up goes to the back. */
    @Test fun afterAStopTheOthersGoFirst() = runBlocking {
        connect(); val a = scan("a", 1); val b = scan("b", 2); cloud.queue(a.id); cloud.queue(b.id)
        dropbox.before = { throw CancellationException("Stopped") }
        try { cloud.run() } catch (_: CancellationException) { }
        dropbox.before = { }
        assertEquals(RunResult.DONE, cloud.run())
        assertEquals(listOf("b.pdf", "a.pdf"), dropbox.names)
    }

    @Test fun anAnswerThatCannotBeStoredIsNoCrash() = runBlocking {
        val state = cloud.begin()
        // A folder in the way: nothing can be written any more.
        File(temp.root, "link.tmp").mkdirs()
        cloud.finishSignIn(state, "code")
        assertEquals(CloudMessage.NOT_CONNECTED, cloud.message.value)
    }

    @Test fun refusalsFailWithAReason() = runBlocking {
        connect(); val a = scan("a", 1); val b = scan("b", 2); cloud.queue(a.id); cloud.queue(b.id)
        dropbox.answer = { HttpResponse(409, if (it == "a.pdf") """{"error_summary":"path/insufficient_space/."}""" else """{"error_summary":"path/disallowed_name/."}""") }
        assertEquals(RunResult.DONE, cloud.run())
        assertEquals(listOf(UploadState.FULL, UploadState.FAILED), listOf(state(a), state(b)))
    }

    @Test fun expiredSignInKeepsAllWaitingUntilTheUserIsBack() = runBlocking {
        connect(); val a = scan("a", 1); cloud.queue(a.id)
        val id = cloud.link.value!!.id
        cloud.setOnlyWifi(true)
        dropbox.answer = { HttpResponse(401) }
        assertEquals(RunResult.DONE, cloud.run())
        assertTrue(cloud.link.value!!.signInAgain); assertEquals(UploadState.WAITING, state(a))
        dropbox.answer = { HttpResponse(200, "{}") }
        scheduled = 0
        connect()
        assertEquals(id, cloud.link.value!!.id); assertTrue(cloud.link.value!!.onlyWifi); assertEquals(1, scheduled)
        cloud.run()
        assertEquals(UploadState.DONE, state(a))
    }

    @Test fun scansOfAnEarlierConnectionStayWhereTheyAre() = runBlocking {
        connect(); val a = scan("a", 1); cloud.queue(a.id)
        val old = cloud.link.value!!.id
        cloud.disconnect()
        assertEquals(0, scheduled)
        connect()
        assertNotEquals(old, cloud.link.value!!.id)
        cloud.run()
        assertEquals(emptyList<String>(), dropbox.names)
    }

    @Test fun disconnectDuringUploadStopsTheRest() = runBlocking {
        connect(); val a = scan("a", 1); val b = scan("b", 2); cloud.queue(a.id); cloud.queue(b.id)
        dropbox.before = { links.disconnect(); links.connect(CloudLink(CloudService.DROPBOX, accessToken = "x", expiresAt = Long.MAX_VALUE)) }
        cloud.run()
        assertEquals(listOf("a.pdf"), dropbox.names)
        assertEquals(UploadState.WAITING, state(b))
    }

    @Test fun deleteDuringUploadDoesNotBringItBack() = runBlocking {
        connect(); val a = scan("a", 1); cloud.queue(a.id)
        dropbox.before = { runBlocking { ScanStore(File(temp.root, "scans")).delete(a.id) } }
        assertEquals(RunResult.DONE, cloud.run())
        assertNull(scans.find(a.id)); assertEquals(0, File(temp.root, "scans").list()!!.size)
    }

    @Test fun scanQueuedDuringARunGoesAlongInIt() = runBlocking {
        connect(); val a = scan("a", 1); val b = scan("b", 2); cloud.queue(a.id)
        dropbox.before = { if (it == "a.pdf") runBlocking { cloud.queue(b.id) } }
        cloud.run()
        assertEquals(listOf("a.pdf", "b.pdf"), dropbox.names)
    }

    @Test fun waitingScansAreScheduledAgainAfterAStart() = runBlocking {
        connect(); val a = scan("a", 1)
        scheduled = 0
        cloud.resume()
        assertEquals(0, scheduled)
        cloud.queue(a.id); scheduled = 0
        cloud.resume()
        assertEquals(1, scheduled)
    }

    @Test fun uploadStateSurvivesRenameAndDamage() = runBlocking {
        val a = scan("a", 1)
        val upload = Upload(UploadState.WAITING, "link", CloudService.KOOFR)
        scans.setUpload(a.id, upload)
        scans.rename(a.id, "b")
        assertEquals(upload, ScanStore(File(temp.root, "scans")).find(a.id)!!.upload)
        File(temp.root, "scans/${a.id}/upload.json").writeText("{ no")
        assertEquals("b", scans.find(a.id)!!.name); assertNull(scans.find(a.id)!!.upload)
        scans.delete(a.id); scans.setUpload(a.id, upload)
        assertEquals(0, File(temp.root, "scans").list()!!.size)
    }
}
