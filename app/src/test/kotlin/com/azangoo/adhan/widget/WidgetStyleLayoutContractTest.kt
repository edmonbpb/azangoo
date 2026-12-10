package com.azangoo.adhan.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Two fixed sizes over one shared shell each, and nothing older may creep back.
 *
 * Everything here is a file read. A third provider would appear as a third size in the launcher's
 * widget list with no layout to paint; a style without a skin branch would draw the wrong surface;
 * a `RemoteViews` write to an id a shell does not declare is not a compile error and not a crash
 * here - the launcher drops that one action at apply time and the defect shows as a line that never
 * changes. The checks fail on the shape they describe rather than passing vacuously on source that
 * stopped matching it.
 */
class WidgetStyleLayoutContractTest {

    @Test
    fun providers_are_exactly_two_sizes() {
        val keys = WidgetProvider.entries.map { it.prefKey }
        assertEquals(
            "WidgetProvider no longer offers exactly the 4x1 bar and the 2x2 square; any extra entry " +
                "becomes another size in the launcher's widget list with no shell to paint it: $keys",
            listOf("slim", "square"),
            keys
        )
    }

    @Test
    fun every_style_has_a_skin_branch() {
        val file = locate(SKINS)
        if (!file.isFile) fail("could not find $SKINS from ${File("").absolutePath}")
        val text = file.readText()
        val forStyle = text.substringAfter("fun forStyle(", "")
        if (forStyle.isEmpty()) {
            fail("WidgetSkins.kt has no fun forStyle(, so no style has a skin at all")
        }

        val missing = WidgetStyle.entries.map { it.name }.filterNot { forStyle.contains("WidgetStyle.$it ->") }
        if (missing.isNotEmpty()) {
            fail("WidgetSkins.kt forStyle() has no WidgetStyle.<name> -> branch for: ${missing.joinToString(", ")}")
        }

        val branches = Regex("WidgetStyle\\.DEMO_").findAll(forStyle).count()
        assertTrue(
            "WidgetSkins.kt forStyle() names only $branches styles, not one branch per style; a " +
                "collapsed else -> would paint unrelated styles with one skin",
            branches >= TWELVE
        )
    }

    @Test
    fun widget_metadata_is_fixed_4x1_and_2x2() {
        val slim = locate("app/src/main/res/xml/widget_slim_info.xml")
        val square = locate("app/src/main/res/xml/widget_square_info.xml")
        assertProviderShape(
            slim, cellWidth = "4", cellHeight = "1",
            initialLayout = "@layout/widget_shell_slim"
        )
        assertProviderShape(
            square, cellWidth = "2", cellHeight = "2",
            initialLayout = "@layout/widget_shell_square"
        )
    }

    @Test
    fun retired_sizes_are_gone() {
        val retired = RETIRED_FILES.filter { locate(it).exists() }
        if (retired.isNotEmpty()) {
            fail(
                "these files belong to the deleted third and fourth widget sizes and must not exist: " +
                    retired.joinToString(", ")
            )
        }

        val manifest = locate("app/src/main/AndroidManifest.xml")
        if (!manifest.isFile) fail("could not find app/src/main/AndroidManifest.xml from ${File("").absolutePath}")
        val text = manifest.readText()
        val leftover = RETIRED_MANIFEST_TOKENS.filter { text.contains(it) }
        if (leftover.isNotEmpty()) {
            fail(
                "AndroidManifest.xml still registers a retired widget size: ${leftover.joinToString(", ")}; " +
                    "the launcher would list a size with no shell"
            )
        }

        val blocks = Regex(Regex.escape("android.appwidget.provider")).findAll(text).count()
        assertEquals(
            "AndroidManifest.xml must declare exactly the two widget info blocks (4x1 and 2x2), " +
                "found $blocks android.appwidget.provider entries",
            2,
            blocks
        )
    }

    @Test
    fun renderer_layouts_are_the_two_shells() {
        val file = locate(RENDERER)
        if (!file.isFile) fail("could not find $RENDERER from ${File("").absolutePath}")
        val text = file.readText()

        val layouts = Regex("R\\.layout\\.([A-Za-z0-9_]+)")
            .findAll(text)
            .map { it.groupValues[1] }
            .toSet()
        val unexpected = layouts - SHELLS
        if (unexpected.isNotEmpty()) {
            fail(
                "WidgetRenderer.kt still inflates a per-demo layout: ${unexpected.sorted().joinToString(", ")}; " +
                    "only widget_shell_slim and widget_shell_square exist now"
            )
        }
        assertTrue(
            "WidgetRenderer.kt names fewer than two R.layout. resources, so it cannot draw both sizes",
            Regex("R\\.layout\\.").findAll(text).count() >= 2
        )

        assertTrue(
            "WidgetRenderer.kt has no fun layoutFor(provider: WidgetProvider), so a size cannot resolve its shell",
            Regex("fun layoutFor\\(\\s*provider: WidgetProvider\\s*\\)").containsMatchIn(text)
        )
        val renderSignature = text.substringAfter("fun render(", "").substringBefore(")")
        assertTrue(
            "WidgetRenderer.kt has no fun render( with a provider: WidgetProvider parameter, so the " +
                "renderer cannot size its writes per widget",
            renderSignature.contains("provider: WidgetProvider")
        )
    }

    @Test
    fun renderer_writes_only_ids_the_two_shells_declare() {
        val file = locate(RENDERER)
        if (!file.isFile) fail("could not find $RENDERER from ${File("").absolutePath}")
        val written = Regex("R\\.id\\.([A-Za-z0-9_]+)")
            .findAll(file.readText())
            .map { it.groupValues[1] }
            .toSet()

        val declared = declaredIds(locate("app/src/main/res/layout/widget_shell_slim.xml")) +
            declaredIds(locate("app/src/main/res/layout/widget_shell_square.xml"))

        assertTrue(
            "WidgetRenderer.kt writes no R.id. at all, so the subset check below proved nothing",
            written.isNotEmpty()
        )
        assertTrue(
            "the two shells declare only ${declared.size} ids, so the id check is not comparing against a real shell",
            declared.size >= MIN_DECLARED_IDS
        )

        val unknown = written - declared
        if (unknown.isNotEmpty()) {
            fail(
                "WidgetRenderer.kt writes ids no shell declares, so the launcher silently drops those " +
                    "actions: ${unknown.sorted().joinToString(", ")}"
            )
        }
    }

    @Test
    fun both_shells_declare_the_shared_core() {
        val slim = declaredIds(locate("app/src/main/res/layout/widget_shell_slim.xml"))
        val square = declaredIds(locate("app/src/main/res/layout/widget_shell_square.xml"))

        val slimMissing = (SHARED_CORE + "widget_caption").filterNot { it in slim }
        if (slimMissing.isNotEmpty()) {
            fail("widget_shell_slim.xml does not declare: ${slimMissing.joinToString(", ")}")
        }
        val squareMissing = (SHARED_CORE + "widget_nearest").filterNot { it in square }
        if (squareMissing.isNotEmpty()) {
            fail("widget_shell_square.xml does not declare: ${squareMissing.joinToString(", ")}")
        }
        assertFalse(
            "widget_shell_square.xml declares widget_caption, which only the slim bar has room for; " +
                "the renderer never fills it there",
            "widget_caption" in square
        )
    }

    @Test
    fun updater_maps_only_two_components() {
        val file = locate(UPDATER)
        if (!file.isFile) fail("could not find $UPDATER from ${File("").absolutePath}")
        val text = file.readText()

        val updateAll = text.substringAfter("fun updateAll(", "").substringBefore("fun buildViews(")
        assertTrue(
            "WidgetUpdater.kt updateAll() no longer loops WidgetProvider.entries, so a size would stop repainting",
            updateAll.contains("WidgetProvider.entries")
        )

        val components = Regex("\"com\\.azangoo\\.adhan\\.widget\\.([A-Za-z0-9_]+)\"")
            .findAll(text)
            .map { it.groupValues[1] }
            .toSet()
        assertEquals(
            "WidgetUpdater.kt must name exactly the slim and square provider classes; any other name " +
                "would repaint a receiver that no longer exists",
            setOf("SlimPrayerWidgetProvider", "SquarePrayerWidgetProvider"),
            components
        )

        assertFalse(
            "WidgetUpdater.kt still carries the deleted STANDARD size branch",
            text.contains("STANDARD")
        )
        assertFalse(
            "WidgetUpdater.kt still carries the deleted FULL size branch",
            text.contains("FULL")
        )
    }

    // ---- metadata -------------------------------------------------------------------------------

    private fun assertProviderShape(
        file: File,
        cellWidth: String,
        cellHeight: String,
        initialLayout: String
    ) {
        if (!file.isFile) fail("could not find ${file.name} from ${File("").absolutePath}")
        val root = parse(file).documentElement as? Element
            ?: throw AssertionError("${file.name} has no root element")

        assertEquals(
            "${file.name} targetCellWidth must be $cellWidth: the size is fixed, not chosen at runtime",
            cellWidth,
            root.getAttributeNS(ANDROID, "targetCellWidth")
        )
        assertEquals(
            "${file.name} targetCellHeight must be $cellHeight: the size is fixed, not chosen at runtime",
            cellHeight,
            root.getAttributeNS(ANDROID, "targetCellHeight")
        )
        assertEquals(
            "${file.name} resizeMode must be none: a stretched widget has no second layout to fall back on",
            "none",
            root.getAttributeNS(ANDROID, "resizeMode")
        )
        assertEquals(
            "${file.name} updatePeriodMillis must be 0: repaints come from the alarm layer, not a wake-up timer",
            "0",
            root.getAttributeNS(ANDROID, "updatePeriodMillis")
        )
        assertEquals(
            "${file.name} initialLayout must be $initialLayout, the shell the renderer actually fills",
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
        private const val MIN_DECLARED_IDS = 9

        private const val RENDERER = "src/main/kotlin/com/azangoo/adhan/widget/WidgetRenderer.kt"
        private const val SKINS = "src/main/kotlin/com/azangoo/adhan/widget/WidgetSkins.kt"
        private const val UPDATER = "src/main/kotlin/com/azangoo/adhan/widget/WidgetUpdater.kt"

        private val SHELLS = setOf("widget_shell_slim", "widget_shell_square")

        private val SHARED_CORE = listOf(
            "widget_root",
            "widget_ribbon",
            "widget_clock",
            "widget_date",
            "widget_prayer_box",
            "widget_prayer",
            "widget_time",
            "button_zikr_count"
        )

        private val RETIRED_FILES = listOf(
            "src/main/res/xml/next_prayer_widget_info.xml",
            "src/main/res/xml/widget_full_info.xml",
            "src/main/res/layout/widget_next_prayer.xml",
            "src/main/res/layout/widget_d01_calm.xml",
            "src/main/res/layout/widget_d02_strip.xml",
            "src/main/res/layout/widget_d03_slim.xml",
            "src/main/res/layout/widget_d04_square.xml",
            "src/main/res/layout/widget_d05_contrast.xml",
            "src/main/res/layout/widget_d06_glass.xml",
            "src/main/res/layout/widget_d07_calendar.xml",
            "src/main/res/layout/widget_d08_timeline.xml",
            "src/main/res/layout/widget_d09_controls.xml",
            "src/main/res/layout/widget_d10_paper.xml",
            "src/main/res/layout/widget_d11_dual.xml",
            "src/main/res/layout/widget_d12_full.xml"
        )

        private val RETIRED_MANIFEST_TOKENS = listOf(
            "NextPrayerWidgetProvider",
            "FullPrayerWidgetProvider",
            "next_prayer_widget_info",
            "widget_full_info"
        )
    }
}
