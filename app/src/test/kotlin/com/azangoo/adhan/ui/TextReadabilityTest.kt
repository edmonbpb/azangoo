package com.azangoo.adhan.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Why this is a test and not a checklist
 *
 * A `TextView` with no `android:textColor` does not pick up the theme's `textColorPrimary` on this
 * AppCompat/API-29 combination; it keeps the widget's own near-black default. Measured on a phone:
 * title 1.46:1 next to a value that already carried an explicit colour at 8.03:1, in the same row.
 * Nothing warns about it - the screen builds, the text is simply unreadable in six of the eight
 * palettes.
 *
 * So the gate is: every text view in every layout names its own colour. Adding a new row without a
 * colour now fails here instead of waiting for someone to notice on a phone.
 */
class TextReadabilityTest {

    // The whole point: no text view may rely on the widget default.
    @Test
    fun everyTextViewNamesItsOwnColour() {
        val offenders = LinkedHashMap<String, List<String>>()
        for (file in layoutFiles()) {
            val document = parse(file)
            val nodes = document.getElementsByTagName("*")
            val unnamed = ArrayList<String>()
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as? Element ?: continue
                if (!element.tagName.endsWith("TextView")) continue
                // A colour may come from a style instead of the tag; that is still a named colour,
                // so only a view with neither is a defect.
                if (element.hasAttributeNS(ANDROID, "textColor")) continue
                if (element.hasAttribute("style")) continue
                val id = element.getAttributeNS(ANDROID, "id")
                unnamed.add(if (id.isEmpty()) "<${element.tagName} without id>" else id)
            }
            if (unnamed.isNotEmpty()) offenders[file.name] = unnamed
        }
        assertTrue(
            "Text views that would render in the widget's default ink (unreadable on dark palettes): $offenders",
            offenders.isEmpty()
        )
    }

    // Five Persian families are shipped locally; a key in FONT_FAMILIES without a file is a crash
    // at the moment the user picks it, which no compiler check catches.
    @Test
    fun everyPickableFontHasItsFile() {
        val source = locate("src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt").readText()
        val declared = Regex("val FONT_FAMILIES = listOf\\(([^)]*)\\)")
            .find(source)?.groupValues?.get(1)
            ?.split(",")?.map { it.trim().trim('"') }?.filter { it.isNotEmpty() && it != "default" }
        assertTrue("FONT_FAMILIES is not declared in SettingsStore", declared != null)
        val fonts = locate("src/main/res/font")
        for (name in declared!!) {
            val file = File(fonts, "$name.ttf")
            assertTrue("FONT_FAMILIES lists '$name' but res/font/${name}.ttf does not exist", file.isFile)
        }
        assertEquals("expected five bundled families besides the device default", 5, declared.size)
    }

    // The style that applies a family must exist for every family, or the pick silently does nothing.
    @Test
    fun everyFontFamilyHasAnOverrideStyle() {
        val source = locate("src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt").readText()
        val families = Regex("val FONT_FAMILIES = listOf\\(([^)]*)\\)")
            .find(source)?.groupValues?.get(1)
            ?.split(",")?.map { it.trim().trim('"') }?.filter { it.isNotEmpty() && it != "default" }
            ?: emptyList()
        val themes = parse(locate("src/main/res/values/themes.xml"))
        val styles = themes.getElementsByTagName("style")
        val declared = HashSet<String>()
        for (index in 0 until styles.length) {
            val element = styles.item(index) as? Element ?: continue
            declared.add(element.getAttribute("name"))
        }
        val missing = families.filter { styleNameFor(it) !in declared }
        assertTrue("font override styles missing from values/themes.xml: $missing", missing.isEmpty())
    }

    private fun styleNameFor(family: String): String = "Theme.Azangoo.Font.${family.replaceFirstChar { it.uppercase() }}"

    private fun layoutFiles(): List<File> =
        (locate("src/main/res/layout").listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".xml") }
            .sortedBy { it.name }

    private fun parse(file: File): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        return factory.newDocumentBuilder().parse(file)
    }

    /** Same upward walk as SkinContractTest, so either Gradle working directory resolves. */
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
