package com.azangoo.adhan.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Why this has to be a test and not a checklist
 *
 * A drawable whose fill is a literal `#AARRGGBB` cannot follow the night column: the theme swaps to
 * values-night, the text standing on that fill turns light, and the fill stays exactly as bright as
 * it was in daylight. Nothing fails to compile and nothing crashes - the screen just becomes
 * unreadable.
 *
 * Two shipped defects were exactly this: the minimal calendar card stayed near-white under the
 * light night ink (measured 1.10 : 1) and the skeuo button face stayed cream under the cream night
 * label (1.06 : 1). So every drawable the two theme columns hand to a layout is checked here. Its
 * base face - the bottom-most full-size fill - must either be a theme reference or have a
 * night-qualified twin, because only then can it follow the column the way the text does.
 */
class ContrastGuardTest {

    @Test
    fun everyThemedDrawableBaseFaceFollowsTheNightColumn() {
        val light = parse(locate("src/main/res/values/themes.xml"))
        val night = parse(locate("src/main/res/values-night/themes.xml"))
        val drawableDir = File(resRoot(), "drawable")
        val nightDir = File(resRoot(), "drawable-night")
        val nightColors = colorNames(parse(locate("src/main/res/values-night/colors.xml")))
        val problems = LinkedHashMap<String, String>()

        for ((skin, styleName) in SKIN_STYLES) {
            for ((attribute, value) in declarations(light, night, styleName)) {
                if (attribute !in GUARDED_ATTRIBUTES) continue
                if (!value.startsWith("@drawable/")) {
                    problems["$skin/$attribute"] = "$attribute points at $value, not at a drawable"
                    continue
                }
                val name = value.removePrefix("@drawable/")
                val lightFile = File(drawableDir, "$name.xml")
                if (!lightFile.isFile) {
                    problems["$skin/$attribute"] = "drawable/$name.xml does not exist"
                    continue
                }
                val face = baseFace(lightFile)
                if (face == null) {
                    problems["$skin/$attribute"] =
                        "drawable/$name.xml has no fill at all, so nothing is painted under the text"
                    continue
                }
                if (followsTheNightColumn(face, name, nightDir, nightColors)) continue
                problems["$skin/$attribute"] =
                    "skin $skin uses drawable/$name.xml, whose base face is the literal" +
                        " ${face.value} (from <${face.from}>) and there is no drawable-night/$name.xml." +
                        " A literal fill cannot follow values-night, so at night it stays as bright as" +
                        " daylight while the text on it turns light, and the text becomes unreadable -" +
                        " the defect that measured 1.10 : 1 on the minimal card and 1.06 : 1 on the" +
                        " skeuo button. Use a ?attr/ reference or add drawable-night/$name.xml."
            }
        }

        val detail = problems.entries.joinToString("\n") { (where, reason) -> "  $where -> $reason" }
        assertTrue("Skin drawables do not follow the night column:\n$detail", problems.isEmpty())
    }

    /**
     * Follows a drawable's base face: the bottom-most full-size fill, i.e. the first
     * `<solid>`/gradient stop whose `<item>` carries neither a height nor an offset nor a gravity.
     * Those four attributes are how every decorative band in this skin set is marked, so skipping
     * them skips the bands. A drawable built only from offset plates (neumo's card lays every layer
     * on insets) has no full-size layer at all; its first fill is the one the text lands on, so that
     * is used instead of treating the shape as unchecked.
     */
    private fun baseFace(file: File): Face? {
        val fullSize = ArrayList<Face>()
        val anyFill = ArrayList<Face>()
        collectFaces(parse(file).documentElement, emptyList(), fullSize, anyFill)
        return fullSize.firstOrNull() ?: anyFill.firstOrNull()
    }

    private fun collectFaces(
        element: Element,
        items: List<Element>,
        fullSize: MutableList<Face>,
        anyFill: MutableList<Face>
    ) {
        val enclosing = if (element.tagName == "item") items + element else items
        val decorative = enclosing.any { it.isDecorative() }
        val found = when (element.tagName) {
            "solid" -> listOfNotNull(element.value("android:color")?.let { Face(it, "solid") })
            "gradient" -> GRADIENT_STOPS.mapNotNull { attribute ->
                element.value(attribute)?.let { Face(it, attribute.removePrefix("android:")) }
            }
            else -> emptyList()
        }
        anyFill.addAll(found)
        if (!decorative) fullSize.addAll(found)
        val children = element.childNodes
        for (index in 0 until children.length) {
            val node = children.item(index)
            if (node.nodeType == Node.ELEMENT_NODE) collectFaces(node as Element, enclosing, fullSize, anyFill)
        }
    }

    // A night twin swaps the whole file, so it does not matter what the day face is written as.
    // Without one, a ?attr/ reference still changes with the column, and so does a colour reference
    // whose name the night colours redeclare. Anything else - a literal, or a @drawable with no
    // twin - keeps its daylight brightness at night.
    private fun followsTheNightColumn(face: Face, name: String, nightDir: File, nightColors: Set<String>): Boolean {
        if (File(nightDir, "$name.xml").isFile) return true
        if (face.value.startsWith("?")) return true
        if (!face.value.startsWith("@")) return false
        if (face.value.startsWith("@color/")) return face.value.removePrefix("@color/") in nightColors
        // @android:... and the remaining platform references resolve per configuration themselves.
        return !face.value.startsWith("@drawable/")
    }

    /**
     * The drawables one skin picks, night winning over day, with the base style underneath: glass
     * names most of its drawables on Theme.Azangoo, so a skin that omits one inherits it exactly as
     * the resource system would.
     */
    private fun declarations(
        light: org.w3c.dom.Document,
        night: org.w3c.dom.Document,
        styleName: String
    ): Map<String, String> {
        val values = LinkedHashMap<String, String>()
        values.putAll(itemValues(light, BASE_STYLE))
        values.putAll(itemValues(night, BASE_STYLE))
        values.putAll(itemValues(light, styleName))
        values.putAll(itemValues(night, styleName))
        return values
    }

    private fun Element.isDecorative(): Boolean = DECORATIVE_ATTRIBUTES.any { hasAttribute(it) }

    private fun Element.value(attribute: String): String? =
        getAttribute(attribute).takeIf { it.isNotBlank() }

    private fun itemValues(document: org.w3c.dom.Document, styleName: String): Map<String, String> {
        val style = findStyle(document, styleName) ?: return emptyMap()
        val items = style.getElementsByTagName("item")
        val values = LinkedHashMap<String, String>()
        for (index in 0 until items.length) {
            val item = items.item(index) as Element
            values[item.getAttribute("name")] = item.textContent.trim()
        }
        return values
    }

    private fun findStyle(document: org.w3c.dom.Document, name: String): Element? {
        val styles = document.getElementsByTagName("style")
        for (index in 0 until styles.length) {
            val element = styles.item(index) as Element
            if (element.getAttribute("name") == name) return element
        }
        return null
    }

    private fun colorNames(document: org.w3c.dom.Document): Set<String> {
        val children = document.documentElement.childNodes
        return (0 until children.length).mapNotNull { index ->
            val node = children.item(index)
            if (node.nodeType != Node.ELEMENT_NODE) null
            else (node as Element).takeIf { it.tagName == "color" }?.getAttribute("name")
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

    /** Follows SkinContractTest's upward walk, supporting Gradle's app/ working directory. */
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

    private fun resRoot(): File {
        val values = locate("src/main/res/values/strings.xml")
        return requireNotNull(requireNotNull(values.parentFile).parentFile)
    }

    private data class Face(val value: String, val from: String)

    companion object {
        private const val BASE_STYLE = "Theme.Azangoo"
        private val SKIN_STYLES = linkedMapOf(
            "skeuo" to "Theme.Azangoo.Skin.Skeuo",
            // Glass takes its names from the base style, so it uses the un-suffixed files.
            "glass" to BASE_STYLE,
            "neumo" to "Theme.Azangoo.Skin.Neumo",
            "clay" to "Theme.Azangoo.Skin.Clay",
            "minimal" to "Theme.Azangoo.Skin.Minimal",
            "maximal" to "Theme.Azangoo.Skin.Maximal",
            "brutal" to "Theme.Azangoo.Skin.Brutal",
            "liquid" to "Theme.Azangoo.Skin.Liquid"
        )
        private val GUARDED_ATTRIBUTES = listOf(
            "azCard", "azButton", "azButtonFilled", "azRow", "azNavBg", "azNavPill", "azHeroBackdrop"
        )
        private val GRADIENT_STOPS = listOf("android:startColor", "android:centerColor", "android:endColor")
        private val DECORATIVE_ATTRIBUTES =
            listOf("android:height", "android:top", "android:bottom", "android:gravity")
    }
}
