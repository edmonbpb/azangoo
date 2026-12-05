package com.azangoo.adhan.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Why this test exists
 *
 * A missing or broken translation is the highest-probability failure mode in this app, and it is
 * the one failure mode that nothing else in the build reports. If a key is deleted from
 * values-fa/strings.xml, or a key added to values/strings.xml is never translated, or a Persian
 * string swaps its two format arguments, then:
 *
 *   - `R.string.the_key` still resolves, so there is no compile error;
 *   - this module sets `lint { abortOnError = false }`, so there is no lint failure either;
 *   - at runtime the user simply sees the English text - or, worse, a correct-looking Persian
 *     sentence with its arguments in the wrong order - and nothing appears in logcat.
 *
 * So the check has to be an explicit test. This one compares every values-XX/strings.xml against
 * the base file: same keys in both directions, no duplicate names, identical ordered format
 * specifiers, and a values-XX folder for every tag the language picker offers (and no folder for a
 * tag it does not).
 *
 * Parsing is done with the JDK's own javax.xml.parsers - this module has only junit:junit:4.13.2
 * on the test classpath and no Robolectric, and adding a dependency is not worth a file read.
 */
class StringParityTest {

    // ---- a. key parity, both directions -----------------------------------------------------------

    @Test
    fun everyLocaleTranslatesEveryTranslatableKey() {
        val base = readStrings(BASE_STRINGS)
        val expected = base.filter { it.translatable }.map { it.name }.toSortedSet()
        assertTrue(
            "Base values/strings.xml declares no translatable <string>; nothing to check",
            expected.isNotEmpty()
        )

        for (locale in localeStringsFiles()) {
            val actual = readStrings(locale.second).map { it.name }.toSortedSet()
            val label = relative(locale.second)

            val missing = expected.toList() - actual.toList()
            assertEquals("$label is missing key(s) that values/strings.xml declares: $missing", emptyList<String>(), missing)

            val extra = actual.toList() - expected.toList()
            assertEquals("$label has key(s) values/strings.xml does not declare: $extra", emptyList<String>(), extra)
        }
    }

    /**
     * The six selectable header-box layouts (Task 1 of the header-band-layouts feature) must ship a
     * description string in both locales. Task 2 wires the picker to these names, so a missing key
     * here would compile fine in one language and silently fall back to English in the other. This
     * is a lightweight name-presence check; the format-specifier and full key-parity checks above
     * keep covering the rest.
     */
    @Test
    fun headerStyleDescriptionsExistInBothLocales() {
        val baseText = locate("src/main/res/values/strings.xml").readText()
        val faText = locate("src/main/res/values-fa/strings.xml").readText()
        val keys = listOf(
            "header_section_hint", "header_center", "header_spread", "header_chips",
            "header_columns", "header_trio", "header_glass"
        )
        for (key in keys) {
            val pattern = Regex("<string name=\"$key\">")
            assertTrue("values/strings.xml lacks <string name=\"$key\">", baseText.contains(pattern))
            assertTrue("values-fa/strings.xml lacks <string name=\"$key\">", faText.contains(pattern))
        }
    }

    // ---- b. no duplicate names ---------------------------------------------------------------------

    @Test
    fun noDuplicateStringNames() {
        for (file in allStringsFiles()) {
            val counts = readStrings(file).groupBy { it.name }.filterValues { it.size > 1 }
            assertTrue(
                "${relative(file)} declares duplicate <string name>: ${counts.mapValues { it.value.size }}",
                counts.isEmpty()
            )
        }
    }

    // ---- c. format specifiers, in order -----------------------------------------------------------

    @Test
    fun formatSpecifiersMatchTheBaseFileInOrder() {
        val base = readStrings(BASE_STRINGS).associate { it.name to it.text }
        for (locale in localeStringsFiles()) {
            val label = relative(locale.second)
            for (entry in readStrings(locale.second)) {
                val reference = base[entry.name] ?: continue  // covered by the key-parity test
                val expected = formatSpecifiers(reference)
                val actual = formatSpecifiers(entry.text)
                assertEquals(
                    "$label: format specifiers of \"${entry.name}\" differ from values/strings.xml " +
                        "(expected $expected in that order, found $actual in that order)",
                    expected,
                    actual
                )
            }
        }
    }

    // ---- d. folders <-> App.languageTags() ----------------------------------------------------------

    /**
     * Reads the tag list out of App.kt's source rather than calling `App.languageTags()`.
     *
     * `App` extends `android.app.Application` and the method returns `R.string.*` fields, so
     * calling it from a plain JUnit test would need the Android runtime this module deliberately
     * does not have (no Robolectric, no androidTest source set, `returnDefaultValues` unset).
     * The declaration is a literal `listOf(...)`, so parsing it checks the same source of truth
     * without needing one.
     */
    @Test
    fun everyOfferedLanguageHasAFolderAndEveryFolderIsOffered() {
        val declared = declaredLanguageTags().filter { it.isNotBlank() }
        assertTrue("App.languageTags() offers no explicit language tag at all", declared.isNotEmpty())

        // The base values/ directory IS English: values/strings.xml holds the English text and
        // App.languageTags() offers "en" for it. Every other tag needs its own values-XX folder.
        // values-night and friends carry no strings.xml, so they are not locales and are skipped.
        val folders = mutableSetOf(BASE_TAG)
        for (locale in localeStringsFiles()) folders.add(locale.first)

        val withoutFolder = declared.filter { it !in folders }
        assertTrue(
            "App.languageTags() offers tag(s) with no res folder: $withoutFolder " +
                "(folders on disk: $folders, base values/ counts as \"$BASE_TAG\")",
            withoutFolder.isEmpty()
        )

        val withoutTag = folders.filter { it !in declared }
        assertTrue(
            "res folder(s) present for a tag App.languageTags() does not offer: $withoutTag " +
                "(declared tags: $declared)",
            withoutTag.isEmpty()
        )
    }

    /**
     * A locale added to App.languageTags() and given a values-XX folder is still silently stripped
     * from the APK unless app/build.gradle.kts also lists it in `resourceConfigurations`. AAPT drops
     * the resources, the build passes, the picker offers the language, and every screen falls back to
     * English. Nothing else in the build reports it, which is why it is asserted here.
     */
    @Test
    fun gradleResourceConfigurationsMatchTheLocalesOnDisk() {
        val moduleDir = resRoot().parentFile.parentFile.parentFile
        val buildFile = File(moduleDir, "build.gradle.kts")
        assertTrue("build.gradle.kts not found at ${buildFile.path}", buildFile.isFile)

        val line = buildFile.readLines().firstOrNull { it.contains("resourceConfigurations") }
        assertTrue(
            "app/build.gradle.kts no longer declares resourceConfigurations; the build will keep " +
                "every library's translations and this app can drift from its own folder list",
            line != null
        )
        val configured = QUOTED.findAll(line!!).map { it.groupValues[1] }.toList()
        assertTrue(
            "could not read the locale list out of: ${line.trim()}",
            configured.isNotEmpty()
        )

        val folders = mutableSetOf(BASE_TAG)
        for (locale in localeStringsFiles()) folders.add(locale.first)

        val dropped = folders.filter { it !in configured }
        assertTrue(
            "res folder(s) exist but build.gradle.kts resourceConfigurations omits $dropped, so " +
                "AAPT will strip them and the UI will silently stay English: ${line.trim()}",
            dropped.isEmpty()
        )

        val phantom = configured.filter { it !in folders }
        assertTrue(
            "build.gradle.kts resourceConfigurations lists $phantom with no res folder; harmless " +
                "but it hides the fact that the locale was never translated",
            phantom.isEmpty()
        )
    }

    // ---- helpers -----------------------------------------------------------------------------------

    private data class StringEntry(val name: String, val translatable: Boolean, val text: String)

    /**
     * The Gradle unit-test task for this module runs with the module directory (app/) as its
     * working directory, so src/main/res sits directly underneath it. Walking up from there also
     * covers an IDE or CI runner started at the repository root. If nothing matches, the failure
     * names every path that was tried instead of throwing a bare FileNotFoundException.
     */
    private fun locate(suffix: String): File {
        val tried = ArrayList<String>()
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, suffix)
            tried.add(direct.path)
            if (direct.isFile) return direct
            val nested = File(dir, "app/$suffix")
            tried.add(nested.path)
            if (nested.isFile) return nested
            dir = dir.parentFile
        }
        throw AssertionError(
            "Could not locate $suffix. Working directory is ${File("").absolutePath}; " +
                "tried: ${tried.joinToString()}"
        )
    }

    private fun resRoot(): File = locate("src/main/res/values/strings.xml").parentFile.parentFile

    private fun relative(file: File): String = file.path.replace('\\', '/')

    private val BASE_STRINGS: File get() = locate("src/main/res/values/strings.xml")

    private fun allStringsFiles(): List<File> =
        listOf(BASE_STRINGS) + localeStringsFiles().map { it.second }

    /** Locale name ("fa") to its strings.xml. Only values-* folders that actually hold one. */
    private fun localeStringsFiles(): List<Pair<String, File>> {
        val root = resRoot()
        val found = ArrayList<Pair<String, File>>()
        val children: Array<File> = root.listFiles() ?: emptyArray()
        for (dir in children.sortedBy { it.name }) {
            if (!dir.isDirectory) continue
            if (!dir.name.startsWith("values-")) continue
            val strings = File(dir, "strings.xml")
            if (strings.isFile) found.add(dir.name.removePrefix("values-") to strings)
        }
        return found
    }

    private fun declaredLanguageTags(): List<String> {
        val source = locate("src/main/kotlin/com/azangoo/adhan/App.kt").readText()
        val lines = source.lines()
        val start = lines.indexOfFirst { it.contains("fun languageTags()") }
        if (start < 0) {
            throw AssertionError("App.kt no longer declares fun languageTags(); update this test")
        }
        val row = Regex("^\"([^\"]*)\"\\s+to\\s+R\\.string\\.")
        val tags = ArrayList<String>()
        for (index in start until lines.size) {
            val trimmed = lines[index].trim()
            if (trimmed.startsWith(")")) break
            val match = row.find(trimmed) ?: continue
            tags.add(match.groupValues[1])
        }
        if (tags.isEmpty()) {
            throw AssertionError(
                "Found fun languageTags() in App.kt but read no \"tag\" to R.string.* rows from it; " +
                    "update this test"
            )
        }
        return tags
    }

    private fun readStrings(file: File): List<StringEntry> {
        val factory = DocumentBuilderFactory.newInstance()
        // Local resource files, but keep the parser locked down anyway.
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false

        val document = factory.newDocumentBuilder().parse(file)
        val children = document.documentElement.childNodes
        val entries = ArrayList<StringEntry>()
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val element = node as Element
            if (element.tagName != "string") continue
            entries.add(
                StringEntry(
                    name = element.getAttribute("name"),
                    translatable = element.getAttribute("translatable") != "false",
                    text = element.textContent ?: ""
                )
            )
        }
        return entries
    }

    /**
     * Ordered list of the format specifiers in a string, e.g. "%1$s in %2$s" -> [%1$s, %2$s].
     *
     * Order is the whole point: comparing the sets would let "%1$s in %2$s" and "%2$s in %1$s"
     * pass, which is exactly the swap that produces a fluent but wrong sentence.
     */
    private fun formatSpecifiers(text: String): List<String> = FORMAT_SPECIFIER.findAll(text).map { it.value }.toList()

    companion object {
        /** The base values/ folder holds English, which App.languageTags() offers as "en". */
        private const val BASE_TAG = "en"

        /** %[argument_index$][flags][width][.precision]conversion, plus %% for a literal percent. */
        private val FORMAT_SPECIFIER =
            Regex("%(?:\\d+\\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?(?:[tT])?[bBhHsSdoxXeEfgGaAcCnfFp%]")

        /** A double-quoted token, e.g. the "en" and "fa" in resourceConfigurations += listOf("en", "fa"). */
        private val QUOTED = Regex("\"([^\"]+)\"")
    }
}
