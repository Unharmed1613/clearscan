package eu.clearscan.app.scans

import eu.clearscan.app.cloud.CloudService
import kotlinx.serialization.Serializable

/** A saved scan. [pageCount] is 0 if it is not known. */
data class Scan(val id: String, val name: String, val createdAt: Long, val pageCount: Int, val upload: Upload? = null)

/** FULL and FAILED: the service refused, only the user can do something about it. */
enum class UploadState { WAITING, DONE, FULL, FAILED }

/** What became of the upload to [service]. [linkId] is the connection it is meant for. */
@Serializable
data class Upload(val state: UploadState, val linkId: String, val service: CloudService)
