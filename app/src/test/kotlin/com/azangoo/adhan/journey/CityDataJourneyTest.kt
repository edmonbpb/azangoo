package com.azangoo.adhan.journey

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId
import java.util.Locale

/**
 * Journey: a user types a city name, taps a row, and the app computes prayer times for it.
 *
 * Every row the picker can show is a promise that this city has a usable time zone. A row with a
 * blank or unparsable zone does not crash anything: `ScheduleRepository.zone()` falls back to the
 * device's zone and the times are silently an hour or two out, which is exactly the failure the
 * clock card exists to catch after the fact. So the data itself is checked here.
 */
class CityDataJourneyTest {

    @Test
    fun everyPickerRowHasAUsableZoneAndPosition() {
        val rows = asset("cities.csv").readLines().filter { it.isNotBlank() }
        assertTrue("the bundled city table is empty", rows.size > 30_000)
        val problems = ArrayList<String>(0)
        val seen = HashSet<String>(rows.size)
        for ((index, line) in rows.withIndex()) {
            if (index == 0) continue
            val parts = line.split(',', limit = 7)
            val where = "cities.csv:${index + 1}"
            if (parts.size != 7) {
                problems += "$where has ${parts.size} fields: $line"
                continue
            }
            // Index access, not destructuring: Kotlin destructuring stops at five components.
            val name = parts[0]
            val country = parts[1]
            val code = parts[2]
            val lat = parts[3]
            val lon = parts[4]
            val elevation = parts[5]
            val zone = parts[6]
            if (name.isBlank()) problems += "$where has no name"
            if (country.isBlank()) problems += "$where ($name) has no country"
            if (code.trim().length !in 2..3) problems += "$where ($name) has country code '$code'"
            val latitude = lat.trim().toDoubleOrNull()
            val longitude = lon.trim().toDoubleOrNull()
            if (latitude == null || latitude !in -90.0..90.0) {
                problems += "$where ($name) has latitude '$lat'"
            }
            if (longitude == null || longitude !in -180.0..180.0) {
                problems += "$where ($name) has longitude '$lon'"
            }
            if (elevation.trim().toDoubleOrNull() == null) {
                problems += "$where ($name) has elevation '$elevation'"
            }
            val zoneId = runCatching { ZoneId.of(zone.trim()) }.getOrNull()
            if (zoneId == null) problems += "$where ($name) has no usable zone '$zone'"
            // The same name may legitimately exist in several countries, so identity is the triple.
            if (!seen.add("${name.lowercase(Locale.ROOT)}|$latitude|$longitude")) {
                problems += "$where ($name) is a duplicate row"
            }
        }
        assertTrue(
            "Some rows of the city table cannot be used (${problems.size} problems):\n" +
                problems.take(25).joinToString("\n"),
            problems.isEmpty()
        )
    }

    @Test
    fun thePersianNameTableDescribesRealCities() {
        val cites = asset("cities.csv").readLines()
            .drop(1)
            .filter { it.isNotBlank() }
            .map { it.split(',', limit = 7) }
            .filter { it.size == 7 }
            .map { it[0].trim() to it[2].trim() }
            .toSet()
        val problems = ArrayList<String>(0)
        val rows = asset("cities_fa.csv").readLines().filter { it.isNotBlank() }
        assertTrue("the Persian table is empty", rows.size > 100)
        if (!rows.first().startsWith("name,")) problems += "cities_fa.csv has no header: ${rows.first()}"
        for ((index, line) in rows.withIndex()) {
            if (index == 0) continue
            val parts = line.split(',', limit = 3)
            val where = "cities_fa.csv:${index + 1}"
            if (parts.size != 3) {
                problems += "$where has ${parts.size} fields: $line"
                continue
            }
            val (name, code, fa) = parts.map { it.trim() }
            if (name.isEmpty()) problems += "$where has no name"
            if (fa.isEmpty()) problems += "$where ($name) has no Persian name"
            if ((name to code) !in cites) {
                problems += "$where names '$name' ($code), which the city table does not contain"
            }
        }
        assertTrue(
            "The Persian name table cannot be used (${problems.size} problems):\n" +
                problems.take(25).joinToString("\n"),
            problems.isEmpty()
        )
    }

    private fun asset(name: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            for (candidate in listOf(File(dir, "src/main/assets/$name"), File(dir, "app/src/main/assets/$name"))) {
                if (candidate.isFile) return candidate
            }
            dir = dir.parentFile
        }
        throw AssertionError("could not locate src/main/assets/$name from ${File("").absolutePath}")
    }
}
