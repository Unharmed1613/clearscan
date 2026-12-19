package eu.clearscan.app.core.name

import java.time.LocalDate

/** "2026-12-19 Brief": sorts by date in every file manager. */
fun defaultName(date: LocalDate, word: String): String = "$date $word"
