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
 * The header band sits on ?attr/azHeroTop, which is dark in every skin and both columns, so its
 * text must always be light ink. A view that inks itself with android:textColorPrimary or with a
 * literal #RRGGBB turns dark in a light theme at day, and its text vanishes into the dark band.
 * Both failure modes are silent — no compile error — so they are asserted here the same way
 * ContrastGuardTest guards drawables.
 */
class HeaderBandLayoutTest {

    @Test
    fun headerBlocksExistAndStartHidden() {
        val nodes = parse(locateLayout()).getElementsByTagName("*")
        for (blockId in HEADER_BLOCKS) {
            val block = elementById(nodes, blockId)
                ?: throw AssertionError("activity_main.xml has no element with id @+id/$blockId")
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
            val color = element.getAttributeNS(ANDROID, "textColor")
            if (color.isBlank()) return@withInHeaderBlocks
            val id = element.getAttributeNS(ANDROID, "id")
            if (color == "?android:attr/textColorPrimary" || color == "?attr/textColorPrimary") {
                throw AssertionError("header view $id inks a dark text role; it sits on the dark " +
                    "azHeroTop so must use light ink like ?attr/azToolbarInk")
            }
            if (color.startsWith("#")) {
                throw AssertionError("header view $id uses a literal colour $color; use a ?attr/ " +
                    "reference or a @color/ name with a night twin")
            }
        }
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

    private fun locateLayout(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, "app/src/main/res/layout/activity_main.xml")
            if (direct.isFile) return direct
            dir = dir.parentFile
        }
        return File("src/main/res/layout/activity_main.xml")
    }

    private companion object {
        private const val ANDROID = "http://schemas.android.com/apk/res/android"
        private val HEADER_BLOCKS = listOf(
            "header_center", "header_spread", "header_chips",
            "header_columns", "header_trio", "header_glass"
        )
    }
}
