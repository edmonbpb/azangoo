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
 * `SoundResolver.bundledResId`, and a file in `res/raw`. Miss the resolver row and the picker shows
 * a name whose preview plays nothing; miss the picker entry and the file rides in the APK invisible.
 * Neither is a compile error, and neither shows up until someone taps the row on a phone.
 *
 * The shipped set is the 26 bundled Sibseiah MP3s plus `chime` and `beep`. MP3 files are shipped
 * as-is (they were previously transcoded to OGG; the owner chose to keep them as the supplied MP3s).
 * The three-part rule is checked against 28 files.
 *
 * The source tree is read as text and XML on the JVM - no Android classes, no resource ids - so the
 * check runs on the same machine that edits the files.
 */
class BundledSoundTest {

    // Bundled assets may ship as .ogg or .mp3.
    private fun assetSuffixes() = listOf(".ogg", ".mp3")

    private fun hasAsset(rawDir: File, asset: String): Boolean =
        assetSuffixes().any { suffix -> File(rawDir, asset + suffix).isFile }

    // The three-part rule the contract states: offered, resolvable, and present on disk.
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
            if (!hasAsset(rawDir, asset)) {
                offenders.add("'$asset' is offered in bundledOptions but no res/raw/$asset.(ogg|mp3) exists")
            }
            if (target != null && !hasAsset(rawDir, target)) {
                offenders.add("bundledResId maps '$asset' to R.raw.$target but no res/raw/$target.(ogg|mp3) exists")
            }
        }
        assertTrue("Bundled sounds that cannot be played as offered: $offenders", offenders.isEmpty())
    }

    // Nothing may ride in the APK without a picker row: a file no option names is dead weight.
    @Test
    fun everyShippedSoundIsOfferedInThePicker() {
        val catalog = catalog()
        val rawDir = locate("src/main/res/raw")
        val shipped = (rawDir.listFiles() ?: emptyArray())
            .filter { it.isFile && assetSuffixes().any { s -> it.name.endsWith(s) } }
            .map { it.name.substringBeforeLast('.') }
            .sorted()
        assertTrue("No .ogg/.mp3 file found in res/raw; the resource directory parse is broken", shipped.isNotEmpty())

        val offered = catalog.offeredAssets
        val nonOptions = shipped.filter { it !in offered }
        assertTrue(
            "These res/raw files are not offered in SoundSpec.bundledOptions, so the user can never " +
                "choose them: $nonOptions",
            nonOptions.isEmpty()
        )
        assertEquals(
            "The shipped set is the 26 Sibseiah MP3s plus chime and beep; res/raw holds: $shipped",
            listOf(
                "azan_sib_01", "azan_sib_02", "azan_sib_03", "azan_sib_04",
                "azan_sib_05", "azan_sib_06", "azan_sib_07", "azan_sib_08",
                "azan_sib_09", "azan_sib_10", "azan_sib_11", "azan_sib_12",
                "azan_sib_13", "azan_sib_14", "azan_sib_15", "azan_sib_16",
                "azan_sib_17", "azan_sib_18", "azan_sib_19", "azan_sib_20",
                "azan_sib_21", "azan_sib_22", "azan_sib_23", "azan_sib_24",
                "azan_sib_25", "azan_sib_26",
                "beep", "chime"
            ),
            shipped
        )
    }

    // Each viewer label referenced from code must exist in both languages, and every offered azan
    // asset must have a label entry so the picker never shows the generic "chosen by you" fallback.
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
            "SettingsActivity references no sound_azan_* string, so every recitation would fall " +
                "through to the 'chosen by you' label",
            used.isNotEmpty()
        )

        val offenders = ArrayList<String>()
        val catalog = catalog()
        for ((constant, asset) in catalog.assets) {
            if (!asset.startsWith("azan_")) continue
            if (constant !in catalog.options) continue
            if (!Regex("R\\.string\\.sound_$asset").containsMatchIn(settingsSource)) {
                offenders.add("$constant ('$asset') is offered in the picker but soundName has no " +
                    "label entry for it, so its row reads 'chosen by you'")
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

    // The shipped adhan set is MP3, not OGG (owner's choice). Assert the recitations are MP3 and no
    // stray OGG adhan rides along outside the options.
    @Test
    fun everyAstrayAdhanOggIsOffered() {
        val rawDir = locate("src/main/res/raw")
        val strayOgg = (rawDir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.startsWith("azan_") && it.name.endsWith(".ogg") }
            .map { it.name }
            .sorted()
        assertTrue(
            "Recitation OGGs should no longer ship; the set is MP3 now: $strayOgg",
            strayOgg.isEmpty()
        )
    }

    // A duplicate recording offered under two labels is a bug; every shipped file must be distinct.
    @Test
    fun noTwoShippedSoundsAreTheSameRecording() {
        val rawDir = locate("src/main/res/raw")
        val byDigest = LinkedHashMap<String, MutableList<String>>()
        (rawDir.listFiles() ?: emptyArray())
            .filter { it.isFile && assetSuffixes().any { s -> it.name.endsWith(s) } }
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
            "The 28 shipped sounds must all be distinct recordings",
            28,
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
