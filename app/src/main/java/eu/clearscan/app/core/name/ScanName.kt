package eu.clearscan.app.core.name

import java.time.LocalDate

/** "2026-12-19 Brief": sorts by date in every file manager. */
fun defaultName(date: LocalDate, word: String): String = "$date $word"

/** [wanted], or with " (2)", " (3)" ... behind it if the name is [taken]. Upper and lower case count as the same. */
fun uniqueName(wanted: String, taken: Collection<String>): String {
    val used = taken.mapTo(HashSet()) { it.lowercase() }
    var name = wanted
    var number = 2
    while (name.lowercase() in used) {
        val ending = " (${number++})"
        name = wanted.take(MAX_NAME_LENGTH - ending.length).trimEnd() + ending
    }
    return name
}
