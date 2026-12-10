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
 * The settings screen is one painted list, searched in place.
 *
 * Its failure modes are silent: a rebuilt list steals the keyboard mid-word, a filter that calls
 * `build()` scrolls a switch change back to the top, a category that is not rendered disappears from
 * the screen with no error, and a search string missing from one locale leaves a Persian field with
 * an English hint. None of that throws, so this file reads the layout, the controller and both
 * string tables and fails on the shape instead.
 */
class SettingsPanelStructureTest {

    @Test
    fun settings_search_bar_exists_with_clear_and_empty_state() {
        val file = locate("src/main/res/layout/include_settings_content.xml")
        if (!file.isFile) fail("could not find include_settings_content.xml from ${File("").absolutePath}")
        val document = parse(file)

        val required = listOf(
            "settings_search",
            "settings_search_clear",
            "settings_scroll",
            "settings_container",
            "settings_empty",
            "settings_empty_clear"
        )
        val missing = required.filterNot { it in declaredIds(document) }
        if (missing.isNotEmpty()) {
            fail(
                "include_settings_content.xml is missing the search bar or its empty state: " +
                    missing.joinToString(", ") + "; the controller binds these ids by name"
            )
        }

        val field = elementById(document, "settings_search")
        assertTrue(
            "include_settings_content.xml settings_search is a ${field.tagName}, not an EditText, so the user cannot type a query",
            field.tagName == "EditText"
        )
        assertTrue(
            "include_settings_content.xml settings_search has no inputType, so the keyboard opens without a text layout",
            field.hasAttributeNS(ANDROID, "inputType")
        )
        assertTrue(
            "include_settings_content.xml settings_search allows more than one line, so the search bar would grow while typing",
            field.getAttributeNS(ANDROID, "maxLines") == "1"
        )

        val empty = elementById(document, "settings_empty")
        assertTrue(
            "include_settings_content.xml settings_empty does not start gone, so an empty-state panel would cover the list before any query",
            empty.getAttributeNS(ANDROID, "visibility") == "gone"
        )
    }

    @Test
    fun controller_renders_every_category_once() {
        val file = locate(CONTROLLER)
        if (!file.isFile) fail("could not find $CONTROLLER from ${File("").absolutePath}")
        val source = file.readText()

        val wrong = ArrayList<String>()
        for (name in CATEGORY_NAMES) {
            val calls = Regex("category\\(\\s*SettingsCategory\\.${Regex.escape(name)}\\s*\\)")
                .findAll(source)
                .count()
            if (calls != 1) wrong += "$name=$calls"
        }
        assertTrue(
            "SettingsPanelController.kt must call category(SettingsCategory.<NAME>) exactly once per " +
                "category; zero drops the section, two draws it twice: ${wrong.joinToString(", ")}",
            wrong.isEmpty()
        )
    }

    @Test
    fun controller_filters_instead_of_rebuilding() {
        val file = locate(CONTROLLER)
        if (!file.isFile) fail("could not find $CONTROLLER from ${File("").absolutePath}")
        val source = file.readText()

        val watcher = source
            .substringAfter("addTextChangedListener", "")
            .substringBefore("binding.settingsSearchClear.setOnClickListener")
        if (watcher.isEmpty()) {
            fail("SettingsPanelController.kt no longer installs a TextWatcher between addTextChangedListener and the clear button")
        }
        assertFalse(
            "SettingsPanelController.kt calls build() from its TextWatcher, so every keystroke rebuilds " +
                "the list and drops the caret, the keyboard and the scroll position",
            watcher.contains("build()")
        )
        assertTrue(
            "SettingsPanelController.kt does not route the typed query through SettingsSearch.matches/" +
                "matchesAny, so filtering is not the shared normalising matcher",
            source.contains("SettingsSearch.matches(") || source.contains("SettingsSearch.matchesAny(")
        )
    }

    @Test
    fun controller_keeps_state_across_rebuild() {
        val file = locate(CONTROLLER)
        if (!file.isFile) fail("could not find $CONTROLLER from ${File("").absolutePath}")
        val source = file.readText()

        val save = source
            .substringAfter("fun onSaveInstanceState(", "")
            .substringBefore("\n    private fun restoreLocationState(")
        assertTrue(
            "SettingsPanelController.kt does not save STATE_SEARCH_QUERY and the live query in onSaveInstanceState, " +
                "so a rotation loses what was typed",
            save.contains("STATE_SEARCH_QUERY") && save.contains("searchQuery")
        )
        assertTrue(
            "SettingsPanelController.kt does not save STATE_EXPANDED and the expanded set in onSaveInstanceState, " +
                "so a rotation forgets which categories were open",
            save.contains("STATE_EXPANDED") && save.contains("expanded")
        )

        val restore = source
            .substringAfter("private fun restoreSearchState(", "")
            .substringBefore("\n    private fun resumeLocationFixIfNeeded(")
        assertTrue(
            "SettingsPanelController.kt restoreSearchState() does not read STATE_SEARCH_QUERY back into the query",
            restore.contains("getString(STATE_SEARCH_QUERY")
        )
        assertTrue(
            "SettingsPanelController.kt restoreSearchState() does not read STATE_EXPANDED back into the open set",
            restore.contains("getStringArrayList(STATE_EXPANDED")
        )

        val build = source
            .substringAfter("private fun build(", "")
            .substringBefore("\n    private fun copyReport(")
        if (build.isEmpty()) fail("SettingsPanelController.kt has no private fun build( between build() and copyReport()")
        assertFalse(
            "SettingsPanelController.kt clears the expanded set inside build(), so a switch change or a " +
                "rotation closes every category the user had open",
            build.contains("expanded.clear()")
        )
    }

    @Test
    fun row_builders_use_the_category_body() {
        val file = locate(CONTROLLER)
        if (!file.isFile) fail("could not find $CONTROLLER from ${File("").absolutePath}")
        val source = file.readText()

        val containerAdds = Regex("binding\\.settingsContainer\\.addView").findAll(source).count()
        assertTrue(
            "SettingsPanelController.kt adds views to binding.settingsContainer $containerAdds times; only the " +
                "category header and its body may go there, every row belongs to bodyTarget()",
            containerAdds <= 2
        )
        assertTrue(
            "SettingsPanelController.kt has no private fun bodyTarget(, so rows have no category body to land in",
            source.contains("private fun bodyTarget(")
        )
        assertTrue(
            "SettingsPanelController.kt never calls bodyTarget(), so its row builders bypass the category body",
            source.contains("bodyTarget()")
        )

        val missing = ROW_BUILDERS.filterNot { functionBody(source, it).contains("bodyTarget()") }
        assertTrue(
            "these row builders in SettingsPanelController.kt do not use bodyTarget(), so their rows land " +
                "outside the category they belong to: ${missing.joinToString(", ")}",
            missing.isEmpty()
        )
    }

    @Test
    fun search_strings_exist_in_both_locales() {
        val english = locate("src/main/res/values/strings.xml")
        val persian = locate("src/main/res/values-fa/strings.xml")
        if (!english.isFile || !persian.isFile) {
            fail("could not find values/strings.xml or values-fa/strings.xml from ${File("").absolutePath}")
        }

        val missingByFile = LinkedHashMap<String, List<String>>()
        for (file in listOf(english, persian)) {
            val declared = stringNames(file)
            val missing = SEARCH_STRINGS.filterNot { it in declared }
            if (missing.isNotEmpty()) missingByFile[file.parentFile.name] = missing
        }
        assertTrue(
            "search and diagnostics strings missing by resource folder: $missingByFile; a missing key " +
                "falls back to English in the Persian field and to a literal in the layout",
            missingByFile.isEmpty()
        )

        val bytes = persian.readBytes()
        val startsWithDeclaration = bytes.size >= 3 &&
            bytes[0] == '<'.code.toByte() && bytes[1] == '?'.code.toByte() && bytes[2] == 'x'.code.toByte()
        assertTrue(
            "values-fa/strings.xml does not start with \"<?x\": a UTF-8 BOM puts three bytes in front of " +
                "the XML declaration, which AAPT then reads as part of the file",
            startsWithDeclaration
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

    private fun declaredIds(document: org.w3c.dom.Document): Set<String> {
        val ids = HashSet<String>()
        val all = document.getElementsByTagName("*")
        for (index in 0 until all.length) {
            val element = all.item(index) as? Element ?: continue
            val value = element.getAttributeNS(ANDROID, "id")
            if (value.startsWith("@+id/")) ids += value.removePrefix("@+id/")
        }
        return ids
    }

    private fun elementById(document: org.w3c.dom.Document, id: String): Element {
        val all = document.getElementsByTagName("*")
        for (index in 0 until all.length) {
            val element = all.item(index) as? Element ?: continue
            if (element.getAttributeNS(ANDROID, "id") == "@+id/$id") return element
        }
        throw AssertionError("include_settings_content.xml has no @+id/$id view")
    }

    /** One row builder's source, from its declaration to the next `private fun`. */
    private fun functionBody(source: String, name: String): String =
        source.substringAfter("private fun $name(", "").substringBefore("\n    private fun ")

    private fun parse(file: File): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://apache.org/xml/features/external-parameter-entities", false) }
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

        private val CATEGORY_NAMES = listOf(
            "LOCATION",
            "CALCULATION",
            "PRAYERS",
            "SOUND",
            "ADHAN_SCREEN",
            "OVERLAY",
            "DISPLAY",
            "DIAGNOSTICS",
            "SUPPORT",
            "UPDATE",
            "ABOUT"
        )

        private val ROW_BUILDERS = listOf("valueRow", "switchRow", "textRow", "stepperRow", "sliderRow")

        private val SEARCH_STRINGS = listOf(
            "settings_search_hint",
            "settings_search_clear",
            "settings_search_empty",
            "section_diagnostics",
            "settings_summary_prayers"
        )
    }
}
