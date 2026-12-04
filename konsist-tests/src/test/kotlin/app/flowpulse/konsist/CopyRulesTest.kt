package app.flowpulse.konsist

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Calm copy rules (Phase 6.5): Arabic and English have the same keys, and no text has emoji,
 * old slang, or exclamation marks. Covers every strings.xml pair and the iOS native text (GlanceText.swift).
 */
class CopyRulesTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private val englishFiles: List<File> = root.walkTopDown()
        .onEnter { it.name != "build" && it.name != "node_modules" && !it.name.startsWith(".") }
        .filter { it.name == "strings.xml" && it.parentFile.name == "values" && File(it.parentFile.parentFile, "values-ar/strings.xml").isFile }
        .toList()

    private val stringPattern = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
    private fun strings(file: File): Map<String, String> =
        stringPattern.findAll(file.readText()).associate { it.groupValues[1] to it.groupValues[2] }

    private val emoji = Regex("[\\x{1F300}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{1F000}-\\x{1F2FF}\\x{FE0F}]")
    private val banned = listOf("يا باشا", "بريك", "!")

    private fun problems(text: String): List<String> =
        buildList {
            if (emoji.containsMatchIn(text)) add("emoji")
            banned.filter { text.contains(it) }.forEach { add("\"$it\"") }
        }

    @Test fun `every module has Arabic and English string files`() {
        assertTrue(englishFiles.size >= 7, "expected at least 7 values / values-ar pairs, found ${englishFiles.size}")
    }

    @Test fun `Arabic and English have the same keys`() {
        englishFiles.forEach { en ->
            val ar = File(en.parentFile.parentFile, "values-ar/strings.xml")
            assertEquals(strings(en).keys, strings(ar).keys, "key mismatch in ${ar.relativeTo(root)}")
        }
    }

    @Test fun `no string has emoji, slang or exclamation marks`() {
        val files = englishFiles + englishFiles.map { File(it.parentFile.parentFile, "values-ar/strings.xml") }
        val bad = files.flatMap { f ->
            strings(f).mapNotNull { (k, v) -> problems(v).takeIf { it.isNotEmpty() }?.let { "${f.relativeTo(root)} $k: $it" } }
        }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test fun `iOS native text has no emoji, slang or exclamation marks`() {
        val literals = Regex("\"([^\"]*)\"").findAll(File(root, "iosApp/Glance/GlanceText.swift").readText()).map { it.groupValues[1] }
        val bad = literals.filter { problems(it).isNotEmpty() }.toList()
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test fun `iOS localization strings files have no emoji, slang or exclamation marks`() {
        val stringsFiles = File(root, "iosApp").walkTopDown()
            .onEnter { it.name != "build" && it.name != "DerivedData" && !it.name.startsWith(".") }
            .filter { it.isFile && it.extension == "strings" }
            .toList()
        assertTrue(stringsFiles.size >= 4, "expected EN/AR InfoPlist.strings and Localizable.strings under iosApp")
        val bad = stringsFiles.flatMap { f ->
            Regex("\"([^\"]*)\"").findAll(f.readText()).mapNotNull { m ->
                val text = m.groupValues[1]
                problems(text).takeIf { it.isNotEmpty() }?.let { "${f.relativeTo(root)}: $text -> $it" }
            }
        }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }
}
