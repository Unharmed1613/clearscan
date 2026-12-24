package eu.clearscan.app.core.name

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ScanNameTest {
    @Test fun nameStartsWithTheDate() = assertEquals("2026-01-09 Brief", defaultName(LocalDate.of(2026, 1, 9), "Brief"))

    @Test fun takenNameGetsANumber() {
        assertEquals("2026-12-19 Brief (3)", uniqueName("2026-12-19 Brief", listOf("2026-12-19 Brief", "2026-12-19 brief (2)")))
        assertEquals("Brief", uniqueName("Brief", listOf("Rechnung")))
    }

    /** The number counts towards the length a file name may have. */
    @Test fun numberedNameStaysShortEnough() {
        val long = "a".repeat(120)
        assertEquals("a".repeat(116) + " (2)", uniqueName(long, listOf(long)))
    }
}
