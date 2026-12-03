package com.azangoo.adhan.journey

import com.azangoo.adhan.data.CalendarEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Journey: the user opens the calendar and reads "4 days until Student Day (16 Azar)".
 *
 * Every row here is a line the calendar may print. A row whose key has no string renders as nothing
 * (the code hides it), a row on day 31 of a 30-day month never fires, and a duplicate key on the same
 * day prints the same event twice.
 */
class EventsDataJourneyTest {

    @Test
    fun everyShippedOccasionCanBeShown() {
        val text = locate("src/main/assets/events.csv").readText()
        val lines = text.lines().filter { it.isNotBlank() }
        val parsed = CalendarEvents.parse(text)
        val problems = ArrayList<String>(0)
        val english = stringNames(locate("src/main/res/values/strings.xml"))
        val persian = stringNames(locate("src/main/res/values-fa/strings.xml"))
        val seen = HashSet<String>()

        // A malformed row is skipped silently by the parser, so the count is the only witness.
        if (parsed.size != lines.size - 1) {
            problems += "the parser kept ${parsed.size} of ${lines.size - 1} rows"
        }
        for ((index, line) in lines.withIndex()) {
            if (index == 0) continue
            val where = "events.csv:${index + 1}"
            val parts = line.split(',').map { it.trim() }
            if (parts.size != 5) {
                problems += "$where has ${parts.size} fields"
                continue
            }
            val (kind, month, day, key, holiday) = parts
            if (kind != "jalali" && kind != "hijri") problems += "$where has kind '$kind'"
            val monthNumber = month.toIntOrNull()
            val dayNumber = day.toIntOrNull()
            if (monthNumber == null || monthNumber !in 1..12) problems += "$where has month '$month'"
            if (dayNumber == null || dayNumber !in 1..31) problems += "$where has day '$day'"
            if (key !in english) problems += "$where key '$key' has no English string"
            if (key !in persian) problems += "$where key '$key' has no Persian string"
            if (holiday != "true" && holiday != "false") problems += "$where has holiday '$holiday'"
            if (monthNumber != null && dayNumber != null) {
                val longest = if (kind == "jalali" && monthNumber <= 6) 31 else 30
                if (dayNumber > longest) {
                    problems += "$where is $kind month $monthNumber day $dayNumber, which never exists"
                }
            }
            if (!seen.add("$kind|$month|$day|$key")) problems += "$where repeats $kind $month/$day $key"
        }
        assertEquals(
            "the parser dropped rows:\n" + problems.joinToString("\n"),
            emptyList<String>(), problems.filter { it.startsWith("the parser") }
        )
        assertTrue(
            "some shipped occasion cannot be shown (${problems.size} problems):\n" +
                problems.take(20).joinToString("\n"),
            problems.isEmpty()
        )
    }

    private fun stringNames(file: File): Set<String> {
        val text = file.readText()
        return Regex("<string name=\"([^\"]+)\"").findAll(text).map { it.groupValues[1] }.toSet()
    }

    private fun locate(relative: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            for (candidate in listOf(File(dir, relative), File(dir, "app/$relative"))) {
                if (candidate.isFile) return candidate
            }
            dir = dir.parentFile
        }
        throw AssertionError("could not locate $relative from ${File("").absolutePath}")
    }
}
