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
 * The header band is inflated in two places, so a copy of it can drift.
 *
 * The six compositions used to live inline in `activity_main.xml` and the appearance picker showed a
 * stand-in card instead. They now live in one include, and the picker previews that same include.
 * The failure modes are silent: an inline block left behind in `activity_main.xml` still inflates,
 * a missing id only throws at runtime on the screen that reads it, and a picker that goes back to
 * the stand-in card looks fine in code review. None of that is a compile error, so the shape is
 * asserted here.
 */
class HeaderPreviewContractTest {

    @Test
    fun activity_main_includes_the_band_once_and_inlines_none_of_it() {
        val document = parse(locate(MAIN_LAYOUT))
        val all = document.getElementsByTagName("*")

        var includes = 0
        for (index in 0 until all.length) {
            val element = all.item(index) as? Element ?: continue
            if (element.tagName != "include") continue
            if (element.getAttribute("layout") != "@layout/include_header_band") continue
            includes++
            assertTrue(
                "activity_main.xml includes include_header_band without android:id=\"@+id/header_band\", " +
                    "so binding.headerBand would not exist and every header read would fail to compile",
                element.getAttributeNS(ANDROID, "id") == "@+id/header_band"
            )
        }
        assertTrue(
            "activity_main.xml includes @layout/include_header_band $includes times; exactly one band is " +
                "inflated on the times screen, so anything else is a second hidden copy",
            includes == 1
        )

        val declared = declaredIds(document)
        val inlined = HEADER_BLOCKS.filter { it in declared }
        assertTrue(
            "activity_main.xml still declares ${inlined.joinToString(", ")} directly; the six compositions " +
                "belong in include_header_band.xml, or the picker previews a copy that can drift",
            inlined.isEmpty()
        )
        assertFalse(
            "activity_main.xml still declares text_clock_center, so at least one header block is inline",
            "text_clock_center" in declared
        )
    }

    @Test
    fun include_declares_six_blocks_and_every_text_id() {
        val document = parse(locate(BAND_LAYOUT))
        val declared = declaredIds(document)

        val root = document.documentElement
        assertTrue(
            "include_header_band.xml's root is <${root.tagName}>, so the include cannot be a FrameLayout",
            root.tagName == "FrameLayout"
        )
        assertTrue(
            "include_header_band.xml's root is not @+id/header_band, so binding.headerBand.root would be " +
                "an unnamed view and applyLayoutStyle could not repaint the scrim",
            root.getAttributeNS(ANDROID, "id") == "@+id/header_band"
        )
        assertTrue(
            "include_header_band.xml's root has no @drawable/bg_header_scrim background, so the header text " +
                "sits straight on the hero gradient at 1.9-3.0:1 in the light skins",
            root.getAttributeNS(ANDROID, "background") == "@drawable/bg_header_scrim"
        )

        val missingBlocks = HEADER_BLOCKS.filterNot { it in declared }
        assertTrue(
            "include_header_band.xml is missing ${missingBlocks.joinToString(", ")}; HeaderTextBuilder.show() " +
                "toggles all six by name, so the missing one would crash the times screen",
            missingBlocks.isEmpty()
        )

        val expectedTexts = HEADER_BLOCKS.flatMap { block ->
            val suffix = block.removePrefix("header_")
            TEXT_FIELDS.map { field -> "text_${field}_$suffix" }
        }
        val missingTexts = expectedTexts.filterNot { it in declared }
        assertTrue(
            "include_header_band.xml is missing ${missingTexts.size} of ${expectedTexts.size} text ids " +
                "(${missingTexts.joinToString(", ")}); fill() writes all forty-two, so every box must exist",
            missingTexts.isEmpty()
        )
    }

    @Test
    fun picker_previews_the_real_band_through_the_shared_builder() {
        val source = locate(PICKER).readText()

        assertTrue(
            "ThemePickerActivity.kt never inflates the header band layout, so a header row still shows " +
                "the generic stand-in card instead of the composition being chosen",
            source.contains("R.layout.include_header_band") ||
                source.contains("IncludeHeaderBandBinding.inflate(")
        )
        assertTrue(
            "ThemePickerActivity.kt does not call HeaderTextBuilder.fill/show, so the previewed band would " +
                "render empty and with no visible box",
            source.contains("HeaderTextBuilder.fill(") && source.contains("HeaderTextBuilder.show(")
        )

        val previewHeader = source
            .substringAfter("private fun previewHeader(", "")
            .substringBefore("\n    }")
        if (previewHeader.isEmpty()) fail("ThemePickerActivity.kt has no private fun previewHeader(")
        assertFalse(
            "ThemePickerActivity.kt previewHeader() returns early for the stored style, so tapping the " +
                "row that is already selected does nothing at all",
            previewHeader.contains("settings.headerStyle")
        )
    }

    // ---- reading files --------------------------------------------------------------------------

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
        private const val MAIN_LAYOUT = "src/main/res/layout/activity_main.xml"
        private const val BAND_LAYOUT = "src/main/res/layout/include_header_band.xml"
        private const val PICKER = "src/main/kotlin/com/azangoo/adhan/ui/ThemePickerActivity.kt"

        private val HEADER_BLOCKS = listOf(
            "header_center", "header_spread", "header_chips",
            "header_columns", "header_trio", "header_glass"
        )
        private val TEXT_FIELDS = listOf(
            "clock", "jalali", "hijri", "gregorian", "occasion", "method", "location"
        )
    }
}
