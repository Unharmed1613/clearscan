package eu.clearscan.app.core.name

import org.junit.Assert.assertEquals
import org.junit.Test

class FileNameTest {
    @Test fun forbiddenCharactersBecomeOneSpace() {
        assertEquals("Amt Bescheid", cleanName(" Amt/Bescheid. ", "x"))
        assertEquals("a b c", cleanName("a:*?\"<>|b\n\u0000c\\", "x"))
    }

    @Test fun nothingLeftGivesTheFallback() {
        assertEquals("x", cleanName("  /  ", "x")); assertEquals("x", cleanName("...", "x")); assertEquals("x", cleanName("", "x"))
    }

    @Test fun longNamesAreCut() {
        assertEquals(120, cleanName("a".repeat(500), "x").length)
        // Never through the middle of an emoji.
        assertEquals("a".repeat(119), cleanName("a".repeat(119) + "\uD83D\uDE00", "x"))
    }

    @Test fun fileNameHasExactlyOneEnding() {
        assertEquals("Rechnung.pdf", pdfFileName("Rechnung.PDF", "x")); assertEquals("Rechnung.pdf", pdfFileName("Rechnung", "x"))
        assertEquals("Rechnung.pdf", pdfFileName("Rechnung.pdf.pdf", "x"))
        assertEquals("x.pdf", pdfFileName(null, "x")); assertEquals("x.pdf", pdfFileName(".pdf", "x"))
        assertEquals("Rechnung.pdf", pdfFileName("Rechnung.pdf.", "x")); assertEquals("Rechnung.pdf", pdfFileName("Rechnung.pdf?", "x"))
        assertEquals("a".repeat(120) + ".pdf", pdfFileName("a".repeat(120) + ".pdf", "x"))
        assertEquals("a b.pdf", pdfFileName("a/b.pdf", "x"))
    }
}
