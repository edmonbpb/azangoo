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
 * A size in `sp` grows with the text-size step; a size in `dp` does not. So an element that names its
 * own `android:textSize` and also pins a fixed `android:layout_height` is a box that is measured at one
 * step and filled at another. At the largest step the Persian descenders (`ج ی ق`) are the first thing
 * cut, and nothing warns about it: the screen builds, the text is simply cropped.
 *
 * The contract allows fixed heights for things that are not text - the 240dp compass dial, icons,
 * progress bars - because those must not scale with the text. It forbids them only where the element
 * wraps its own text, and that is exactly the rule checked below.
 *
 * So the gate is: a text element sizes its height by `wrap_content`, `match_parent`, or not at all.
 * Adding a new row that pins text into a fixed box now fails here instead of waiting for someone to
 * notice a clipped letter on a phone.
 */
class LargeTextLayoutTest {

    // The whole point: no element may put its own text into a fixed-height box.
    @Test
    fun textElementsDoNotPinAFixedHeight() {
        val offenders = LinkedHashMap<String, List<String>>()
        for (file in layoutFiles()) {
            val document = parse(file)
            val nodes = document.getElementsByTagName("*")
            val pinned = ArrayList<String>()
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as? Element ?: continue
                // Only elements that wrap text of their own are in scope; a dial or a bar is not.
                if (!element.hasAttributeNS(ANDROID, "textSize")) continue
                if (!element.hasAttributeNS(ANDROID, "layout_height")) continue
                val height = element.getAttributeNS(ANDROID, "layout_height")
                if (height == "wrap_content" || height == "match_parent") continue
                val id = element.getAttributeNS(ANDROID, "id")
                val name = if (id.isEmpty()) "<${element.tagName} without id>" else id
                pinned.add("$name (${element.tagName}) has layout_height=$height")
            }
            if (pinned.isNotEmpty()) offenders[file.name] = pinned
        }
        assertTrue(
            "These elements declare android:textSize but pin a fixed android:layout_height, so their " +
                "text is clipped at the largest text step. Use wrap_content with minHeight instead: $offenders",
            offenders.isEmpty()
        )
    }

    private fun layoutFiles(): List<File> =
        (locate("src/main/res/layout").listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".xml") }
            .sortedBy { it.name }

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

    companion object {
        private const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
