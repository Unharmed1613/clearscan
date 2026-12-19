package eu.clearscan.app.core.name

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ScanNameTest {
    @Test fun nameStartsWithTheDate() = assertEquals("2026-01-09 Brief", defaultName(LocalDate.of(2026, 1, 9), "Brief"))
}
