package com.azangoo.adhan.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Keeps the three occasion lists in step, the way CalendarText's doc comment promises:
 * every key in `assets/events.csv` must have a branch in [CalendarText]'s `when`, and every
 * string that [CalendarText] points at (`R.string.event_*`) must actually exist in the bundled
 * Persian resources. A rename or deletion in any one of the three now fails here instead of
 * silently blanking a row on the occasion card.
 *
 * Like [com.azangoo.adhan.data.CalendarEventsTest], the sources are read from disk so the whole
 * mapping can be cross-checked without needing the Android framework (unit tests get a stubbed
 * `R` class that returns 0 for everything).
 */
class CalendarTextTest {

    private val eventsCsv = File("src/main/assets/events.csv")
    private val calendarTextKt =
        File("src/main/kotlin/com/azangoo/adhan/ui/CalendarText.kt")
    private val faStringsXml = File("src/main/res/values-fa/strings.xml")

    /** Column 4 (`key`) of every non-blank CSV row after the header. */
    private fun csvKeys(): List<String> {
        assertTrue("${eventsCsv.path} is missing", eventsCsv.isFile)
        return eventsCsv.readLines().drop(1).mapNotNull { line ->
            if (line.isBlank()) null else line.split(",")[3]
        }
    }

    /** The `"key" -> R.string.key` arm keys inside CalendarText's `when`. */
    private fun mappedKeys(): List<String> {
        assertTrue("${calendarTextKt.path} is missing", calendarTextKt.isFile)
        val source = calendarTextKt.readText()
        return Regex("\"([^\"]+)\"\\s*->\\s*R\\.string\\.")
            .findAll(source)
            .map { it.groupValues[1] }
            .toList()
    }

    /** The `R.string.<name>` identifiers CalendarText references. */
    private fun referencedResources(): List<String> {
        val source = calendarTextKt.readText()
        return Regex("\\sR\\.string\\.([A-Za-z0-9_]+)")
            .findAll(source)
            .map { it.groupValues[1] }
            .toList()
    }

    /** `<string name="...">` names in the bundled Persian resources. */
    private fun resourceNames(): List<String> {
        assertTrue("${faStringsXml.path} is missing", faStringsXml.isFile)
        return Regex("<string name=\"([^\"]+)\"")
            .findAll(faStringsXml.readText())
            .map { it.groupValues[1] }
            .toList()
    }

    @Test
    fun everyCsvKeyHasACalendarTextBranch() {
        val missing = csvKeys().toSet() - mappedKeys().toSet()
        assertTrue(
            "keys in events.csv with no matching branch in CalendarText.kt:\n" +
                missing.sorted().joinToString("\n") +
                "\nAdd a `\"key\" -> R.string.key` arm (and the resource) for each.",
            missing.isEmpty()
        )
    }

    @Test
    fun everyReferencedResourceExistsInThePersianStrings() {
        val resourceSet = resourceNames().toSet()
        val missing = referencedResources().toSet() - resourceSet
        assertTrue(
            "R.string resources referenced by CalendarText.kt but missing from " +
                "values-fa/strings.xml:\n" + missing.sorted().joinToString("\n"),
            missing.isEmpty()
        )
    }

    @Test
    fun mappedKeysPointAtSameNamedResources() {
        val arms = mappedKeys().toSet()
        val refs = referencedResources().toSet()
        assertEquals(
            "every `\"key\" -> R.string.key` arm must use the same name on both sides",
            arms,
            refs
        )
    }

    @Test
    fun everyMappedKeyIsReachableFromTheData() {
        val reachable = csvKeys().toSet()
        val orphan = mappedKeys().toSet() - reachable
        assertTrue(
            "CalendarText.kt maps occasion keys that have no row in events.csv, so the branch can " +
                "never fire. Either add the CSV row or drop the dead arm:\n" +
                orphan.sorted().joinToString("\n"),
            orphan.isEmpty()
        )
    }

    @Test
    fun noDuplicateCsvKeys() {
        val keys = csvKeys()
        assertEquals("duplicate keys in events.csv", keys.size, keys.toSet().size)
    }
}
