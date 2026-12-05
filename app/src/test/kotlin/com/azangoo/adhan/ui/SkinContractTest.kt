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
 * Why these checks have to be tests
 *
 * A missing theme item or drawable can crash while a screen is being inflated on a real phone, yet
 * neither the Kotlin compiler nor an ordinary build reports that the selected style is incomplete.
 * The same silent drift can leave a style unpickable or show its name in only one language. These
 * file-level checks cover the independent gates without Android classes, an emulator, or resources
 * loaded through R; the module's plain JUnit 4 runtime can parse XML with the JDK parser.
 */
class SkinContractTest {

    // G1: every appearance style supplies all custom theme attributes.
    @Test
    fun everyStyleDeclaresEveryAttribute() {
        val document = parse(locate("src/main/res/values/themes.xml"))
        val baseItems = styleItems(document, "Theme.Azangoo")
        val missingByStyle = LinkedHashMap<String, List<String>>()
        for (style in STYLES) {
            val name = themeName(style)
            val actual = styleItems(document, name).toMutableSet()
            if (style == "Glass") actual.addAll(baseItems)
            val missing = REQUIRED_ATTRIBUTES.filterNot { it in actual }
            if (missing.isNotEmpty()) missingByStyle[name] = missing
        }
        assertTrue("values/themes.xml styles are missing attributes: $missingByStyle", missingByStyle.isEmpty())
    }

    // G2: the night resource file declares the same three non-glass styles and complete attributes.
    @Test
    fun nightFileDeclaresTheSameNonGlassStyles() {
        val document = parse(locate("src/main/res/values-night/themes.xml"))
        val baseItems = styleItems(document, "Theme.Azangoo")
        val missingByStyle = LinkedHashMap<String, List<String>>()
        val requiredNightStyles = STYLES.filterNot { it == "Glass" }
        val missingStyles = ArrayList<String>()
        for (style in requiredNightStyles) {
            val name = themeName(style)
            val styleElement = findStyle(document, name)
            if (styleElement == null) {
                missingStyles.add(name)
                continue
            }
            val actual = itemNames(styleElement).toMutableSet()
            if (style == "Glass") actual.addAll(baseItems)
            val missing = REQUIRED_ATTRIBUTES.filterNot { it in actual }
            if (missing.isNotEmpty()) missingByStyle[name] = missing
        }
        val glass = findStyle(document, themeName("Glass"))
        if (glass != null) {
            val actual = itemNames(glass).toMutableSet().apply { addAll(baseItems) }
            val missing = REQUIRED_ATTRIBUTES.filterNot { it in actual }
            if (missing.isNotEmpty()) missingByStyle[themeName("Glass")] = missing
        }
        assertTrue("values-night/themes.xml is missing styles: $missingStyles; styles missing attributes: $missingByStyle",
            missingStyles.isEmpty() && missingByStyle.isEmpty() && requiredNightStyles.size == 6)
    }

    // G10: every selected style points to drawable resources that exist, including glass's legacy names.
    @Test
    fun everyStyleHasItsDrawables() {
        val drawableDir = File(resRoot(), "drawable")
        val missingByStyle = LinkedHashMap<String, List<String>>()
        for (style in listOf("celestial", "kashi", "glass", "ink")) {
            val names = if (style == "glass") {
                listOf("bg_row.xml", "bg_nav_bar.xml", "bg_nav_pill.xml", "bg_hero_glass.xml",
                    "bg_button_glass.xml", "bg_button_filled_glass.xml", "bg_card.xml")
            } else {
                listOf("bg_row_$style.xml", "bg_nav_bar_$style.xml", "bg_nav_pill_$style.xml",
                    "bg_button_$style.xml", "bg_button_filled_$style.xml", "bg_hero_$style.xml", "bg_card_$style.xml")
            }
            val missing = names.filterNot { File(drawableDir, it).isFile }
            if (missing.isNotEmpty()) missingByStyle[style] = missing
        }
        assertTrue("Drawable files missing by style: $missingByStyle", missingByStyle.isEmpty())
    }

    // G2: each pickable style has a corresponding light theme resource.
    @Test
    fun everyStyleNameIsPickableAndThemesExist() {
        val source = locate("src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt").readText()
        val line = source.lineSequence().firstOrNull { it.contains("val SKINS = listOf(") }
        assertTrue("SettingsStore.kt has no literal val SKINS = listOf(...) line", line != null)
        val declared = QUOTED.findAll(line!!).map { it.groupValues[1] }.toList()
        assertEquals("SettingsStore.SKINS must match the documented order", STYLE_KEYS, declared)

        val document = parse(locate("src/main/res/values/themes.xml"))
        val missing = STYLES.map(::themeName).filter { findStyle(document, it) == null }
        assertTrue("values/themes.xml is missing pickable theme style(s): $missing", missing.isEmpty())
    }

    // G7: every style label and picker heading is present in English and Persian resources.
    // The labels are listed in STYLE_KEYS order; the celestial skin's resource name is
    // style_nightsky rather than a plain style_celestial prefix.
    @Test
    fun everyStyleHasATranslatedLabelInBothLanguages() {
        val expected = STYLE_LABELS + listOf("section_style", "style_picker_hint")
        val files = listOf(
            "values/strings.xml" to locate("src/main/res/values/strings.xml"),
            "values-fa/strings.xml" to locate("src/main/res/values-fa/strings.xml")
        )
        val missingByFile = LinkedHashMap<String, List<String>>()
        for ((label, file) in files) {
            val actual = stringNames(parse(file))
            val missing = expected.filterNot { it in actual }
            if (missing.isNotEmpty()) missingByFile[label] = missing
        }
        assertTrue("Translation keys missing by file: $missingByFile", missingByFile.isEmpty())
    }

    private fun themeName(style: String): String = "Theme.Azangoo.Skin.$style"

    private fun styleItems(document: org.w3c.dom.Document, name: String): Set<String> {
        val style = findStyle(document, name)
        assertTrue("Theme style $name is not declared", style != null)
        return itemNames(style!!)
    }

    private fun findStyle(document: org.w3c.dom.Document, name: String): Element? {
        val styles = document.getElementsByTagName("style")
        for (index in 0 until styles.length) {
            val element = styles.item(index) as Element
            if (element.getAttribute("name") == name) return element
        }
        return null
    }

    private fun itemNames(style: Element): Set<String> {
        val items = style.getElementsByTagName("item")
        return (0 until items.length).map { (items.item(it) as Element).getAttribute("name") }.toSet()
    }

    private fun stringNames(document: org.w3c.dom.Document): Set<String> {
        val children = document.documentElement.childNodes
        return (0 until children.length).mapNotNull { index ->
            val node = children.item(index)
            if (node.nodeType != Node.ELEMENT_NODE) null
            else (node as Element).takeIf { it.tagName == "string" }?.getAttribute("name")
        }.toSet()
    }

    private fun parse(file: File): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance()
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        return factory.newDocumentBuilder().parse(file)
    }

    /** Follows StringParityTest's upward walk, supporting Gradle's app/ working directory. */
    private fun locate(suffix: String): File {
        val tried = ArrayList<String>()
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, suffix)
            tried.add(direct.path)
            if (direct.isFile) return direct
            val nested = File(dir, "app/$suffix")
            tried.add(nested.path)
            if (nested.isFile) return nested
            dir = dir.parentFile
        }
        throw AssertionError("Could not locate $suffix. Working directory is ${File("").absolutePath}; tried: ${tried.joinToString()}")
    }

    private fun resRoot(): File = locate("src/main/res/values/strings.xml").parentFile.parentFile

    companion object {
        private val STYLE_KEYS = listOf("emerald", "turquoise", "oled", "celestial", "kashi", "glass", "ink")
        private val STYLES = listOf("Emerald", "Turquoise", "Oled", "Celestial", "Kashi", "Glass", "Ink")
        private val STYLE_LABELS = listOf("style_emerald", "style_turquoise", "style_oled", "style_nightsky", "style_kashi", "style_glass", "style_ink")
        private val REQUIRED_ATTRIBUTES = listOf(
            "azSurface", "azSurfaceMuted", "azStrokeEdge", "azRowSelected", "azRowPressed", "azDivider",
            "azTextOnPrimary", "azTextOnDark", "azTextOnTeal", "azTextSecondaryGlass", "azOk", "azWarn",
            "azAdhanBg", "azAdhanAccent", "azAdhanInk", "azHeroTop", "azHeroMid", "azHeroBottom", "azCard", "azRow",
            "azHeroBackdrop", "azNavBg", "azNavPill", "azButton", "azButtonFilled", "azCardElevation",
            "azRowElevation", "azTextHeadline", "azTextCountdown", "azTitleTracking"
        )
        private val QUOTED = Regex("\"([^\"]+)\"")
    }
}
