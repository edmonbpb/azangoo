package com.azangoo.adhan.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Why this is a test and not a checklist
 *
 * A bundled sound needs three things to reach the user: a constant in `bundledOptions`, a row in
 * `SoundResolver.bundledResId`, and a `<name>.ogg` in `res/raw`. Miss the row and the picker shows a
 * name whose preview plays nothing; miss the picker entry and the file rides in the APK invisible.
 * Neither is a compile error, and neither shows up until someone taps the row on a phone.
 * The one exception is the Sib set ("azan_sib"): it resolves through its own random-selection
 * branch in `SoundResolver.bundledResId` and its tracked fallback `azan_sib_01`, so it is checked
 * by branch presence plus fallback file rather than by a table row.
 *
 * The source tree is read as text and XML on the JVM - no Android classes, no resource ids - so the
 * check runs on the same machine that edits the files.
 */
class BundledSoundTest {

    // The same three-part rule the contract states: row present, row's asset on disk, file offered.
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
            if (asset == "azan_sib") {
                // The Sib collection is resolved through its own branch in SoundResolver.bundledResId:
                // a random azan_sib_NN picked with getIdentifier, falling back to R.raw.azan_sib_01.
                // Its files are .mp3 and only azan_sib_01 is tracked in git, so the tracked fallback
                // file is what this check pins.
                if (!Regex("value\\s*==\\s*\"azan_sib\"").containsMatchIn(catalog.source)) {
                    offenders.add("'azan_sib' is offered in bundledOptions but SoundResolver.bundledResId " +
                        "lost its random-selection branch, so selecting it would play nothing")
                }
                if (!File(rawDir, "azan_sib_01.mp3").isFile && !File(rawDir, "azan_sib_01.ogg").isFile) {
                    offenders.add("'azan_sib' resolves through the tracked fallback azan_sib_01 but " +
                        "res/raw/azan_sib_01.(mp3|ogg) does not exist, so selecting it would play nothing")
                }
                continue
            }
            val target = catalog.rows[asset]
            if (target == null) {
                offenders.add("'$asset' is offered in bundledOptions but SoundResolver.bundledResId " +
                    "has no \"$asset\" to R.raw row, so selecting it would play nothing")
                continue
            }
            if (!File(rawDir, "$asset.ogg").isFile) {
                offenders.add("'$asset' is offered in bundledOptions but res/raw/$asset.ogg does not exist")
            }
            if (!File(rawDir, "$target.ogg").isFile) {
                offenders.add("bundledResId maps '$asset' to R.raw.$target but res/raw/$target.ogg does not exist")
            }
        }
        assertTrue("Bundled sounds that cannot be played as offered: $offenders", offenders.isEmpty())
    }

    // A file shipped in res/raw with nobody able to pick it is a dead megabyte in the APK.
    @Test
    fun everyAzanFileIsOfferedInThePicker() {
        val catalog = catalog()
        val rawDir = locate("src/main/res/raw")
        val shipped = (rawDir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.startsWith("azan_") && it.name.endsWith(".ogg") }
            .map { it.name.removeSuffix(".ogg") }
            .sorted()
        assertTrue("No azan_*.ogg file found in res/raw; the resource directory parse is broken", shipped.isNotEmpty())

        val offered = catalog.options.mapNotNull { catalog.assets[it] }.toSet()
        val orphans = shipped.filter { it !in offered }
        assertTrue(
            "These res/raw files start with azan_ but are not offered in SoundSpec.bundledOptions, " +
                "so the user can never choose them: $orphans",
            orphans.isEmpty()
        )
    }

    // A branch that points at a name missing from one language shows a raw key or crashes on lookup;
    // an azan asset with no branch at all is listed as "chosen by you" and hides whose voice it is.
    @Test
    fun everyAzanLabelUsedBySettingsExistsInBothLanguages() {
        val settingsSource = locate("src/main/kotlin/com/azangoo/adhan/ui/SettingsActivity.kt").readText()
        val used = Regex("R\\.string\\.(sound_azan_[A-Za-z0-9_]+)")
            .findAll(settingsSource)
            .map { it.groupValues[1] }
            .distinct()
            .sorted()
            .toList()
        assertTrue(
            "SettingsActivity.soundName references no sound_azan_* string, so the four new muezzins " +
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

    // ---- source parsing ---------------------------------------------------------------------------

    private data class Catalog(
        /** Identifiers listed inside `val bundledOptions = listOf(...)`, in source order. */
        val options: List<String>,
        /** Constant name -> the `bundled:<asset>` value it carries. */
        val assets: Map<String, String>,
        /** Asset key -> the `R.raw.<name>` target of its row in `bundledResId`. */
        val rows: Map<String, String>,
        /** The already-read text of SoundSpec.kt, so branch checks need no second file read. */
        val source: String
    )

    private fun catalog(): Catalog {
        val source = locate("src/main/kotlin/com/azangoo/adhan/data/SoundSpec.kt").readText()

        val assets = Regex("val\\s+\\w+\\s*=\\s*SoundSpec\\(Kind\\.BUNDLED,\\s*\"([^\"]+)\"\\)")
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

        val options = Regex("val\\s+bundledOptions\\s*=\\s*listOf\\(([^)]*)\\)")
            .find(source)?.groupValues?.get(1)
            ?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?: emptyList()
        assertTrue(
            "Could not read `val bundledOptions = listOf(...)` from SoundSpec.kt; the source parse is broken",
            options.isNotEmpty()
        )

        val table = Regex("val\\s+table\\s*=\\s*mapOf\\(([^)]*)\\)")
            .find(source)?.groupValues?.get(1)
            ?: throw AssertionError("Could not read the `val table = mapOf(...)` block in SoundResolver.bundledResId")
        val rows = Regex("\"([^\"]+)\"\\s+to\\s+com\\.azangoo\\.adhan\\.R\\.raw\\.([A-Za-z0-9_]+)")
            .findAll(table)
            .associate { it.groupValues[1] to it.groupValues[2] }

        return Catalog(options, assets, rows, source)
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
