package io.github.abooodbah.leanrows

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The Simplified Chinese and Japanese tables hold the desktop's own text and
 * nothing else: every string is the desktop's at the tag in
 * tools/l10n/desktop-tag.txt, with only the changes tools/l10n/generate.py
 * describes. Strings that exist only on Android are left out, so they show
 * in English.
 */
class StringsTest {
    private val tools = File("../tools/l10n")
    private val mapping = JSONObject(File(tools, "mapping.json").readText())
    private val desktop = JSONObject(File(tools, "desktop.json").readText())

    private fun JSONObject.keyNames(): Set<String> = keys().asSequence().toSet()

    private class Entry(val text: String, val translatable: Boolean)

    /** The strings of one values folder, as Android reads them. */
    private fun strings(folder: String): Map<String, Entry> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings.xml")).documentElement
        val nodes = root.getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }.associate {
            it.getAttribute("name") to Entry(android(it.textContent), it.getAttribute("translatable") != "false")
        }
    }

    /** Android's own reading of a string resource: quotes keep spaces, backslashes escape. */
    private fun android(raw: String): String {
        val out = StringBuilder()
        var quoted = false
        var index = 0
        while (index < raw.length) {
            val char = raw[index]
            when {
                char == '\\' && index + 1 < raw.length -> {
                    out.append(if (raw[index + 1] == 'n') '\n' else raw[index + 1])
                    index++
                }
                char == '"' -> quoted = !quoted
                !quoted && char.isWhitespace() && (out.isEmpty() || out.last() == ' ') -> Unit
                !quoted && char.isWhitespace() -> out.append(' ')
                else -> out.append(char)
            }
            index++
        }
        return if (raw.trimEnd().endsWith('"')) out.toString() else out.toString().trimEnd()
    }

    /** The desktop's text after the generator's mechanical changes. */
    private fun fromDesktop(name: String, language: String): String {
        val entry = mapping.getJSONObject(name)
        val arguments = entry.optJSONObject("arguments")
        var text = desktop.getJSONObject(language).getString(entry.getString("desktop"))
        text = text.replace(Regex("""\(&[A-Za-z]\)"""), "").replace(Regex("&([A-Za-z])"), "$1")
        text = text.removePrefix(" | ").removeSuffix(" | ").replace(" | ", " · ").replace(" ({keys})", "")
        text = Regex("""\{(\w+)\}""").replace(text) { "%${arguments!!.getInt(it.groupValues[1])}\$s" }
        if (arguments != null) text = Regex("""%(?!\d+\${'$'}s)""").replace(text, "%%")
        return entry.optString("before", "") + text
    }

    private val english = strings("values")
    private val tables = mapOf("zh" to strings("values-zh-rCN"), "ja" to strings("values-ja"))

    @Test fun everyTranslationIsTheDesktopsText() {
        for ((language, table) in tables) {
            assertEquals(language, mapping.keyNames() + "language_tag", table.keys)
            for (name in mapping.keyNames()) {
                assertEquals("$language $name", fromDesktop(name, language), table.getValue(name).text)
            }
        }
        assertEquals("en", english.getValue("language_tag").text)
        assertEquals("zh-CN", tables.getValue("zh").getValue("language_tag").text)
        assertEquals("ja", tables.getValue("ja").getValue("language_tag").text)
    }

    @Test fun translationsKeepTheArgumentsAndTheSpacesAtTheEnds() {
        val argument = Regex("""%\d+\${'$'}s""")
        assertEquals(setOf("%1${'$'}s", "%2${'$'}s"), argument.findAll(english.getValue("find_not_encodable").text).map { it.value }.toSet())
        for ((language, table) in tables) {
            for ((name, entry) in table) {
                val en = english.getValue(name)
                assertTrue("$name is not to be translated", en.translatable)
                assertEquals("$language $name", argument.findAll(en.text).map { it.value }.toSet(), argument.findAll(entry.text).map { it.value }.toSet())
                assertEquals("$language $name starts with a space", en.text.startsWith(" "), entry.text.startsWith(" "))
                assertEquals("$language $name ends with a space", en.text.endsWith(" "), entry.text.endsWith(" "))
                assertFalse("$language $name keeps an access key", Regex("""&[A-Za-z]|\(&""").containsMatchIn(entry.text))
                assertFalse("$language $name keeps the desktop's separator", entry.text.contains(" | "))
            }
        }
    }

    @Test fun theDesktopsTextIsFromItsTablesAtTheTag() {
        assertEquals("v0.12.0", File(tools, "desktop-tag.txt").readText().trim())
        val keys = mapping.keyNames().map { mapping.getJSONObject(it).getString("desktop") }.toSet()
        for (language in listOf("en", "zh", "ja")) assertEquals(language, keys, desktop.getJSONObject(language).keyNames())
        // The phone's English is the desktop's English, apart from letter case
        // and an ellipsis, for the strings marked "same"; the others are
        // marked "near" and listed in the pull request.
        val differ = mapping.keyNames().filter { name ->
            val desktopEnglish = fromDesktop(name, "en").replace("...", "").replace("…", "").lowercase()
            val same = desktopEnglish == english.getValue(name).text.replace("…", "").lowercase()
            same != (mapping.getJSONObject(name).getString("match") == "same")
        }
        assertEquals(emptyList<String>(), differ)
    }
}
