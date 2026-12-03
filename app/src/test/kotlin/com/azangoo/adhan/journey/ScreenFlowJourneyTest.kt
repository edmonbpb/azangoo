package com.azangoo.adhan.journey

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Journey: the user taps every button and every screen has to open.
 *
 * A nav tap that starts an undeclared Activity throws `ActivityNotFoundException`, a layout reference
 * to a string that was renamed drops the label, and a `?attr/az…` that no theme defines throws while
 * inflating. None of these fail to compile, so they are checked here as the screens are reached.
 */
class ScreenFlowJourneyTest {

    @Test
    fun everyScreenTheAppStartsIsDeclared() {
        val intents = locate("src/main/kotlin/com/azangoo/adhan/Intents.kt").readText()
        val packages = Regex("import com\\.azangoo\\.adhan\\.([a-z]+)\\.([A-Za-z0-9_]+)")
            .findAll(intents)
            .associate { it.groupValues[2] to "com.azangoo.adhan.${it.groupValues[1]}.${it.groupValues[2]}" }
        val started = Regex("Intent\\(\\s*[A-Za-z0-9_.]+\\s*,\\s*([A-Za-z0-9_]+)::class\\.java")
            .findAll(intents)
            .map { it.groupValues[1] }
            .toSet()
        val declared = declaredComponents()
        val missing = started.filter { it !in packages || packages[it] !in declared }
        assertTrue(
            "Intents.kt starts components the manifest does not declare: " +
                missing.joinToString { "${it} -> ${packages[it] ?: "no import"}" },
            missing.isEmpty()
        )
        assertTrue("Intents.kt starts no screen at all", started.size >= 8)
    }

    @Test
    fun everyDeclaredScreenHasAClass() {
        val missing = ArrayList<String>()
        for (name in declaredComponents()) {
            if (!name.startsWith("com.azangoo.adhan.")) continue
            val relative = name.removePrefix("com.azangoo.adhan.").replace('.', '/')
            val file = locate("src/main/kotlin/com/azangoo/adhan/$relative.kt")
            if (!file.isFile) missing += "$name has no $relative.kt"
        }
        assertTrue("the manifest declares classes that do not exist:\n" + missing.joinToString("\n"), missing.isEmpty())
    }

    @Test
    fun everyLayoutReferenceResolves() {
        val strings = names(locate("src/main/res/values/strings.xml"), "string")
        val attrs = names(locate("src/main/res/values/attrs.xml"), "attr")
        val drawableDirs = locate("src/main/res").listFiles().orEmpty()
            .filter { it.isDirectory && it.name.startsWith("drawable") }
        val problems = ArrayList<String>()

        for (file in locate("src/main/res/layout").listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".xml") }) {
            val text = file.readText()
            for (match in Regex("@string/([A-Za-z0-9_]+)").findAll(text)) {
                if (match.groupValues[1] !in strings) problems += "${file.name}: @string/${match.groupValues[1]} is not declared"
            }
            for (match in Regex("@drawable/([A-Za-z0-9_]+)").findAll(text)) {
                val name = match.groupValues[1]
                val found = drawableDirs.any { dir ->
                    dir.listFiles().orEmpty().any { it.isFile && it.name.substringBefore('.') == name }
                }
                if (!found) problems += "${file.name}: @drawable/$name does not exist"
            }
            for (match in Regex("\\?attr/(az[A-Za-z0-9_]+)").findAll(text)) {
                if (match.groupValues[1] !in attrs) problems += "${file.name}: ?attr/${match.groupValues[1]} is not declared"
            }
        }
        assertTrue(
            "layouts reference resources that do not exist:\n" + problems.take(25).joinToString("\n"),
            problems.isEmpty()
        )
    }

    /** Every component the manifest declares, as fully-qualified class names. */
    private fun declaredComponents(): Set<String> {
        val document = parse(locate("src/main/AndroidManifest.xml"))
        val out = HashSet<String>()
        for (tag in listOf("activity", "service", "receiver", "provider")) {
            val nodes = document.getElementsByTagName(tag)
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as? Element ?: continue
                val name = element.getAttributeNS(ANDROID, "name")
                if (name.startsWith(".")) out += "com.azangoo.adhan$name"
                else if (name.startsWith("com.azangoo.adhan")) out += name
            }
        }
        return out
    }

    private fun names(file: File, tag: String): Set<String> {
        val document = parse(file)
        val nodes = document.getElementsByTagName(tag)
        return (0 until nodes.length)
            .mapNotNull { nodes.item(it) as? Element }
            .mapNotNull { it.getAttribute("name").takeIf { name -> name.isNotEmpty() } }
            .toSet()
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
            for (candidate in listOf(File(dir, suffix), File(dir, "app/$suffix"))) {
                if (candidate.exists()) return candidate
            }
            dir = dir.parentFile
        }
        throw AssertionError("could not locate $suffix from ${File("").absolutePath}")
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
