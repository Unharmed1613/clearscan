package eu.clearscan.app.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

fun HttpBody.text(): String = ByteArrayOutputStream().also(writeTo).toString("UTF-8").also { check(it.toByteArray().size.toLong() == length) }

class OAuthTest {
    private var now = 1_000_000L
    private var answer = HttpResponse(200, """{"access_token":"a","refresh_token":"r","expires_in":3600}""")
    private var sent = ""
    private val config = CloudConfig("kid", "ksecret", "dkey", googleRegistered = true)
    private val oauth = OAuth(config, "eu.test", { sent = "${it.url} ${it.body!!.text()}"; answer }, { now })

    /** RFC 7636, appendix B. */
    @Test fun theChallengeIsTheOneOfTheStandard() =
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", challengeOf("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))

    @Test fun koofrAsksForTheFolderRights() {
        val signIn = oauth.begin(CloudService.KOOFR)
        val page = oauth.pageFor(signIn)
        assertTrue(page.startsWith("https://app.koofr.net/oauth2/auth?"))
        assertTrue(page.contains("scope=mounts.read%20files.read%20files.edit&"))
        assertTrue(page.contains("redirect_uri=eu.test%3A%2F%2Foauth%2Fkoofr"))
        assertTrue(page.contains("state=${signIn.state}"))
    }

    @Test fun eachSignInHasItsOwnState() {
        val first = oauth.begin(CloudService.DROPBOX)
        assertNotEquals(first.state, oauth.begin(CloudService.DROPBOX).state)
        val page = oauth.pageFor(first)
        assertTrue(page.contains("code_challenge=${challengeOf(first.verifier)}") && page.contains("token_access_type=offline"))
        assertFalse(page.contains(first.verifier))
    }

    @Test fun codesBecomeTokens() {
        val signIn = oauth.begin(CloudService.DROPBOX)
        val tokens = oauth.exchange(signIn, "c o+de")
        assertEquals(listOf("a", "r", now + 3_540_000), listOf(tokens.access, tokens.refresh, tokens.expiresAt))
        assertTrue(sent.startsWith("https://api.dropboxapi.com/oauth2/token "))
        assertTrue(sent.contains("code=c%20o%2Bde") && sent.contains("code_verifier=${signIn.verifier}"))
        assertFalse(sent.contains("client_secret"))
        oauth.exchange(oauth.begin(CloudService.KOOFR), "x")
        assertTrue(sent.contains("client_secret=ksecret")); assertFalse(sent.contains("code_verifier"))
    }

    @Test fun exchangeNeedsARefreshToken() {
        answer = HttpResponse(200, """{"access_token":"a"}""")
        assertThrows(CloudException::class.java) { oauth.exchange(oauth.begin(CloudService.KOOFR), "x") }
    }

    @Test fun aWithdrawnGrantIsToldFromAFailure() {
        answer = HttpResponse(400, """{"error":"invalid_grant"}""")
        assertThrows(SignInNeededException::class.java) { oauth.renew(CloudService.KOOFR, "r") }
        for (other in listOf(HttpResponse(400, "?"), HttpResponse(503), HttpResponse(200, "[]"))) {
            answer = other
            assertThrows(CloudException::class.java) { oauth.renew(CloudService.KOOFR, "r") }
        }
    }

    @Test fun aSignInWaitsTenMinutes() {
        val signIn = oauth.begin(CloudService.KOOFR)
        now += OAuth.SIGN_IN_MILLIS
        assertTrue(oauth.isFresh(signIn))
        now += 1
        assertFalse(oauth.isFresh(signIn))
        now = signIn.startedAt - 1
        assertFalse(oauth.isFresh(signIn))
    }

    @Test fun onlyRegisteredServicesAreOffered() {
        assertEquals(emptyList<CloudService>(), CloudConfig().services)
        assertEquals(CloudService.entries, config.services)
        assertEquals(listOf(CloudService.DROPBOX), CloudConfig(koofrClientId = "x", dropboxAppKey = "y").services)
    }

    @Test fun theTransportLeadsNowhereElse() {
        for (url in listOf("https://example.org/", "http://app.koofr.net/", "https://app.koofr.net:444/", "https://app.koofr.net@example.org/", "https://app.koofr.net.example.org/")) {
            assertThrows(url, IllegalArgumentException::class.java) { HttpsTransport.send(HttpRequest("GET", url)) }
        }
    }
}
