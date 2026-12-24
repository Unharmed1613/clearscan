package eu.clearscan.app

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Scans must never end up in a Google backup. Only the move from phone to phone may take them. */
class BackupRulesTest {
    private val everything = setOf("root", "file", "database", "sharedpref", "external")

    private fun parse(path: String): Element = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }.newDocumentBuilder().parse(File("src/main/$path")).documentElement
    private fun Element.children(tag: String) = getElementsByTagName(tag).let { list -> List(list.length) { list.item(it) as Element } }
    private fun rules(section: String) = parse("res/xml/data_extraction_rules.xml").children(section).single()

    /** A domain without a path is excluded as a whole. */
    private fun assertNothing(rules: Element) {
        assertEquals(0, rules.children("include").size)
        assertEquals(everything, rules.children("exclude").filter { it.getAttribute("path").let { p -> p.isEmpty() || p == "." } }.map { it.getAttribute("domain") }.toSet())
    }

    @Test fun cloudBackupExcludesEverything() = assertNothing(rules("cloud-backup"))

    @Test fun transferTakesOnlyScans() {
        val includes = rules("device-transfer").children("include").map { it.getAttribute("domain") to it.getAttribute("path") }
        assertEquals(listOf("file" to "scans/"), includes)
    }

    @Test fun oldAndroidBacksUpNothing() = assertNothing(parse("res/xml/backup_rules.xml"))

    @Test fun manifestUsesTheRules() {
        val app = parse("AndroidManifest.xml").children("application").single()
        assertEquals("@xml/backup_rules", app.getAttribute("android:fullBackupContent"))
        assertEquals("@xml/data_extraction_rules", app.getAttribute("android:dataExtractionRules"))
        assertEquals("true", app.getAttribute("android:allowBackup"))
    }
}
