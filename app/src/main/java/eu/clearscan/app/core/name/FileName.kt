package eu.clearscan.app.core.name

private val FORBIDDEN = Regex("[\\\\/:*?\"<>|\\p{Cntrl}\\s]+")
internal const val MAX_NAME_LENGTH = 120

/** A name every file system takes. [fallback] if nothing is left of [input]. */
fun cleanName(input: String, fallback: String): String {
    var name = input.replace(FORBIDDEN, " ").trim().take(MAX_NAME_LENGTH)
    if (name.lastOrNull()?.isHighSurrogate() == true) name = name.dropLast(1)
    return name.trimEnd(' ', '.').ifEmpty { fallback }
}

/** Always ends in exactly one ".pdf". */
fun pdfFileName(displayName: String?, fallback: String): String {
    var name = displayName.orEmpty().trim()
    while (name.endsWith(".pdf", ignoreCase = true)) name = name.dropLast(4).trim()
    return cleanName(name, fallback) + ".pdf"
}
