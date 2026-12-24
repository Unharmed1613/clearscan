package eu.clearscan.app.scans

/** A saved scan. [pageCount] is 0 if it is not known. */
data class Scan(val id: String, val name: String, val createdAt: Long, val pageCount: Int)
