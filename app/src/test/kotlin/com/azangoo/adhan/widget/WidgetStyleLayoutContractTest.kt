package com.azangoo.adhan.widget

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Every RemoteViews write must name an id its own layout declares.
 *
 * A widget layout is inflated in the launcher's process, so a `setTextViewText(R.id.x, …)` on an id
 * the layout does not contain is not a compile error and not a crash here: the launcher silently
 * drops that one action at apply time, and the defect only shows as a chip whose caption never
 * changes. That is exactly how an English `Qibla` chip survived under a Persian app language.
 *
 * The check is static: the renderer has no Robolectric harness, and inflating twelve layouts to catch
 * a stray id would be slower without being more accurate. The Kotlin source is read as text, the ids
 * each filler reaches (directly or through the helpers it calls) are collected, and the set is
 * compared against the ids the mapped layout declares. Source that stops matching these shapes makes
 * a test red instead of passing vacuously.
 */
class WidgetStyleLayoutContractTest {

    @Test
    fun every_style_writes_only_ids_its_own_layout_declares() {
        val renderer = WidgetSource.parse(locateRenderer())
        val failures = ArrayList<String>()

        for (style in WidgetStyle.entries) {
            val layoutFile = locateLayout(renderer.layoutNameFor(style))
            val declared = declaredIds(layoutFile)
            val written = renderer.idsWrittenBy(style)
            val unknown = written.keys - declared
            if (unknown.isNotEmpty()) {
                failures += "style ${style.key} (${layoutFile.name}) writes ids its layout lacks: " +
                    unknown.sorted().joinToString(", ") { "$it from ${written.getValue(it)}" }
            }
        }

        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    @Test
    fun every_style_reaches_a_filler_so_the_id_check_is_not_vacuous() {
        val renderer = WidgetSource.parse(locateRenderer())
        val uncovered = WidgetStyle.entries.filter { renderer.idsWrittenBy(it).isEmpty() }
        assertTrue(
            "these styles reach no filler at all, so the id check above proved nothing for them: " +
                uncovered.joinToString { it.key },
            uncovered.isEmpty()
        )
    }

    @Test
    fun no_fill_helper_is_left_unreachable() {
        val renderer = WidgetSource.parse(locateRenderer())
        val unused = renderer.fillHelpers - renderer.reachableHelpers
        assertTrue(
            "these fill helpers are never called, so their ids escape the check (delete or rename): " +
                unused.joinToString(", "),
            unused.isEmpty()
        )
    }

    // ---- static reading of the renderer ---------------------------------------------------------

    /**
     * Enough Kotlin to follow a filler into the helpers it calls, and the `intArrayOf` lists they
     * pass around. Anything outside these shapes shows up as unparsed source, which fails rather
     * than hides.
     */
    private class WidgetSource(
        /** function name -> its body text, for every function in the file. */
        private val functions: Map<String, String>,
        /** val name -> the ids its `intArrayOf(...)` declares. */
        private val idArrays: Map<String, Set<String>>,
        /** style key -> layout resource name, from styleLayout(). */
        private val layouts: Map<String, String>
    ) {

        /** Every id a style writes, mapped to the function that writes it (for the failure text). */
        fun idsWrittenBy(style: WidgetStyle): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            val render = functions[RENDER] ?: throw AssertionError("no function named $RENDER")
            putAll(out, RENDER, idsIn(render))

            val seen = HashSet<String>()
            fun walk(name: String) {
                if (!seen.add(name)) return
                val body = functions[name] ?: return
                putAll(out, name, idsIn(body))
                for (call in FUNC_CALL.findAll(body).map { it.groupValues[1] }) walk(call)
            }
            walk(FILLERS.getValue(style))

            fillCaptionsBranch(style)?.let { putAll(out, CAPTIONS, idsIn(it)) }
            return out
        }

        private fun putAll(into: MutableMap<String, String>, owner: String, ids: Set<String>) {
            for (id in ids) into.putIfAbsent(id, "$owner()")
        }

        /** The ids a chunk of source names, directly or through one of the `intArrayOf` values. */
        private fun idsIn(text: String): Set<String> {
            val ids = HashSet<String>()
            for (match in DIRECT_ID.findAll(text)) ids += match.groupValues[1]
            for ((name, value) in idArrays) {
                if (Regex("\\b${Regex.escape(name)}\\b").containsMatchIn(text)) ids += value
            }
            return ids
        }

        /** The one `WidgetStyle.X -> …` arm of fillCaptions that mentions this style. */
        private fun fillCaptionsBranch(style: WidgetStyle): String? =
            functions[CAPTIONS]
                ?.let { BRANCH_SPLIT.split(it) }
                ?.firstOrNull { it.contains(style.name) }

        fun layoutNameFor(style: WidgetStyle): String =
            layouts[style.name] ?: throw AssertionError("styleLayout() has no layout for ${style.key}")

        /** The `fill*` functions other than fillCaptions, which is reached through its branches. */
        val fillHelpers: Set<String>
            get() = functions.keys.filter { it.startsWith("fill") && it != CAPTIONS }.toSet()

        /** Every function name called from inside any function body. */
        val reachableHelpers: Set<String>
            get() = functions.values
                .flatMap { body -> FUNC_CALL.findAll(body).map { it.groupValues[1] } }
                .toSet()

        companion object {
            private const val RENDER = "render"
            private const val CAPTIONS = "fillCaptions"

            private val DIRECT_ID = Regex("R\\.id\\.([A-Za-z0-9_]+)")
            private val FUNC_CALL = Regex("\\b([a-zA-Z][A-Za-z0-9_]*)\\s*\\(")
            private val BRANCH_SPLIT = Regex("(?m)^\\s*(?=WidgetStyle\\.DEMO_)")
            private val FUNC_HEADER =
                Regex("(?m)^\\s*(?:(?:private|internal|public|protected)\\s+)?fun\\s+([A-Za-z0-9_]+)\\s*\\(")
            private val INT_ARRAY = Regex("val ([A-Za-z0-9_]+)\\s*=\\s*intArrayOf\\(([\\s\\S]*?)\\)")
            private val LAYOUT_BRANCH =
                Regex("WidgetStyle\\.(DEMO_\\d+)\\s*->\\s*R\\.layout\\.([A-Za-z0-9_]+)")

            private val FILLERS = mapOf(
                WidgetStyle.DEMO_1 to "fillD01",
                WidgetStyle.DEMO_2 to "fillD02",
                WidgetStyle.DEMO_3 to "fillD03",
                WidgetStyle.DEMO_4 to "fillD04",
                WidgetStyle.DEMO_5 to "fillD05",
                WidgetStyle.DEMO_6 to "fillD06",
                WidgetStyle.DEMO_7 to "fillD07",
                WidgetStyle.DEMO_8 to "fillD08",
                WidgetStyle.DEMO_9 to "fillD09",
                WidgetStyle.DEMO_10 to "fillD10",
                WidgetStyle.DEMO_11 to "fillD11",
                WidgetStyle.DEMO_12 to "fillD12"
            )

            fun parse(file: File): WidgetSource {
                val text = file.readText()
                val functions = HashMap<String, String>()
                val headers = FUNC_HEADER.findAll(text).toList()
                headers.forEachIndexed { index, header ->
                    val start = header.range.last + 1
                    val end = headers.getOrNull(index + 1)?.range?.first ?: text.length
                    functions[header.groupValues[1]] = text.substring(start, end)
                }

                val idArrays = HashMap<String, Set<String>>()
                for (match in INT_ARRAY.findAll(text)) {
                    idArrays[match.groupValues[1]] = DIRECT_ID.findAll(match.groupValues[2])
                        .map { it.groupValues[1] }
                        .toSet()
                }

                val layouts = HashMap<String, String>()
                for (match in LAYOUT_BRANCH.findAll(text)) {
                    layouts[match.groupValues[1]] = match.groupValues[2]
                }

                if (functions.isEmpty() || layouts.size != WidgetStyle.entries.size) {
                    throw AssertionError(
                        "could not parse ${file.name}: ${functions.size} functions, " +
                            "${layouts.size} layout branches - the source shape changed"
                    )
                }
                return WidgetSource(functions, idArrays, layouts)
            }
        }
    }

    // ---- layout side ----------------------------------------------------------------------------

    private fun declaredIds(file: File): Set<String> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        val document = factory.newDocumentBuilder().parse(file)
        val ids = HashSet<String>()
        val all = document.getElementsByTagName("*")
        for (index in 0 until all.length) {
            val element = all.item(index) as? Element ?: continue
            val value = element.getAttributeNS(ANDROID, "id")
            if (value.startsWith("@+id/")) ids += value.removePrefix("@+id/")
        }
        return ids
    }

    private fun locateRenderer(): File = locateRelative(
        "app/src/main/kotlin/com/azangoo/adhan/widget/WidgetRenderer.kt"
    )

    private fun locateLayout(name: String): File {
        val file = locateRelative("app/src/main/res/layout/$name.xml")
        if (!file.isFile) {
            throw AssertionError(
                "could not find app/src/main/res/layout/$name.xml from ${File("").absolutePath}"
            )
        }
        return file
    }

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
    }
}
