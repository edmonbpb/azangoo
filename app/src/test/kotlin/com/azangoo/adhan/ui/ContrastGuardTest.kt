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
 * Two shipped defects were exactly this: one skin's calendar card stayed near-white under the
 * light night ink (measured 1.10 : 1) and another skin's button face stayed cream under the cream
 * night label (1.06 : 1). So every drawable the two theme columns hand to a layout is checked here. Its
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
                        " the defect that once measured 1.10 : 1 on a card and 1.06 : 1 on a button." +
                        " Use a ?attr/ reference or add drawable-night/$name.xml."
            }
        }

        val detail = problems.entries.joinToString("\n") { (where, reason) -> "  $where -> $reason" }
        assertTrue("Skin drawables do not follow the night column:\n$detail", problems.isEmpty())
    }

    /**
     * One colour name, two jobs, and the jobs pull in opposite directions: as a fill under light ink
     * the primary must be dark, as ink on the page it must be light. Glass spent one value on both,
     * so at night its countdown and nav labels were #0E6E63 on near-black glass - 2.68 : 1 measured
     * on the phone, against a 4.5 floor. The night column now has its own teal and the ink on a teal
     * fill flips dark to match, and the two halves break each other if either is reverted alone, so
     * both are asserted here, in both columns, for every skin.
     *
     * The page the ink half is measured on is the hero gradient's bottom for glass and the skin's
     * own <skin>_bg for the three lab skins, whose azHeroBottom is the dark bottom of the top hero
     * band, not the page.
     */
    @Test
    fun primaryAsInkAndPrimaryAsFillAreBothReadable() {
        val light = parse(locate("src/main/res/values/themes.xml"))
        val night = parse(locate("src/main/res/values-night/themes.xml"))
        val lightColours = colorValues(parse(locate("src/main/res/values/colors.xml")))
        val nightColours = colorValues(parse(locate("src/main/res/values-night/colors.xml")))

        for ((skin, styleName) in SKIN_STYLES) {
            for (nightColumn in listOf(false, true)) {
                val mode = if (nightColumn) "night" else "day"
                val attributes = columnAttributes(light, night, styleName, nightColumn)
                // Night wins on a name both files declare, exactly as the resource system resolves it.
                val colours = if (nightColumn) lightColours + nightColours else lightColours
                val primary = resolveColour("colorPrimary", attributes, colours)
                val onPrimary = resolveColour("azTextOnPrimary", attributes, colours)
                // The page the primary is read on: glass keeps the hero gradient's bottom, because
                // its hero bottom is the cream page; the three lab skins paint the page with their
                // own <skin>_bg, since their azHeroBottom is the dark bottom of the top hero band.
                val page = if (skin == "glass") resolveColour("azHeroBottom", attributes, colours)
                    else columnColour("${skin}_bg", colours)

                val inkContrast = contrast(onPrimary, primary)
                val pageContrast = contrast(primary, page)
                val where = "skin $skin, $mode column: colorPrimary $primary, azTextOnPrimary" +
                    " $onPrimary, page background $page"

                assertTrue(
                    "$where. Ink on the primary fill measures ${format(inkContrast)} : 1, below the" +
                        " 4.5 floor: the label standing on the teal band or the filled button is not" +
                        " readable. Darken azTextOnPrimary, or lighten colorPrimary and keep the two" +
                        " in step.",
                    inkContrast >= 4.5
                )
                assertTrue(
                    "$where. The primary read as ink on the page measures ${format(pageContrast)}" +
                        " : 1, below the 4.5 floor: the countdown, nav labels and section titles in" +
                        " this colour disappear into the backdrop - the defect that measured" +
                        " 2.68 : 1 on the glass skin at night. Give this column a colorPrimary that" +
                        " is light enough to be ink, and flip azTextOnPrimary to a dark value for" +
                        " the fill at the same time.",
                    pageContrast >= 4.5
                )
            }
        }
    }

    /**
     * The toolbar band is a fill under light ink, which is the opposite job from the accent used as
     * ink on the page. Night needs the two to move in opposite directions, so the band has its own
     * pair of attributes.
     *
     * The approved four-skin design no longer takes the band from colorPrimary: the band is the
     * hero gradient's top stop (ink paints it with its own surface), so the old gate "the band must
     * be the skin's own accent" described a palette that no longer exists. Two things still have
     * to hold, in both columns: the ink standing on the band must clear 4.5 : 1, and for the
     * skins that declare a band distinct from the page, the band must not dissolve into the
     * page behind it (the ink skin is deliberately flat: its band equals the page by design).
     * The page behind the band is the hero
     * gradient's bottom for glass and the skin's own <skin>_bg for the three lab skins, whose
     * azHeroBottom is the dark bottom of the top hero band, not the page. The layouts are checked
     * too, because a correct colour nobody reads changes nothing.
     */
    @Test
    fun everySkinGivesTheBandAReadableInk() {
        val light = parse(locate("src/main/res/values/themes.xml"))
        val night = parse(locate("src/main/res/values-night/themes.xml"))
        val lightColours = colorValues(parse(locate("src/main/res/values/colors.xml")))
        val nightColours = colorValues(parse(locate("src/main/res/values-night/colors.xml")))
        val problems = ArrayList<String>()

        for ((skin, styleName) in SKIN_STYLES) {
            // Glass owns a real theme style even though its drawables carry the un-suffixed names,
            // so the band is read from the style itself with the base underneath it. Reading the
            // base for glass would hide the very override this test exists to protect.
            val themeStyle = if (skin == "glass") GLASS_STYLE else styleName
            for (nightColumn in listOf(false, true)) {
                val mode = if (nightColumn) "night" else "day"
                val attributes = columnAttributes(light, night, themeStyle, nightColumn)
                // Night wins on a name both files declare, exactly as the resource system resolves it.
                val colours = if (nightColumn) lightColours + nightColours else lightColours
                val band = resolveColour("azToolbarBand", attributes, colours)
                val ink = resolveColour("azToolbarInk", attributes, colours)
                // The page field the band is drawn above: glass keeps the hero gradient's bottom,
                // the three lab skins paint the page with their own <skin>_bg.
                val page = if (skin == "glass") resolveColour("azHeroBottom", attributes, colours)
                    else columnColour("${skin}_bg", colours)
                val where = "skin $skin, $mode column: azToolbarBand $band, azToolbarInk $ink," +
                    " page background $page"

                // The ink design is flat editorial by intent: its band equals the page on purpose,
                // and its structure comes from rules and typography, not bands. So the distinctness
                // check applies only to the three skins that declare a band; for ink we keep only
                // the readability gate below.
                if (skin != "ink" && band == page) {
                    problems += "$where. The toolbar band is the page background itself, so it" +
                        " draws no strip at all and the toolbar merges into the page. Give the" +
                        " band a colour of its own."
                }
                val readable = contrast(ink, band)
                if (readable < 4.5) {
                    problems += "$where. The band's own ink measures ${format(readable)} : 1, below" +
                        " the 4.5 floor, so the toolbar title and the back label cannot be read."
                }
                if (skin == "glass" && nightColumn) {
                    val lum = luminance(band)
                    if (lum > BAND_LUMINANCE_CEILING) {
                        problems += "$where. The night glass band has relative luminance" +
                            " ${format(lum)}, above the ${format(BAND_LUMINANCE_CEILING)} ceiling." +
                            " Cream ink needs the band that dark to reach 4.5 : 1, and a lighter band" +
                            " reads as a glowing strip on the dark page."
                    }
                }
            }
        }

        for (layout in BAND_LAYOUTS) {
            val file = locate("src/main/res/layout/$layout")
            val text = file.readText()
            if ("?attr/azToolbarBand" !in text) {
                problems += "layout/$layout does not paint its toolbar band with ?attr/azToolbarBand," +
                    " so the attribute above changes nothing on that screen"
            }
            if ("?attr/azTextOnPrimary" in text) {
                problems += "layout/$layout still inks its toolbars with ?attr/azTextOnPrimary;" +
                    " the band's ink is a separate role and must come from ?attr/azToolbarInk"
            }
        }

        assertTrue(
            "Toolbar bands do not hold a readable ink of their own:\n" +
                problems.joinToString("\n") { "  $it" },
            problems.isEmpty()
        )
    }

    /**
     * The attributes one skin sees in one column, with the base style underneath: a skin that omits
     * an attribute inherits it exactly as the resource system would. Night wins over day within the
     * column it is read for, because that is the qualified resource that applies.
     */
    private fun columnAttributes(
        light: org.w3c.dom.Document,
        night: org.w3c.dom.Document,
        styleName: String,
        nightColumn: Boolean
    ): Map<String, String> {
        val values = LinkedHashMap<String, String>()
        for (style in listOf(BASE_STYLE, styleName)) {
            values.putAll(itemValues(light, style))
            if (nightColumn) values.putAll(itemValues(night, style))
        }
        return values
    }

    /**
     * Follows a theme reference to the literal sRGB it ends at: `?attr/x` is looked up again in the
     * same column, `@color/x` through the colour file of that column. Returns six hex digits.
     */
    private fun resolveColour(
        attribute: String,
        attributes: Map<String, String>,
        colours: Map<String, String>,
        seen: Set<String> = emptySet()
    ): String {
        check(attribute !in seen) { "${seen.joinToString(" -> ")} -> $attribute loops back on itself" }
        val value = attributes[attribute]
            ?: throw AssertionError("No $attribute in this column; cannot measure contrast without it")
        val hex = when {
            value.startsWith("?attr/") ->
                resolveColour(value.removePrefix("?attr/"), attributes, colours, seen + attribute)
            value.startsWith("?") ->
                resolveColour(value.removePrefix("?").removePrefix("attr/"), attributes, colours, seen + attribute)
            value.startsWith("@color/") || value.startsWith("@android:color/") -> {
                val name = value.substringAfter("color/")
                val literal = colours[name]
                    ?: throw AssertionError("$attribute points at $value, which this column's colour file does not declare")
                literal.removePrefix("#").takeLast(6).uppercase()
            }
            value.startsWith("#") ->
                value.removePrefix("#").takeLast(6)
            else -> throw AssertionError("$attribute points at $value, which is not a colour literal or reference")
        }
        return if (hex.length == 6) hex.uppercase() else throw AssertionError("$attribute resolves to $value, not #RRGGBB")
    }

    /**
     * Looks a bare colour name up in the column's merged colour-file values: day reads
     * values/colors.xml, night reads values-night/colors.xml over it, exactly as the resource
     * system resolves a @color/ reference for that column. Returns six hex digits.
     */
    private fun columnColour(name: String, colours: Map<String, String>): String {
        val value = colours[name]
            ?: throw AssertionError("$name is not declared in this column's colour files; cannot measure contrast without it")
        return value.removePrefix("#").takeLast(6).uppercase()
    }

    private fun colorValues(document: org.w3c.dom.Document): Map<String, String> {
        val children = document.documentElement.childNodes
        val values = LinkedHashMap<String, String>()
        for (index in 0 until children.length) {
            val node = children.item(index)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val element = node as Element
            if (element.tagName != "color") continue
            values[element.getAttribute("name")] = element.textContent.trim()
        }
        return values
    }

    /** WCAG 2.x relative luminance: linearise sRGB, then weight the channels. */
    private fun luminance(hex: String): Double {
        fun channel(offset: Int): Double {
            val srgb = hex.substring(offset, offset + 2).toInt(16) / 255.0
            return if (srgb <= 0.03928) srgb / 12.92 else Math.pow((srgb + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(0) + 0.7152 * channel(2) + 0.0722 * channel(4)
    }

    private fun contrast(first: String, second: String): Double {
        val a = luminance(first)
        val b = luminance(second)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    private fun format(value: Double): String = String.format(java.util.Locale.ROOT, "%.2f", value)

    /**
     * Follows a drawable's base face: the bottom-most full-size fill, i.e. the first
     * `<solid>`/gradient stop whose `<item>` carries neither a height nor an offset nor a gravity.
     * Those four attributes are how every decorative band in this skin set is marked, so skipping
     * them skips the bands. A drawable built only from offset plates (a card that lays every
     * layer on insets) has no full-size layer at all; its first fill is the one the text lands on, so that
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
        private const val GLASS_STYLE = "Theme.Azangoo.Skin.Glass"
        private val SKIN_STYLES = linkedMapOf(
            "celestial" to "Theme.Azangoo.Skin.Celestial",
            "kashi" to "Theme.Azangoo.Skin.Kashi",
            // Glass's card, row and nav drawables are the un-suffixed base files, so it maps to the
            // base style; its button and hero drawables keep the _glass names.
            "glass" to BASE_STYLE,
            "ink" to "Theme.Azangoo.Skin.Ink"
        )
        private val GUARDED_ATTRIBUTES = listOf(
            "azCard", "azButton", "azButtonFilled", "azRow", "azNavBg", "azNavPill", "azHeroBackdrop"
        )
        /**
         * The relative luminance above which a band reads as a glowing strip on the near-black page,
         * and above which cream ink can no longer reach 4.5 : 1 on it: (0.863 + 0.05) / 4.5 - 0.05.
         */
        private const val BAND_LUMINANCE_CEILING = 0.153
        private val BAND_LAYOUTS = listOf(
            "activity_about.xml",
            "activity_city_picker.xml",
            "activity_permission_health.xml",
            "activity_prayer_log.xml",
            "activity_qibla.xml",
            "activity_report.xml",
            "activity_settings.xml",
            "activity_theme_picker.xml",
            "activity_widget_picker.xml"
        )
        private val GRADIENT_STOPS = listOf("android:startColor", "android:centerColor", "android:endColor")
        private val DECORATIVE_ATTRIBUTES =
            listOf("android:height", "android:top", "android:bottom", "android:gravity")
    }
}
