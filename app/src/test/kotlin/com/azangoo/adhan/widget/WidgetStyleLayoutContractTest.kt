package com.azangoo.adhan.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Contract for the restored 12-style / 4-provider widget suite (docs/CONTRACT-widgets12-restore.md).
 *
 * Everything here is a file read or a plain enum read. A provider without a manifest entry never
 * appears in the launcher's widget list; a style in the wrong picker category or order shows the
 * wrong group; info metadata with resizeMode="none" cannot be stretched and its initialLayout
 * shell never paints; a `RemoteViews` write to an id a layout does not declare is not a compile
 * error - the launcher drops that one action and the defect shows as a line that never changes.
 * The checks fail on the shape they describe rather than passing vacuously on source that
 * stopped matching it.
 */
class WidgetStyleLayoutContractTest {

    @Test
    fun providers_are_exactly_four_sizes() {
        val keys = WidgetProvider.entries.map { it.prefKey }
        assertEquals(
            "WidgetProvider must offer STANDARD, SLIM, SQUARE and FULL in that order; any extra or " +
                "missing entry changes the launcher's widget list: $keys",
            listOf("standard", "slim", "square", "full"),
            keys
        )
        assertEquals(
            "WidgetProvider must have exactly 4 entries",
            4,
            WidgetProvider.entries.size
        )
    }

    @Test
    fun manifest_and_updater_name_all_four_providers() {
        val manifest = locate("app/src/main/AndroidManifest.xml")
        if (!manifest.isFile) fail("could not find app/src/main/AndroidManifest.xml from ${File("").absolutePath}")
        val manifestText = manifest.readText()
        val missingInManifest = PROVIDER_CLASSES.filterNot { manifestText.contains(it) }
        if (missingInManifest.isNotEmpty()) {
            fail(
                "AndroidManifest.xml does not register every provider class; the launcher would " +
                    "never list it: ${missingInManifest.joinToString(", ")}"
            )
        }
        val blocks = Regex(Regex.escape("android.appwidget.provider")).findAll(manifestText).count()
        assertEquals(
            "AndroidManifest.xml must declare exactly the four widget provider blocks, " +
                "found $blocks android.appwidget.provider entries",
            4,
            blocks
        )

        val updater = locate(UPDATER)
        if (!updater.isFile) fail("could not find $UPDATER from ${File("").absolutePath}")
        val updaterText = updater.readText()
        val missingInUpdater = PROVIDER_CLASSES.map { "com.azangoo.adhan.widget.$it" }
            .filterNot { updaterText.contains(it) }
        if (missingInUpdater.isNotEmpty()) {
            fail(
                "WidgetUpdater.kt does not name every provider's fully-qualified class, so that " +
                    "size would never repaint: ${missingInUpdater.joinToString(", ")}"
            )
        }
    }

    @Test
    fun every_style_has_category_title_and_description() {
        assertEquals(
            "WidgetStyle must have exactly 12 styles",
            TWELVE,
            WidgetStyle.entries.size
        )

        val simple = WidgetStyle.entries.filter { it.category == WidgetCategory.SIMPLE }
        assertEquals(
            "SIMPLE must be exactly DEMO_3, DEMO_4 and DEMO_2: ${simple.map { it.name }}",
            setOf(WidgetStyle.DEMO_3, WidgetStyle.DEMO_4, WidgetStyle.DEMO_2),
            simple.toSet()
        )
        val advanced = WidgetStyle.entries.filter { it.category == WidgetCategory.ADVANCED }
        assertEquals(
            "ADVANCED must be the other 9 styles: ${advanced.map { it.name }}",
            setOf(
                WidgetStyle.DEMO_1, WidgetStyle.DEMO_5, WidgetStyle.DEMO_6, WidgetStyle.DEMO_7,
                WidgetStyle.DEMO_8, WidgetStyle.DEMO_9, WidgetStyle.DEMO_10, WidgetStyle.DEMO_11,
                WidgetStyle.DEMO_12
            ),
            advanced.toSet()
        )

        assertEquals(
            "forCategory(SIMPLE) picker order must be d03, d04, d02",
            listOf(WidgetStyle.DEMO_3, WidgetStyle.DEMO_4, WidgetStyle.DEMO_2),
            WidgetStyle.forCategory(WidgetCategory.SIMPLE)
        )
        assertEquals(
            "forCategory(ADVANCED) picker order must be d12, d09, d08, d01, d07, d06, d05, d10, d11",
            listOf(
                WidgetStyle.DEMO_12, WidgetStyle.DEMO_9, WidgetStyle.DEMO_8, WidgetStyle.DEMO_1,
                WidgetStyle.DEMO_7, WidgetStyle.DEMO_6, WidgetStyle.DEMO_5, WidgetStyle.DEMO_10,
                WidgetStyle.DEMO_11
            ),
            WidgetStyle.forCategory(WidgetCategory.ADVANCED)
        )

        // Resource ids cannot be resolved in a plain unit test; assert the fields exist,
        // are non-zero, distinct per style, and title != desc for each style.
        for (style in WidgetStyle.entries) {
            assertTrue("${style.name} titleRes must be a non-zero resource id", style.titleRes != 0)
            assertTrue("${style.name} descRes must be a non-zero resource id", style.descRes != 0)
            assertTrue(
                "${style.name} descRes must differ from its titleRes",
                style.descRes != style.titleRes
            )
        }
        assertEquals(
            "every style must have a distinct titleRes",
            TWELVE,
            WidgetStyle.entries.map { it.titleRes }.distinct().size
        )
        assertEquals(
            "every style must have a distinct descRes",
            TWELVE,
            WidgetStyle.entries.map { it.descRes }.distinct().size
        )
    }

    @Test
    fun widget_metadata_is_resizable_with_real_initial_layouts() {
        // STANDARD, SLIM, SQUARE, FULL -> their real per-size layouts, never the deleted shells.
        assertInfoShape(
            "app/src/main/res/xml/next_prayer_widget_info.xml",
            initialLayout = "@layout/widget_d01_calm"
        )
        assertInfoShape(
            "app/src/main/res/xml/widget_slim_info.xml",
            initialLayout = "@layout/widget_d03_slim"
        )
        assertInfoShape(
            "app/src/main/res/xml/widget_square_info.xml",
            initialLayout = "@layout/widget_d04_square"
        )
        assertInfoShape(
            "app/src/main/res/xml/widget_full_info.xml",
            initialLayout = "@layout/widget_d12_full"
        )
    }

    @Test
    fun all_twelve_layouts_exist_and_shells_are_gone() {
        val missing = TWELVE_LAYOUTS.filterNot { locate("app/src/main/res/layout/$it.xml").isFile }
        if (missing.isNotEmpty()) {
            fail(
                "these widget layouts must exist under res/layout: " +
                    missing.joinToString(", ") { "$it.xml" }
            )
        }

        val shells = SHELL_LAYOUTS.filter { locate("app/src/main/res/layout/$it.xml").exists() }
        if (shells.isNotEmpty()) {
            fail(
                "the deleted two-shell layouts must not exist; the 12 per-style layouts replaced " +
                    "them: ${shells.joinToString(", ") { "$it.xml" }}"
            )
        }
    }

    @Test
    fun every_layout_declares_widget_root() {
        for (layout in TWELVE_LAYOUTS) {
            val ids = declaredIds(locate("app/src/main/res/layout/$layout.xml"))
            assertTrue(
                "$layout.xml must declare widget_root, the root every renderer write hangs from",
                "widget_root" in ids
            )
        }
    }

    @Test
    fun controls_layout_declares_taqib_tabs() {
        val ids = declaredIds(locate("app/src/main/res/layout/widget_d09_controls.xml"))
        val missing = (0..4).map { "button_taqib_tab$it" }.filterNot { it in ids }
        if (missing.isNotEmpty()) {
            fail(
                "widget_d09_controls.xml must declare the 5 per-prayer taqib tabs; " +
                    "missing: ${missing.joinToString(", ")}"
            )
        }
    }

    @Test
    fun responsive_containers_are_where_the_layouts_report_says() {
        // Mirrors .superpowers/sdd/widgets12-restore/task-layouts-report.md exactly:
        // present in the listed layouts, absent everywhere else (d03/d04/d08 have none of these).
        val declaredByLayout = TWELVE_LAYOUTS.associateWith { layout ->
            declaredIds(locate("app/src/main/res/layout/$layout.xml"))
        }
        for ((containerId, expectedLayouts) in RESPONSIVE_CONTAINERS) {
            val actual = TWELVE_LAYOUTS.filter { containerId in declaredByLayout.getValue(it) }
            assertEquals(
                "$containerId must appear in exactly ${expectedLayouts.joinToString(", ")}; " +
                    "a missing wrapper means the renderer cannot hide that section when space is short",
                expectedLayouts.toSet(),
                actual.toSet()
            )
        }
    }

    // ---- metadata -------------------------------------------------------------------------------

    private fun assertInfoShape(relativePath: String, initialLayout: String) {
        val file = locate(relativePath)
        if (!file.isFile) fail("could not find $relativePath from ${File("").absolutePath}")
        val root = parse(file).documentElement as? Element
            ?: throw AssertionError("${file.name} has no root element")

        val resizeMode = root.getAttributeNS(ANDROID, "resizeMode")
        assertEquals(
            "${file.name} resizeMode must be horizontal|vertical so the widget can be resized",
            "horizontal|vertical",
            resizeMode
        )
        assertTrue(
            "${file.name} resizeMode must never be none",
            resizeMode != "none"
        )
        assertEquals(
            "${file.name} updatePeriodMillis must be 0: repaints come from the alarm layer, not a wake-up timer",
            "0",
            root.getAttributeNS(ANDROID, "updatePeriodMillis")
        )
        assertEquals(
            "${file.name} initialLayout must be $initialLayout, the real layout for its size",
            initialLayout,
            root.getAttributeNS(ANDROID, "initialLayout")
        )
    }

    // ---- reading files --------------------------------------------------------------------------

    private fun declaredIds(file: File): Set<String> {
        if (!file.isFile) fail("could not find ${file.name} from ${File("").absolutePath}")
        val ids = HashSet<String>()
        val all = parse(file).getElementsByTagName("*")
        for (index in 0 until all.length) {
            val element = all.item(index) as? Element ?: continue
            val value = element.getAttributeNS(ANDROID, "id")
            if (value.startsWith("@+id/")) ids += value.removePrefix("@+id/")
        }
        if (ids.isEmpty()) fail("${file.name} declares no @+id/ views at all")
        return ids
    }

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
    private fun locate(relative: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, relative)
            if (direct.isFile) return direct
            val nested = File(dir, "app/$relative")
            if (nested.isFile) return File(dir, "app/$relative")
            dir = dir.parentFile
        }
        return File(relative)
    }

    private companion object {
        private const val ANDROID = "http://schemas.android.com/apk/res/android"
        private const val TWELVE = 12

        private const val UPDATER = "src/main/kotlin/com/azangoo/adhan/widget/WidgetUpdater.kt"

        private val PROVIDER_CLASSES = listOf(
            "NextPrayerWidgetProvider",
            "SlimPrayerWidgetProvider",
            "SquarePrayerWidgetProvider",
            "FullPrayerWidgetProvider"
        )

        private val TWELVE_LAYOUTS = listOf(
            "widget_d01_calm",
            "widget_d02_strip",
            "widget_d03_slim",
            "widget_d04_square",
            "widget_d05_contrast",
            "widget_d06_glass",
            "widget_d07_calendar",
            "widget_d08_timeline",
            "widget_d09_controls",
            "widget_d10_paper",
            "widget_d11_dual",
            "widget_d12_full"
        )

        private val SHELL_LAYOUTS = listOf("widget_shell_slim", "widget_shell_square")

        // Exact presence per the layouts report: ayah box only in d12; occasions box in d12 and
        // d02; taqib tabs/fa only in d09; subdates and week strip in the 8 layouts that have
        // that section. d03, d04 and d08 declare none of these.
        private val RESPONSIVE_CONTAINERS: Map<String, List<String>> = mapOf(
            "widget_ayah_box" to listOf("widget_d12_full"),
            "widget_occasions_box" to listOf("widget_d02_strip", "widget_d12_full"),
            "widget_taqib_tabs" to listOf("widget_d09_controls"),
            "widget_taqib_fa" to listOf("widget_d09_controls"),
            "widget_subdates" to listOf(
                "widget_d01_calm", "widget_d02_strip", "widget_d05_contrast", "widget_d06_glass",
                "widget_d07_calendar", "widget_d10_paper", "widget_d11_dual", "widget_d12_full"
            ),
            "widget_week_strip" to listOf(
                "widget_d01_calm", "widget_d02_strip", "widget_d05_contrast", "widget_d06_glass",
                "widget_d07_calendar", "widget_d10_paper", "widget_d11_dual", "widget_d12_full"
            )
        )
    }
}
