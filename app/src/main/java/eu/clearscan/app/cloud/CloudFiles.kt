package eu.clearscan.app.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID

/** The folder of the app at one service. */
fun interface CloudFiles {
    /**
     * Puts [pdf] there as "[name].pdf", never over another file: a taken name gets a number. If the answer to an
     * earlier try got lost, the file is not sent a second time. Throws an [java.io.IOException] when it fails.
     */
    suspend fun upload(scanId: String, name: String, pdf: File)
}

fun cloudFiles(service: CloudService, access: Access, transport: Transport): CloudFiles {
    val calls = Calls(access, transport)
    return when (service) {
        CloudService.KOOFR -> KoofrFiles(calls)
        CloudService.GOOGLE_DRIVE -> DriveFiles(calls)
        CloudService.DROPBOX -> DropboxFiles(calls)
    }
}

private const val FOLDER = "clearscan"
private val JSON = mapOf("Content-Type" to "application/json")

private class Calls(private val access: Access, private val transport: Transport) {
    /** Any answer but "not signed in"; a refused token is renewed once. */
    suspend fun ask(method: String, url: String, headers: Map<String, String> = emptyMap(), body: HttpBody? = null): HttpResponse =
        withContext(Dispatchers.IO) {
            val job = coroutineContext.job
            fun send(token: String) = transport.send(HttpRequest(method, url, headers + ("Authorization" to "Bearer $token"), body?.whileActive(job)))
            val token = access.token(null)
            val first = send(token)
            if (first.status != 401) return@withContext first
            val second = send(access.token(token))
            if (second.status == 401) throw SignInNeededException()
            second
        }
}

/** Breaks off once [job] is cancelled. A file under way would otherwise go out to its end, also over mobile data. */
private fun HttpBody.whileActive(job: Job) = HttpBody(length) { out ->
    fun check() { if (job.isCancelled) job.ensureActive() }
    writeTo(object : OutputStream() {
        override fun write(b: Int) { check(); out.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) { check(); out.write(b, off, len) }
    })
}

private fun HttpResponse.orFail(): HttpResponse {
    if (ok) return this
    val reason = text.lowercase()
    // Missing, slow, locked and "too many": worth another try. Looked at first, as Google also calls "too fast" a quota.
    val passing = status in setOf(404, 408, 423, 429) || PASSING.any { it in reason }
    if (!passing && (status == 413 || status == 507 || status in 400..499 && FULL.any { it in reason })) throw CloudFullException()
    throw CloudException("Status $status", lasting = !passing && status in 400..499)
}

private val FULL = listOf("insufficient_space", "storagequotaexceeded", "quota exceeded", "quotaexceeded")
private val PASSING = listOf("ratelimitexceeded", "dailylimitexceeded", "too_many_write_operations")

/** An answer that cannot be read must not pass for an empty folder. */
private fun HttpResponse.items(name: String): List<JsonObject> =
    (jsonOf(text)?.get(name) as? JsonArray ?: throw CloudException("No $name")).filterIsInstance<JsonObject>()

/** In a visible folder at the top, as Koofr has none for apps. */
private class KoofrFiles(private val calls: Calls) : CloudFiles {
    override suspend fun upload(scanId: String, name: String, pdf: File) {
        // The person's own storage, not a connected one.
        val place = calls.ask("GET", "$HOST/api/v2.1/places").orFail().items("places").firstOrNull { (it["isPrimary"] as? JsonPrimitive)?.booleanOrNull == true }
        val mount = "mounts/${encoded(place.text("id") ?: throw CloudException("No storage"))}/files"
        val list = calls.ask("GET", "$HOST/api/v2.1/$mount/list?" + formOf("path" to "/$FOLDER"))
        if (list.status == 404) {
            val made = calls.ask("POST", "$HOST/api/v2.1/$mount/folder?" + formOf("path" to "/"), JSON, HttpBody(buildJsonObject { put("name", FOLDER) }.toString()))
            // 409: it is there by now.
            if (made.status != 409) made.orFail()
        } else {
            val sameSize = list.orFail().items("files").filter { (it["size"] as? JsonPrimitive)?.longOrNull == pdf.length() }
            if (sameSize.isNotEmpty()) {
                val hash = withContext(Dispatchers.IO) { md5(pdf) }
                if (sameSize.any { it.text("hash").equals(hash, ignoreCase = true) }) return
            }
        }
        val boundary = "clearscan-${UUID.randomUUID()}"
        // The name counts that is in the address. In here only plain letters are safe.
        val body = HttpBody(pdf).between(
            "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"scan.pdf\"\r\nContent-Type: application/pdf\r\n\r\n",
            "\r\n--$boundary--\r\n",
        )
        val target = formOf("path" to "/$FOLDER", "filename" to "$name.pdf", "autorename" to "true", "overwrite" to "false")
        calls.ask("POST", "$HOST/content/api/v2.1/$mount/put?$target", mapOf("Content-Type" to "multipart/form-data; boundary=$boundary"), body).orFail()
    }

    private fun md5(file: File): String {
        val digest = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object { const val HOST = "https://app.koofr.net" }
}

/** In the folder Dropbox gives the app, Apps/clearscan; the app sees nothing else. */
private class DropboxFiles(private val calls: Calls) : CloudFiles {
    override suspend fun upload(scanId: String, name: String, pdf: File) {
        // "add" leaves it at that if the same content is there under this name, and numbers the name if other content is.
        val place = buildJsonObject { put("path", "/$name.pdf"); put("mode", "add"); put("autorename", true); put("mute", true) }
        val size = pdf.length()
        if (size <= PART) {
            send("upload", place, HttpBody(pdf))
            return
        }
        // One request may only carry 150 MB. The file appears with the last one.
        val session = jsonOf(send("upload_session/start", buildJsonObject { }, HttpBody(pdf, 0, PART)).text).text("session_id") ?: throw CloudException("No session")
        var sent = PART
        fun cursor() = buildJsonObject { put("session_id", session); put("offset", sent) }
        while (size - sent > PART) {
            send("upload_session/append_v2", buildJsonObject { put("cursor", cursor()) }, HttpBody(pdf, sent, PART))
            sent += PART
        }
        send("upload_session/finish", buildJsonObject { put("cursor", cursor()); put("commit", place) }, HttpBody(pdf, sent, size - sent))
    }

    private suspend fun send(operation: String, argument: JsonObject, body: HttpBody): HttpResponse {
        // A header carries only ASCII, names may have any letter.
        val ascii = argument.toString().map { if (it.code in 32..126) it.toString() else "\\u%04x".format(it.code) }.joinToString("")
        val headers = mapOf("Dropbox-API-Arg" to ascii, "Content-Type" to "application/octet-stream")
        return calls.ask("POST", "https://content.dropboxapi.com/2/files/$operation", headers, body).orFail()
    }

    private companion object { const val PART = 100L * 1024 * 1024 }
}

/** In a visible folder of the person's Drive. The app only finds files it has made itself, wherever they have been moved to. */
private class DriveFiles(private val calls: Calls) : CloudFiles {
    override suspend fun upload(scanId: String, name: String, pdf: File) {
        if (find("appProperties has { key='scan' and value='$scanId' }") != null) return
        val folder = find("mimeType = '$FOLDER_TYPE' and name = '$FOLDER'") ?: makeFolder()
        val about = buildJsonObject {
            put("name", "$name.pdf")
            put("mimeType", "application/pdf")
            putJsonArray("parents") { add(folder) }
            putJsonObject("appProperties") { put("scan", scanId) }
        }
        // "Resumable" is the only way for more than 5 MB: first an address, then the content.
        val opened = calls.ask("POST", "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable", JSON, HttpBody(about.toString())).orFail()
        val address = opened.location ?: throw CloudException("No address to upload to")
        calls.ask("PUT", address, mapOf("Content-Type" to "application/pdf"), HttpBody(pdf)).orFail()
    }

    /** The id of the first match that is not in the bin. */
    private suspend fun find(query: String): String? =
        calls.ask("GET", "$API?" + formOf("q" to "$query and trashed = false", "fields" to "files(id)")).orFail().items("files").firstOrNull().text("id")

    private suspend fun makeFolder(): String {
        val made = calls.ask("POST", API, JSON, HttpBody(buildJsonObject { put("name", FOLDER); put("mimeType", FOLDER_TYPE) }.toString())).orFail()
        return jsonOf(made.text).text("id") ?: throw CloudException("No folder")
    }

    private companion object {
        const val API = "https://www.googleapis.com/drive/v3/files"
        const val FOLDER_TYPE = "application/vnd.google-apps.folder"
    }
}
