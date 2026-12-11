package com.azangoo.adhan.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Guards the six header boxes against the failure the theme system is built to prevent.
 *
 * The header band sits on ?attr/azHeroTop, which is dark in six of the seven skins at day and in
 * all of them at night (only the ink skin's day is light), so its text must always be
 * ?attr/azToolbarInk, the ink that always opposes that surface. Two silent regressions are
 * guarded here: a line inked with a dark role such as ?attr/azTextSecondaryGlass (the dark slate
 * meant for bright cards, measured at 1.3-2.7:1 on the band, i.e. invisible in day mode), and a
 * bright ?attr/azCard surface painted inside the band, which erases the light ink the same way.
 * Neither is a compile error, so they are asserted here the way ContrastGuardTest guards
 * drawables.
 */
class HeaderBandLayoutTest {

    @Test
    fun headerBlocksExistAndStartHidden() {
        val nodes = parse(locateLayout()).getElementsByTagName("*")
        for (blockId in HEADER_BLOCKS) {
            val block = elementById(nodes, blockId)
                ?: throw AssertionError("include_header_band.xml has no element with id @+id/$blockId")
            val visibility = block.getAttributeNS(ANDROID, "visibility")
            assertTrue(
                "block $blockId must start hidden (android:visibility=\"gone\") so exactly one is " +
                    "shown at runtime; found visibility=$visibility",
                visibility == "gone"
            )
        }
    }

    @Test
    fun headerTextNeverUsesPrimaryInkOrALiteralColor() {
        val nodes = parse(locateLayout()).getElementsByTagName("*")
        withInHeaderBlocks(nodes) { element ->
            val id = element.getAttributeNS(ANDROID, "id")

            val color = element.getAttributeNS(ANDROID, "textColor")
            if (color.isNotBlank() && color != BAND_INK) {
                throw AssertionError(
                    "header view ${id.ifBlank { element.tagName }} inks itself with $color; it " +
                        "sits on the azHeroTop band, which is dark in 6 of 7 skins at day and in " +
                        "all of them at night, so every header line must use $BAND_INK. " +
                        "azTextSecondaryGlass is the dark-slate ink for bright cards and measures " +
                        "1.3-2.7:1 here, i.e. invisible in day mode."
                )
            }

            if (element.tagName == "TextView" && color == BAND_INK) {
                val alpha = element.getAttributeNS(ANDROID, "alpha")
                if (alpha.isNotBlank() && alpha.toDoubleOrNull() != 1.0) {
                    throw AssertionError(
                        "header text ${id.ifBlank { "TextView" }} is dimmed with android:alpha=$alpha; " +
                            "at 0.8 the glass and kashi skins fall to 3.78:1 and 4.07:1 on the " +
                            "bg_header_glass_panel (below 4.5:1). Keep text at full opacity and build " +
                            "hierarchy with text size instead."
                    )
                }
            }

            val background = element.getAttributeNS(ANDROID, "background")
            if (background == BRIGHT_CARD) {
                throw AssertionError(
                    "header view ${id.ifBlank { element.tagName }} sits on $background; that is " +
                        "a bright card surface and painting it under the azHeroTop band erases " +
                        "$BAND_INK text in day mode. Use a panel that follows the band, like " +
                        "@drawable/bg_header_glass_panel."
                )
            }
        }
    }

    @Test
    fun headerPanelIsTranslucentAndNotAnOpaqueItemAlpha() {
        val drawable = locateDrawable("bg_header_glass_panel.xml")
        // Strip XML comments first: the file's own header documents the forbidden
        // `<item android:alpha="...">` form, and only real markup may satisfy or break this guard.
        val xml = drawable.readText().replace(Regex("""<!--[\s\S]*?-->"""), "")
        if (Regex("""<item[^>]*android:alpha""").containsMatchIn(xml)) {
            throw AssertionError(
                "bg_header_glass_panel.xml uses android:alpha on a <item>; LayerDrawable ignores it, " +
                    "so the wash renders fully opaque and hides the azToolbarInk text. Use a " +
                    "translucent solid colour (e.g. #1A808080) instead."
            )
        }
        if (!Regex("android:color\\s*=\\s*\"#1A808080\"").containsMatchIn(xml)) {
            throw AssertionError(
                "bg_header_glass_panel.xml must include the translucent #1A808080 wash as a solid " +
                    "colour so the panel stays a visible but see-through surface over azHeroTop."
            )
        }
    }

    @Test
    fun headerFillLoopRendersEveryTextField() {
        val source = locateRelative("app/src/main/kotlin/com/azangoo/adhan/ui/HeaderTextBuilder.kt").readText()
        val fill = bracedBody(
            source,
            Regex("""\bfun\s+fill\s*\([^{}]*\)\s*\{""").find(source)
                ?: throw AssertionError("HeaderTextBuilder.kt has no fill() function body")
        )
        val loop = bracedBody(
            fill,
            Regex("""for\s*\(\s*t\s+in\s+texts\s*\(\s*binding\s*\)\s*\)\s*\{""").find(fill)
                ?: throw AssertionError(
                    "HeaderTextBuilder.fill() must write every header block through one " +
                        "`for (t in texts(binding)) { ... }` loop"
                )
        )
        for (field in HEADER_TEXT_FIELDS) {
            assertTrue(
                "fill's `for (t in texts(binding))` loop must assign t.$field.text, " +
                    "otherwise that header line stays empty in every block",
                Regex("""t\s*\.\s*$field\s*\.\s*text\s*=""").containsMatchIn(loop)
            )
        }
    }

    /**
     * Returns the body between the braces of [declaration], skipping `//` line comments and string
     * literals so a brace inside either does not unbalance the count.
     */
    private fun bracedBody(source: String, declaration: MatchResult): String {
        var index = declaration.range.last + 1
        var depth = 1
        while (index < source.length) {
            when (source[index]) {
                '/' -> if (source.startsWith("//", index)) {
                    index = source.indexOf('\n', index + 2)
                    if (index < 0) break
                } else {
                    index++
                }
                '"' -> {
                    index++
                    while (index < source.length) {
                        when (source[index++]) {
                            '\\' -> if (index < source.length) index++
                            '"' -> break
                            else -> Unit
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
        throw AssertionError("the body declared at ${declaration.range.first} has no closing brace")
    }

    /** Runs [check] on every element that lives under one of the six header blocks. */
    private fun withInHeaderBlocks(nodes: NodeList, check: (Element) -> Unit) {
        val roots = HEADER_BLOCKS.mapNotNull { elementById(nodes, it) }
        val descendants = mutableSetOf<Element>()
        for (root in roots) collectDescendants(root, descendants)
        for (element in descendants) check(element)
    }

    private fun collectDescendants(element: Element, out: MutableSet<Element>) {
        val children = element.childNodes
        for (index in 0 until children.length) {
            val child = children.item(index) as? Element ?: continue
            out.add(child)
            collectDescendants(child, out)
        }
    }

    private fun elementById(nodes: NodeList, id: String): Element? {
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as? Element ?: continue
            val value = element.getAttributeNS(ANDROID, "id")
            if (value == "@+id/$id" || value == "@id/$id") return element
        }
        return null
    }

    private fun parse(file: File): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        return factory.newDocumentBuilder().parse(file)
    }

    private fun locateLayout(): File = locateRelative("app/src/main/res/layout/include_header_band.xml")

    private fun locateDrawable(name: String): File =
        locateRelative("app/src/main/res/drawable/$name").takeIf { it.isFile }
            ?: throw AssertionError(
                "could not find app/src/main/res/drawable/$name from ${File("").absolutePath}"
            )

    private fun locateRelative(relative: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, relative)
            if (direct.isFile) return direct
            dir = dir.parentFile
        }
        return File(relative.substringAfter("app/", relative))
    }

    private companion object {
        private const val ANDROID = "http://schemas.android.com/apk/res/android"
        private const val BAND_INK = "?attr/azToolbarInk"
        private const val BRIGHT_CARD = "?attr/azCard"
        private val HEADER_BLOCKS = listOf(
            "header_center", "header_spread", "header_chips",
            "header_columns", "header_trio", "header_glass"
        )
        private val HEADER_TEXT_FIELDS = listOf(
            "clock", "jalali", "hijri", "gregorian", "occasion", "method"
        )
    }
}
