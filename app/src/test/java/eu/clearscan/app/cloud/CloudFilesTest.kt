package eu.clearscan.app.cloud

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.URI
import java.net.URLDecoder

/** The requests as the services document them, against answers written down here. */
class CloudFilesTest {
    @get:Rule val temp = TemporaryFolder()
    private val requests = mutableListOf<HttpRequest>()
    private val answers = mutableListOf<HttpResponse>()
    private val transport = Transport { requests += it; answers.removeAt(0) }
    private val refused = mutableListOf<String?>()
    private val access = Access { old -> refused += old; if (old == null) "first" else "second" }
    private val pdf by lazy { File(temp.root, "scan.pdf") }
    private val name = "Müller 📄"
    private val places = """{"places":[{"id":"other","isPrimary":false},{"id":"m-1","isPrimary":true}]}"""

    @Before fun write() = pdf.writeText("%PDF")

    private fun upload(service: CloudService) = runBlocking { cloudFiles(service, access, transport).upload("scan-1", name, pdf) }
    private fun answer(status: Int, text: String = "{}", location: String? = null) { answers += HttpResponse(status, text, location) }
    private fun HttpRequest.path() = url.substringBefore('?')
    private fun HttpRequest.query() = URI(url).rawQuery.split("&").associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8") }
    private fun md5(text: String) = java.security.MessageDigest.getInstance("MD5").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    @Test fun koofrMakesTheFolderAndKeepsOtherFiles() {
        answer(200, places); answer(404); answer(200); answer(200)
        upload(CloudService.KOOFR)
        assertEquals(
            listOf(
                "https://app.koofr.net/api/v2.1/places",
                "https://app.koofr.net/api/v2.1/mounts/m-1/files/list",
                "https://app.koofr.net/api/v2.1/mounts/m-1/files/folder",
                "https://app.koofr.net/content/api/v2.1/mounts/m-1/files/put",
            ),
            requests.map { it.path() },
        )
        assertEquals("""{"name":"clearscan"}""", requests[2].body!!.text())
        assertEquals(mapOf("path" to "/clearscan", "filename" to "$name.pdf", "autorename" to "true", "overwrite" to "false"), requests[3].query())
        val boundary = requests[3].headers.getValue("Content-Type").substringAfter("boundary=")
        val body = requests[3].body!!.text()
        assertTrue(body.startsWith("--$boundary\r\n") && body.endsWith("\r\n\r\n%PDF\r\n--$boundary--\r\n"))
        assertFalse(body.contains("Müller"))
        assertEquals("Bearer first", requests[3].headers["Authorization"])
    }

    @Test fun koofrSendsNothingThatIsThereAlready() {
        answer(200, places); answer(200, """{"files":[{"name":"x.pdf","type":"file","size":4,"hash":"${md5("%PDF")}"}]}""")
        upload(CloudService.KOOFR)
        assertEquals(2, requests.size)
    }

    @Test fun koofrTakesOnlyTheSameContentForTheSame() {
        answer(200, places); answer(200, """{"files":[{"name":"$name.pdf","type":"file","size":4,"hash":"${md5("else")}"}]}"""); answer(200)
        upload(CloudService.KOOFR)
        assertEquals("POST", requests.last().method)
    }

    @Test fun dropboxNamesArriveInAnAsciiHeader() {
        answer(200)
        upload(CloudService.DROPBOX)
        val request = requests.single()
        assertEquals("https://content.dropboxapi.com/2/files/upload", request.url)
        val argument = request.headers.getValue("Dropbox-API-Arg")
        assertTrue(argument, argument.all { it.code in 32..126 })
        val read = jsonOf(argument)
        assertEquals("/$name.pdf", read.text("path")); assertEquals("add", read.text("mode")); assertEquals("true", read.text("autorename"))
        assertEquals("%PDF", request.body!!.text())
    }

    @Test fun driveMakesTheFolderAndUploads() {
        answer(200, """{"files":[]}"""); answer(200, """{"files":[]}"""); answer(200, """{"id":"f1"}""")
        answer(200, location = "https://www.googleapis.com/upload/drive/v3/files?upload_id=u"); answer(200)
        upload(CloudService.GOOGLE_DRIVE)
        assertEquals("appProperties has { key='scan' and value='scan-1' } and trashed = false", requests[0].query().getValue("q"))
        assertEquals("mimeType = 'application/vnd.google-apps.folder' and name = 'clearscan' and trashed = false", requests[1].query().getValue("q"))
        assertEquals("""{"name":"clearscan","mimeType":"application/vnd.google-apps.folder"}""", requests[2].body!!.text())
        val about = jsonOf(requests[3].body!!.text())
        assertEquals("$name.pdf", about.text("name"))
        assertEquals("""["f1"]""", about!!["parents"].toString()); assertEquals("""{"scan":"scan-1"}""", about["appProperties"].toString())
        assertEquals("PUT", requests[4].method); assertEquals("%PDF", requests[4].body!!.text())
    }

    @Test fun driveSendsNothingThatIsThereAlready() {
        answer(200, """{"files":[{"id":"1"}]}""")
        upload(CloudService.GOOGLE_DRIVE)
        assertEquals(1, requests.size)
    }

    @Test fun aRefusedTokenIsRenewedOnce() {
        answer(401); answer(200)
        upload(CloudService.DROPBOX)
        assertEquals(listOf(null, "first"), refused)
        assertEquals("Bearer second", requests[1].headers["Authorization"]); assertEquals("%PDF", requests[1].body!!.text())
        answer(401); answer(401)
        assertThrows(SignInNeededException::class.java) { upload(CloudService.DROPBOX) }
    }

    @Test fun fullStorageIsToldApart() {
        answer(200, places); answer(200, """{"files":[]}"""); answer(413)
        assertThrows(CloudFullException::class.java) { upload(CloudService.KOOFR) }
        answer(409, """{"error_summary":"path/insufficient_space/.."}""")
        assertThrows(CloudFullException::class.java) { upload(CloudService.DROPBOX) }
        answer(200, """{"files":[]}"""); answer(200, """{"files":[{"id":"f"}]}"""); answer(403, """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}""")
        assertThrows(CloudFullException::class.java) { upload(CloudService.GOOGLE_DRIVE) }
    }

    /** Google words "too fast" much like "full"; this is one of its messages as users report it. */
    @Test fun tooFastIsNotFull() {
        for (reason in listOf("rateLimitExceeded", "dailyLimitExceeded")) {
            answers.clear()
            answer(403, """{"error":{"message":"Quota exceeded for quota metric 'Queries'","errors":[{"reason":"$reason"}]}}""")
            val refusal = assertThrows(CloudException::class.java) { upload(CloudService.GOOGLE_DRIVE) }
            assertFalse(reason, refusal is CloudFullException || refusal.lasting)
        }
    }

    /** Sent in parts, the file must come out whole and in order. */
    @Test fun dropboxTakesALongScanInParts() {
        val part = 100L * 1024 * 1024
        java.io.RandomAccessFile(pdf, "rw").use { file ->
            file.setLength(2 * part + 5)
            for ((at, mark) in listOf(0L to 'a', part to 'b', 2 * part to 'c')) { file.seek(at); file.write(mark.code) }
        }
        answer(200, """{"session_id":"s"}"""); answer(200); answer(200)
        upload(CloudService.DROPBOX)
        assertEquals(listOf("start", "append_v2", "finish"), requests.map { it.url.substringAfter("upload_session/") })
        val cursors = requests.drop(1).map { jsonOf(it.headers.getValue("Dropbox-API-Arg"))!!["cursor"].toString() }
        assertEquals(listOf("""{"session_id":"s","offset":$part}""", """{"session_id":"s","offset":${2 * part}}"""), cursors)
        assertEquals(listOf(part, part, 5L), requests.map { it.body!!.length })
        val firsts = requests.map { request ->
            var first = -1
            var sent = 0L
            request.body!!.writeTo(object : java.io.OutputStream() {
                override fun write(b: Int) = error("Only in blocks")
                override fun write(b: ByteArray, off: Int, len: Int) { if (sent == 0L) first = b[off].toInt(); sent += len }
            })
            assertEquals(request.body.length, sent)
            first.toChar()
        }
        assertEquals(listOf('a', 'b', 'c'), firsts)
    }

    /** Without this the rest of a long scan would still go out over mobile data. */
    @Test fun aStoppedUploadSendsNoMore() {
        pdf.writeBytes(ByteArray(1024 * 1024))
        var sent = 0
        runBlocking {
            val job = launch(start = CoroutineStart.LAZY, context = Dispatchers.IO) {
                val own = coroutineContext[Job]!!
                cloudFiles(CloudService.DROPBOX, access, { request ->
                    request.body!!.writeTo(object : java.io.OutputStream() {
                        override fun write(b: Int) = error("Only in blocks")
                        override fun write(b: ByteArray, off: Int, len: Int) { sent += len; own.cancel() }
                    })
                    HttpResponse(200)
                }).upload("scan-1", name, pdf)
            }
            job.start(); job.join()
        }
        assertTrue("$sent", sent in 1 until 1024 * 1024)
    }

    /** True: asking again brings the same answer. */
    @Test fun lastingRefusalsAreToldFromPassingOnes() {
        fun lasting(status: Int, text: String = "{}"): Boolean {
            answers.clear(); answer(status, text)
            return assertThrows(CloudException::class.java) { upload(CloudService.DROPBOX) }.lasting
        }
        assertTrue(lasting(400)); assertTrue(lasting(409, """{"error_summary":"path/disallowed_name/.."}"""))
        assertFalse(lasting(500)); assertFalse(lasting(429)); assertFalse(lasting(409, """{"error_summary":"path/too_many_write_operations/.."}"""))
        assertFalse(lasting(403, """{"error":{"errors":[{"reason":"userRateLimitExceeded"}]}}"""))
    }

    /** An answer that cannot be read must not pass for an empty folder. */
    @Test fun nonsenseIsNoEmptyFolder() {
        answer(200, places); answer(200, "<html>")
        assertThrows(CloudException::class.java) { upload(CloudService.KOOFR) }
        answer(200, "<html>")
        assertThrows(CloudException::class.java) { upload(CloudService.GOOGLE_DRIVE) }
    }
}
