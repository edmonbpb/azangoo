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
 */
class LocationHeaderTest {

    @Test
    fun mainLayoutExposesLocationLabel() {
        val document = parse(locate("src/main/res/layout/activity_main.xml"))
        val nodes = document.getElementsByTagName("*")
        val location = (0 until nodes.length)
            .mapNotNull { nodes.item(it) as? Element }
            .firstOrNull { it.getAttributeNS(ANDROID, "id") == "@+id/text_location" }
            ?: throw AssertionError(
                "activity_main.xml has no @+id/text_location view, so the location name cannot be shown"
            )
        val clock = (0 until nodes.length)
            .mapNotNull { nodes.item(it) as? Element }
            .firstOrNull { it.getAttributeNS(ANDROID, "id") == "@+id/text_clock" }
            ?: throw AssertionError("activity_main.xml has no @+id/text_clock view")

        assertTrue(
            "text_location must be a TextView so it can show the location name",
            location.tagName == "TextView"
        )
        assertTrue(
            "text_location and text_clock must have the same parent Element",
            location.parentNode is Element && location.parentNode === clock.parentNode
        )
        val locationParent = location.parentNode as Element
        val siblings = (0 until locationParent.childNodes.length)
            .mapNotNull { locationParent.childNodes.item(it) as? Element }
        assertTrue(
            "text_location must appear before text_clock in their parent's child order",
            siblings.indexOf(location) >= 0 && siblings.indexOf(location) < siblings.indexOf(clock)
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
            "text_location must be inside header_band so it appears with the other header text",
            insideHeaderBand
        )

        val expectedAttributes = mapOf(
            "layout_width" to "wrap_content",
            "layout_height" to "wrap_content",
            "importantForAccessibility" to "yes",
            "textColor" to "?attr/azToolbarInk",
            "textSize" to "@dimen/text_caption"
        )
        val incorrectAttributes = expectedAttributes.filter { (name, expected) ->
            location.getAttributeNS(ANDROID, name) != expected
        }
        assertTrue(
            "text_location must use the required header layout and text attributes; " +
                "incorrect values: $incorrectAttributes",
            incorrectAttributes.isEmpty()
        )
    }

    @Test
    fun mainActivityUsesHorizonLabelAndSharedLocationPolicy() {
        val source = locate("src/main/kotlin/com/azangoo/adhan/ui/MainActivity.kt").readText()
        val header = renderHeaderBody(source)
        val assignment = Regex(
            """(?m)^[ \t]*binding\s*\.\s*textLocation\s*\.\s*text\s*=\s*getString\s*\(\s*""" +
                """R\s*\.\s*string\s*\.\s*prayer_horizon\s*,\s*""" +
                """schedule\s*\.\s*positionLabel\s*\(\s*this\s*\)\s*\)[ \t]*;?[ \t]*$"""
        )
        assertTrue(
            "MainActivity.kt renderHeader() must assign getString(R.string.prayer_horizon, " +
                "schedule.positionLabel(this)) directly to binding.textLocation.text with a statement end",
            assignment.containsMatchIn(header)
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
    }
}
