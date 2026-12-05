package com.azangoo.adhan.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.security.MessageDigest
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Why this is a test and not a checklist
 *
 * A bundled sound needs three things to reach the user: an entry in `bundledOptions`, a row in
 * `SoundResolver.bundledResId`, and a `<name>.ogg` in `res/raw`. Miss the resolver row and the
 * picker shows a name whose preview plays nothing; miss the picker entry and the file rides in the
 * APK invisible.
 * Neither is a compile error, and neither shows up until someone taps the row on a phone.
 *
 * The shipped set is four recitations plus `chime` and `beep`. The wider collections that used to
 * ship (twelve numbered adhans and thirty-four Sibseiah recitations) were removed on 2026-12-03, so
 * the same three-part rule is now checked against six files instead of fifty-three.
 *
 * The source tree is read as text and XML on the JVM - no Android classes, no resource ids - so the
 * check runs on the same machine that edits the files.
 */
class BundledSoundTest {

    // The same three-part rule the contract states: offered, resolvable, and present on disk.
    @Test
    fun everyPickerEntryHasAResourceRowAndAFile() {
        val catalog = catalog()
        val rawDir = locate("src/main/res/raw")
        val offenders = ArrayList<String>()

        val offered = catalog.options.mapNotNull { constant -> catalog.assets[constant] }
        assertTrue(
            "bundledOptions declares no bundled sound at all; the source parse found nothing: " +
                "${catalog.options}",
            offered.isNotEmpty()
        )

        for (asset in offered) {
            val target = catalog.rows[asset]
            if (target == null && asset !in catalog.directResources) {
                offenders.add("'$asset' is offered in bundledOptions but SoundResolver.bundledResId " +
                    "has no mapping or direct R.raw reference, so selecting it would play nothing")
                continue
            }
            if (!File(rawDir, "$asset.ogg").isFile) {
                offenders.add("'$asset' is offered in bundledOptions but res/raw/$asset.ogg does not exist")
            }
            if (target != null && !File(rawDir, "$target.ogg").isFile) {
                offenders.add("bundledResId maps '$asset' to R.raw.$target but res/raw/$target.ogg does not exist")
            }
        }
        assertTrue("Bundled sounds that cannot be played as offered: $offenders", offenders.isEmpty())
    }

    // Nothing may ride in the APK without a picker row: a file no option names is dead weight, and
    // on a 1-2 GB device those megabytes are what the reduction exists to give back.
    @Test
    fun everyShippedOggIsOfferedInThePicker() {
        val catalog = catalog()
        val rawDir = locate("src/main/res/raw")
        val shipped = (rawDir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".ogg") }
            .map { it.name.removeSuffix(".ogg") }
            .sorted()
        assertTrue("No .ogg file found in res/raw; the resource directory parse is broken", shipped.isNotEmpty())

        val offered = catalog.offeredAssets
        val orphans = shipped.filter { it !in offered }
        assertTrue(
            "These res/raw files are not offered in SoundSpec.bundledOptions, so the user can never " +
                "choose them: $orphans",
            orphans.isEmpty()
        )
        assertEquals(
            "The shipped set is four recitations plus chime and beep; res/raw holds: $shipped",
            listOf("adhan", "azan_fouad", "azan_qatar", "azan_suraihi", "beep", "chime"),
            shipped
        )
    }

    // A branch that points at a name missing from one language shows a raw key or crashes on lookup;
    // an azan asset with no branch at all is listed as "chosen by you" and hides whose voice it is.
    @Test
    fun everyAzanLabelUsedBySettingsExistsInBothLanguages() {
        val settingsSource = locate("src/main/kotlin/com/azangoo/adhan/ui/SettingsPanelController.kt").readText()
        val used = Regex("R\\.string\\.(sound_azan_[A-Za-z0-9_]+)")
            .findAll(settingsSource)
            .map { it.groupValues[1] }
            .distinct()
            .sorted()
            .toList()
        assertTrue(
            "SettingsActivity.soundName references no sound_azan_* string, so the four recitations " +
                "would all fall through to the 'chosen by you' label",
            used.isNotEmpty()
        )

        val offenders = ArrayList<String>()
        val catalog = catalog()
        for ((constant, asset) in catalog.assets) {
            if (!asset.startsWith("azan_")) continue
            if (constant !in catalog.options) continue
            if (!Regex("SoundSpec\\.$constant\\s*->").containsMatchIn(settingsSource)) {
                offenders.add("$constant ('$asset') is offered in the picker but soundName in " +
                    "SettingsActivity has no branch for it, so its row reads 'chosen by you'")
            }
        }
        for (path in listOf("src/main/res/values/strings.xml", "src/main/res/values-fa/strings.xml")) {
            val declared = declaredStrings(locate(path))
            for (key in used) {
                if (key !in declared) offenders.add("$key is used in SettingsActivity but missing from $path")
            }
        }
        assertTrue("Sound labels without a translation: $offenders", offenders.isEmpty())
    }

    @Test
    fun noAzanMp3Remains() {
        val rawDir = locate("src/main/res/raw")
        val mp3Files = (rawDir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.startsWith("azan_") && it.name.endsWith(".mp3") }
            .map { it.name }
            .sorted()
        assertTrue(
            "Old azan MP3 files must be removed after their OGG replacements ship: $mp3Files",
            mp3Files.isEmpty()
        )
    }

    // The removed collections included a byte-identical pair, which would have offered one recitation
    // twice under two picker labels. The same guard now covers the reduced six so a future batch that
    // repeats a recording fails the build instead of quietly shipping a duplicate to the phone.
    @Test
    fun noTwoShippedSoundsAreTheSameRecording() {
        val rawDir = locate("src/main/res/raw")
        val byDigest = LinkedHashMap<String, MutableList<String>>()
        (rawDir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".ogg") }
            .sortedBy { it.name }
            .forEach { file ->
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(file.readBytes())
                    .joinToString("") { byte -> byte.toInt().and(0xFF).toString(16).padStart(2, '0') }
                byDigest.getOrPut(digest) { mutableListOf() }.add(file.name)
            }

        val duplicates = byDigest.values.filter { it.size > 1 }
        assertTrue(
            "These bundled sounds are byte-identical, so the picker offers one recording twice: " +
                duplicates,
            duplicates.isEmpty()
        )
        assertEquals(
            "The six shipped sounds must all be distinct recordings",
            6,
            byDigest.size
        )
    }

    // ---- source parsing ---------------------------------------------------------------------------

    private data class Catalog(
        /** Identifiers listed inside `val bundledOptions = ...`, in source order. */
        val options: List<String>,
        /** Constant name -> the `bundled:<asset>` value it carries. */
        val assets: Map<String, String>,
        /** Asset key -> the `R.raw.<name>` target of its row in `bundledResId`. */
        val rows: Map<String, String>,
        /** Resource names that appear as direct `R.raw.<name>` references in `bundledResId`. */
        val directResources: Set<String>
    ) {
        val offeredAssets: Set<String>
            get() = options.mapNotNull { assets[it] }.toSet()
    }

    private fun catalog(): Catalog {
        val source = locate("src/main/kotlin/com/azangoo/adhan/data/SoundSpec.kt").readText()

        val assets = Regex(
            """val\s+\w+\s*=\s*SoundSpec\(\s*(?:SoundSpec\.)?Kind\.BUNDLED,\s*"([^"]+)"\)"""
        )
            .findAll(source)
            .associate { match ->
                val asset = match.groupValues[1]
                val constant = match.value.substringAfter("val").substringBefore("=").trim()
                constant to asset
            }
        assertTrue(
            "No SoundSpec(Kind.BUNDLED, \"...\") constant found in SoundSpec.kt; the source parse is broken",
            assets.isNotEmpty()
        )

        val bundledOptionsSource = Regex(
            """val\s+bundledOptions\s*=([\s\S]*?)(?=\n\s*(?:fun|val)\s+)"""
        )
            .find(source)?.groupValues?.get(1)
            .orEmpty()
        val options = Regex("""\b[A-Z][A-Z0-9_]*\b""")
            .findAll(bundledOptionsSource)
            .map { it.value }
            .distinct()
            .toList()
        assertTrue(
            "Could not read `val bundledOptions = ...` from SoundSpec.kt; the source parse is broken",
            options.isNotEmpty()
        )

        val table = Regex("""val\s+table\s*=\s*mapOf\(([^)]*)\)""")
            .find(source)?.groupValues?.get(1)
            .orEmpty()
        assertTrue(
            "Could not read `val table = mapOf(...)` from SoundResolver in SoundSpec.kt; " +
                "the source parse is broken",
            table.isNotEmpty()
        )
        val directResources = rawResourceNames(table).toSet()
        val rows = Regex(
            """"([^"]+)"\s+to\s+(?:com\.azangoo\.adhan\.)?R\.raw\.([A-Za-z0-9_]+)"""
        )
            .findAll(table)
            .associate { it.groupValues[1] to it.groupValues[2] }

        return Catalog(options, assets, rows, directResources)
    }

    private fun rawResourceNames(source: String): List<String> =
        Regex("""\bR\.raw\.([A-Za-z0-9_]+)""")
            .findAll(codeWithoutCommentsOrLiterals(source))
            .map { it.groupValues[1] }
            .toList()

    private fun codeWithoutCommentsOrLiterals(source: String): String {
        val code = StringBuilder(source.length)
        var index = 0
        while (index < source.length) {
            val skippedTo = skipCommentOrLiteral(source, index)
            if (skippedTo == null) {
                code.append(source[index])
                index++
            } else {
                code.append(' ')
                index = skippedTo
            }
        }
        return code.toString()
    }

    /** Returns the first index after a Kotlin comment or literal at [start], or null for code. */
    private fun skipCommentOrLiteral(source: String, start: Int): Int? {
        if (source.startsWith("//", start)) {
            var index = start + 2
            while (index < source.length && source[index] != '\n' && source[index] != '\r') index++
            return index
        }
        if (source.startsWith("/*", start)) {
            var depth = 1
            var index = start + 2
            while (index < source.length && depth > 0) {
                when {
                    source.startsWith("/*", index) -> {
                        depth++
                        index += 2
                    }
                    source.startsWith("*/", index) -> {
                        depth--
                        index += 2
                    }
                    else -> index++
                }
            }
            return index
        }

        val delimiter = when {
            source.startsWith("\"\"\"", start) -> "\"\"\""
            source[start] == '"' -> "\""
            source[start] == '\'' -> "'"
            else -> return null
        }
        var index = start + delimiter.length
        if (delimiter == "\"\"\"") {
            val closing = source.indexOf(delimiter, index)
            return if (closing < 0) source.length else closing + delimiter.length
        }
        while (index < source.length) {
            when (source[index]) {
                '\\' -> index = (index + 2).coerceAtMost(source.length)
                delimiter[0] -> return index + 1
                else -> index++
            }
        }
        return source.length
    }

    private fun declaredStrings(file: File): Set<String> {
        val document = parse(file)
        val nodes = document.getElementsByTagName("string")
        val names = HashSet<String>()
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as? Element ?: continue
            names.add(element.getAttribute("name"))
        }
        return names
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

    /** Same upward walk as SkinContractTest, so either Gradle working directory resolves. */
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
}
