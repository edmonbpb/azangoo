package com.azangoo.adhan.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The accordion header: a down chevron that is its own collapse target, and a body the user can close
 * even while a search is running.
 *
 * All of it is silent when it breaks: a chevron hidden behind the body, a tap that lands on the header
 * instead of the icon, or a collapse that quietly writes into the saved open set - none throws, and the
 * screen just behaves wrong. This file reads the layout, the controller and both string tables and
 * fails on the shape instead.
 */
class SettingsAccordionSourceTest {

    @Test
    fun chevron_starts_hidden_and_points_down() {
        val file = locate("src/main/res/layout/item_section.xml")
        if (!file.isFile) fail("could not find item_section.xml from ${File("").absolutePath}")
        val document = parse(file)

        val chevron = elementById(document, "section_chevron")
        assertTrue(
            "item_section.xml section_chevron is a ${chevron.tagName}, not an ImageView, so it cannot carry the icon",
            chevron.tagName == "ImageView"
        )
        assertTrue(
            "item_section.xml section_chevron does not start gone; the theme and widget pickers inflate " +
                "this layout without a controller and would draw a chevron that toggles nothing",
            chevron.getAttributeNS(ANDROID, "visibility") == "gone"
        )
        assertTrue(
            "item_section.xml section_chevron uses ${chevron.getAttributeNS(ANDROID, "src")} instead of " +
                "@drawable/ic_chevron_down; the side-pointing icon needs a rotation the controller no longer does",
            chevron.getAttributeNS(ANDROID, "src") == "@drawable/ic_chevron_down"
        )
        assertTrue(
            "item_section.xml section_chevron is ${chevron.getAttributeNS(ANDROID, "layout_width")} wide, " +
                "under the 40dp box the header gives a tap target",
            chevron.getAttributeNS(ANDROID, "layout_width") == "40dp" &&
                chevron.getAttributeNS(ANDROID, "layout_height") == "40dp"
        )

        val icon = locate("src/main/res/drawable/ic_chevron_down.xml")
        if (!icon.isFile) fail("could not find drawable/ic_chevron_down.xml from ${File("").absolutePath}")
    }

    @Test
    fun controller_closes_a_category_during_search_without_touching_the_open_set() {
        val file = locate(CONTROLLER)
        if (!file.isFile) fail("could not find $CONTROLLER from ${File("").absolutePath}")
        val source = file.readText()

        assertTrue(
            "SettingsPanelController.kt does not declare collapsedWhileSearching, so a header tap during a " +
                "search has nowhere to be remembered and every matching body stays open",
            source.contains("private val collapsedWhileSearching")
        )
        assertTrue(
            "SettingsPanelController.kt does not declare closeTopOpenCategory(), so the back button cannot " +
                "close the open section before it leaves the screen",
            source.contains("fun closeTopOpenCategory(")
        )
        assertTrue(
            "SettingsPanelController.kt does not give the chevron its own setOnClickListener, so the icon is " +
                "decoration and the tap target the header promises does nothing",
            source.contains("chevron.setOnClickListener { onHeaderClick(")
        )

        val chevronBlock = source
            .substringAfter("R.id.section_chevron", "")
            .substringBefore("val body = LinearLayout")
        if (chevronBlock.isEmpty()) fail("SettingsPanelController.kt no longer binds section_chevron before the body")
        assertTrue(
            "SettingsPanelController.kt does not label the chevron from R.string.settings_collapse_section, so " +
                "TalkBack announces an unlabelled button",
            chevronBlock.contains("R.string.settings_collapse_section")
        )

        assertFalse(
            "SettingsPanelController.kt still assigns rotation = , so the down chevron is turned a second time " +
                "and the open state reads as closed",
            source.contains("rotation =")
        )
    }

    @Test
    fun collapse_string_exists_in_both_locales() {
        val english = locate("src/main/res/values/strings.xml")
        val persian = locate("src/main/res/values-fa/strings.xml")
        if (!english.isFile || !persian.isFile) {
            fail("could not find values/strings.xml or values-fa/strings.xml from ${File("").absolutePath}")
        }

        val missing = listOf(english, persian).filterNot { "settings_collapse_section" in stringNames(it) }
        assertTrue(
            "settings_collapse_section is missing from: " + missing.joinToString(", ") { it.parentFile.name } +
                "; the chevron's contentDescription then falls back to another language",
            missing.isEmpty()
        )

        val bytes = persian.readBytes()
        val startsWithDeclaration = bytes.size >= 3 &&
            bytes[0] == '<'.code.toByte() && bytes[1] == '?'.code.toByte() && bytes[2] == 'x'.code.toByte()
        assertTrue(
            "values-fa/strings.xml no longer starts with \"<?x\": a UTF-8 BOM in front of the XML declaration " +
                "is read by AAPT as part of the file",
            startsWithDeclaration
        )
    }

    @Test
    fun non_search_header_tap_keeps_only_one_section_open() {
        val file = locate(CONTROLLER)
        if (!file.isFile) fail("could not find $CONTROLLER from ${File("").absolutePath}")
        val source = file.readText()

        val nonSearchBranch = source
            .substringAfter("SettingsSearch.normalize(searchQuery).isNotEmpty()", "")
            .substringBefore("private fun keepOnlyLastOpen", "")
        if (nonSearchBranch.isEmpty()) {
            fail("onHeaderClick no longer has a non-search branch after the query check")
        }

        assertTrue(
            "the normal (no query) branch of onHeaderClick no longer empties the open set before " +
                "adding, so opening a second section keeps the first one painted open",
            nonSearchBranch.contains("expanded.clear()") &&
                nonSearchBranch.indexOf("expanded.clear()") < nonSearchBranch.indexOf("expanded.add(")
        )
        assertTrue(
            "the normal branch of onHeaderClick no longer walks every header, so the section that " +
                "was open before does not close and its chevron stays up",
            nonSearchBranch.contains("for (header in headers)") &&
                nonSearchBranch.contains("header.body.visibility") &&
                nonSearchBranch.contains("header.chevron.visibility")
        )
        assertTrue(
            "SettingsPanelController.kt does not declare keepOnlyLastOpen(), so a saved bundle or a " +
                "search clear holding several ids cannot collapse back to one open section",
            source.contains("private fun keepOnlyLastOpen()")
        )
        assertTrue(
            "restoreSearchState() does not call keepOnlyLastOpen() right after filling the open set, " +
                "so a saved bundle from an older build can reopen more than one section",
            source.substringAfter("expanded.addAll(", "")
                .substringBefore("private fun resumeLocationFixIfNeeded", "")
                .contains("keepOnlyLastOpen()")
        )
        assertTrue(
            "applyFilter() does not call keepOnlyLastOpen() in its blank branch, so clearing a " +
                "search can leave several sections open",
            source.substringAfter("if (SettingsSearch.normalize(searchQuery).isEmpty()) {")
                .substringBefore("private fun onHeaderClick", "")
                .contains("keepOnlyLastOpen()")
        )
    }

    // ---- reading files --------------------------------------------------------------------------

    private fun stringNames(file: File): Set<String> {
        val nodes = parse(file).getElementsByTagName("string")
        val names = HashSet<String>()
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as? Element ?: continue
            names.add(element.getAttribute("name"))
        }
        return names
    }

    private fun elementById(document: org.w3c.dom.Document, id: String): Element {
        val all = document.getElementsByTagName("*")
        for (index in 0 until all.length) {
            val element = all.item(index) as? Element ?: continue
            if (element.getAttributeNS(ANDROID, "id") == "@+id/$id") return element
        }
        throw AssertionError("item_section.xml has no @+id/$id view")
    }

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

    /** Same upward walk as the other source guards, covering the repository root and the app/ directory. */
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

    private companion object {
        private const val ANDROID = "http://schemas.android.com/apk/res/android"
        private const val CONTROLLER = "src/main/kotlin/com/azangoo/adhan/ui/SettingsPanelController.kt"
    }
}
