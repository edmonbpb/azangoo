package com.azangoo.adhan.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The main screen must expose the horizon and read its location label through the shared policy.
 * Source and XML guards catch the missing view, resource, and wiring without an Android runtime.
 *
 * The header now ships six selectable arrangements (center, spread, chips, columns, trio, glass),
 * so the location label has one suffixed view per block. Every block must still expose a location
 * TextView inside the header band, and renderHeader must fill every copy from the shared policy.
 */
class LocationHeaderTest {

    @Test
    fun mainLayoutExposesLocationLabel() {
        val document = parse(locate("src/main/res/layout/activity_main.xml"))
        val nodes = document.getElementsByTagName("*")
        val all = (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
        for (suffix in BLOCK_SUFFIXES) {
            val location = all.firstOrNull {
                it.getAttributeNS(ANDROID, "id") == "@+id/text_location_$suffix"
            } ?: throw AssertionError(
                "activity_main.xml has no @+id/text_location_$suffix view, so the location name " +
                    "cannot be shown in the $suffix header block"
            )
            assertTrue(
                "text_location_$suffix must be a TextView so it can show the location name",
                location.tagName == "TextView"
            )
            var ancestor = location.parentNode as? Element
            var insideHeaderBand = false
            while (ancestor != null) {
                if (ancestor.getAttributeNS(ANDROID, "id") == "@+id/header_band") {
                    insideHeaderBand = true
                    break
                }
                ancestor = ancestor.parentNode as? Element
            }
            assertTrue(
                "text_location_$suffix must be inside header_band so it appears with the other header text",
                insideHeaderBand
            )
            val width = location.getAttributeNS(ANDROID, "layout_width")
            assertTrue(
                "text_location_$suffix must be wrap_content/match_parent/0dp so the full name fits; found $width",
                width == "wrap_content" || width == "match_parent" || width == "0dp"
            )
            if (width == "0dp") {
                assertTrue(
                    "text_location_$suffix declares layout_width=\"0dp\" and must also carry a " +
                        "layout_weight, otherwise the name collapses to nothing",
                    location.getAttributeNS(ANDROID, "layout_weight").toFloatOrNull()?.let { it > 0f } == true
                )
            }
            assertTrue(
                "text_location_$suffix must be focusable for TalkBack (importantForAccessibility=\"yes\")",
                location.getAttributeNS(ANDROID, "importantForAccessibility") == "yes"
            )
        }
    }

    @Test
    fun mainActivityUsesHorizonLabelAndSharedLocationPolicy() {
        val source = locate("src/main/kotlin/com/azangoo/adhan/ui/MainActivity.kt").readText()
        val header = renderHeaderBody(source)
        assertTrue(
            "MainActivity.kt renderHeader() must read the location label through the shared policy " +
                "(getString(R.string.prayer_horizon, schedule.positionLabel(this)))",
            Regex("""prayer_horizon\s*,?\s*[\s\S]{0,80}?schedule\s*\.\s*positionLabel\s*\(\s*this\s*\)""")
                .containsMatchIn(header)
        )
        assertTrue(
            "MainActivity.kt renderHeader() must fill every header block's location line with that label",
            Regex("""t\s*\.\s*location\s*\.\s*text\s*=\s*locationText""").containsMatchIn(header)
        )
    }

    @Test
    fun horizonLabelExistsInBothLanguages() {
        val files = listOf(
            "values/strings.xml",
            "values-fa/strings.xml"
        ).map { locate("src/main/res/$it") }
        val invalid = files.filter { file ->
            val nodes = parse(file).getElementsByTagName("string")
            val values = (0 until nodes.length).mapNotNull { index ->
                (nodes.item(index) as? Element)?.takeIf {
                    it.getAttribute("name") == "prayer_horizon"
                }?.textContent
            }
            values.isEmpty() || values.any { !it.contains("%1\$s") }
        }.map { it.parentFile.name }
        assertTrue(
            "prayer_horizon must contain the %1\$s placeholder in these string resources: $invalid",
            invalid.isEmpty()
        )
    }

    /** Returns the body between renderHeader's braces, ignoring braces in comments and strings. */
    private fun renderHeaderBody(source: String): String {
        val declaration = Regex("""\bfun\s+renderHeader\s*\([^{}]*\)\s*\{""").find(source)
            ?: throw AssertionError("MainActivity.kt has no renderHeader() function body")
        var index = declaration.range.last
        var depth = 1
        while (index < source.length) {
            when (source[index]) {
                '/' -> if (source.startsWith("//", index)) {
                    index = source.indexOf('\n', index + 2)
                    if (index < 0) break
                } else if (source.startsWith("/*", index)) {
                    val commentEnd = source.indexOf("*/", index + 2)
                    if (commentEnd < 0) throw AssertionError("MainActivity.kt has an unclosed block comment")
                    index = commentEnd + 2
                } else {
                    index++
                }
                '"' -> {
                    index++
                    if (index < source.length && source[index] == '"' && source.startsWith("\"\"\"", index - 1)) {
                        val stringEnd = source.indexOf("\"\"\"", index + 1)
                        if (stringEnd < 0) throw AssertionError("MainActivity.kt has an unclosed raw string")
                        index = stringEnd + 3
                    } else {
                        while (index < source.length) {
                            when (source[index++]) {
                                '\\' -> if (index < source.length) index++
                                '"' -> break
                                '\n' -> throw AssertionError("MainActivity.kt has an unclosed string literal")
                            }
                        }
                    }
                }
                '\'' -> {
                    index++
                    while (index < source.length) {
                        when (source[index++]) {
                            '\\' -> if (index < source.length) index++
                            '\'' -> break
                            '\n' -> throw AssertionError("MainActivity.kt has an unclosed character literal")
                        }
                    }
                }
                '{' -> {
                    depth++
                    index++
                }
                '}' -> {
                    depth--
                    index++
                    if (depth == 0) return source.substring(declaration.range.last + 1, index - 1)
                }
                else -> index++
            }
        }
        throw AssertionError("MainActivity.kt renderHeader() has no closing brace")
    }

    private fun parse(file: File): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://apache.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://apache.org/xml/features/external-parameter-entities", false) }
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        return factory.newDocumentBuilder().parse(file)
    }

    /** Same upward walk as the other source guards, covering the app/ and repository working directories. */
    private fun locate(suffix: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, suffix)
            if (direct.exists()) return direct
            val nested = File(dir, "app/$suffix")
            if (nested.exists()) return nested
            dir = dir.parentFile
        }
        throw AssertionError("Could not locate $suffix from ${File("").absolutePath}")
    }

    companion object {
        private const val ANDROID = "http://schemas.android.com/apk/res/android"
        private val BLOCK_SUFFIXES =
            listOf("center", "spread", "chips", "columns", "trio", "glass")
    }
}
