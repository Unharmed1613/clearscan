package eu.clearscan.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringsTest {
    private val placeholder = Regex("%(\\d+\\$)?[sd]")

    /** Key (with the plural form) to the placeholders in its text. */
    private fun read(folder: String): Map<String, List<String>> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings.xml")).documentElement
        val result = mutableMapOf<String, List<String>>()
        fun add(key: String, text: String) { result[key] = placeholder.findAll(text).map { it.value }.sorted().toList() }
        for (i in 0 until root.childNodes.length) {
            val e = root.childNodes.item(i) as? Element ?: continue
            if (e.getAttribute("translatable") == "false") continue
            if (e.tagName == "plurals") {
                val items = e.getElementsByTagName("item")
                for (j in 0 until items.length) (items.item(j) as Element).let { add(e.getAttribute("name") + "/" + it.getAttribute("quantity"), it.textContent) }
            } else add(e.getAttribute("name"), e.textContent)
        }
        return result
    }

    /** The languages of the app and the plural forms each of them needs. */
    private val languages = mapOf(
        "ar" to setOf("zero", "one", "two", "few", "many", "other"), "b+zh+Hans" to setOf("other"), "b+zh+Hant" to setOf("other"),
        "de" to setOf("one", "other"), "es" to setOf("one", "many", "other"), "fr" to setOf("one", "many", "other"),
        "hi" to setOf("one", "other"), "in" to setOf("other"), "it" to setOf("one", "many", "other"), "nl" to setOf("one", "other"),
        "pl" to setOf("one", "few", "many", "other"), "pt-rBR" to setOf("one", "many", "other"), "ru" to setOf("one", "few", "many", "other"),
        "sl" to setOf("one", "two", "few", "other"), "tr" to setOf("one", "other"), "uk" to setOf("one", "few", "many", "other"),
    )

    @Test fun everyLanguageIsComplete() {
        val english = read("values")
        assertTrue(english.size > 10)
        val folders = File("src/main/res").list()!!.filter { it.startsWith("values-") && File("src/main/res/$it/strings.xml").exists() }
        assertEquals(languages.keys.map { "values-$it" }.toSet(), folders.toSet())
        for ((language, forms) in languages) {
            val expected = english.filterKeys { '/' !in it } +
                english.filterKeys { it.endsWith("/other") }.flatMap { (key, value) -> forms.map { "${key.substringBefore('/')}/$it" to value } }
            assertEquals(language, expected, read("values-$language"))
            assertTrue(language, File("src/main/res/values-$language/strings_info_page.xml").exists())
        }
    }
}
