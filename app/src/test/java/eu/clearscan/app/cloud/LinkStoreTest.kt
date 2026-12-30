package eu.clearscan.app.cloud

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Leaves the text as it is; the keystore only exists on a phone. */
object PlainSealer : Sealer {
    override fun seal(text: String) = text.toByteArray()
    override fun open(bytes: ByteArray) = bytes.decodeToString()
}

class LinkStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private val file by lazy { File(temp.root, "link") }
    private val link = CloudLink(CloudService.KOOFR, accessToken = "old", refreshToken = "r", expiresAt = 100)

    private fun store() = LinkStore(file, PlainSealer)

    @Test fun survivesANewInstance() {
        store().connect(link)
        assertEquals(link, store().link.value)
        store().disconnect()
        assertNull(store().link.value)
    }

    @Test fun signInSurvivesANewInstanceAndCountsOnce() {
        val signIn = SignIn(CloudService.DROPBOX, "state", "verifier", 5)
        store().begin(signIn)
        val store = store()
        assertNull(store.takeSignIn("other"))
        assertEquals(signIn, store.takeSignIn("state"))
        assertNull(store.takeSignIn("state")); assertNull(store().takeSignIn("state"))
    }

    @Test fun unreadableFileMeansNotConnected() {
        file.writeText("{ no json")
        assertNull(store().link.value)
    }

    @Test fun updateOfAReplacedLinkDoesNothing() {
        val store = store()
        store.connect(link)
        store.connect(CloudLink(CloudService.DROPBOX))
        store.update(link.id) { it.copy(signInAgain = true) }
        assertEquals(false, store.link.value!!.signInAgain)
    }

    @Test fun expiredTokenIsRenewedOnce() = runBlocking {
        val store = store().also { it.connect(link) }
        var asked = 0
        val oauth = OAuth(CloudConfig("i", "s"), "eu.test", { asked++; HttpResponse(200, """{"access_token":"new","expires_in":3600}""") }, { 200 })
        val access = OAuthAccess(link, store, oauth) { 200 }
        assertEquals(listOf("new", "new"), List(2) { async { access.token(null) } }.awaitAll())
        assertEquals(1, asked)
        assertEquals("r", store.link.value!!.refreshToken)
        // Turned down although not expired.
        access.token("new")
        assertEquals(2, asked)
        store.disconnect()
        assertThrows(SignInNeededException::class.java) { runBlocking { access.token(null) } }
        Unit
    }
}
