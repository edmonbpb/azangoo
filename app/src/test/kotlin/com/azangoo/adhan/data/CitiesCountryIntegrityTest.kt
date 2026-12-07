package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Structural integrity of the offline gazetteer's country column, read straight from the tracked
 * asset (same upward walk from the Gradle working directory as the other asset tests).
 *
 * The onboarding city step groups cities by [CountryIndex] over this column, and the country-name
 * fallback and the wizard's 244-item list both assume the file is clean, so a corruption here would
 * surface in the onboarding flow rather than in the daily prayer calculation. Checked directly.
 */
class CitiesCountryIntegrityTest {

    private val file: File = assets("cities.csv")

    @Test
    fun theGazetteerHasTheExpectedRowCountAndCountryShape() {
        val lines = file.readLines().drop(1).filter { it.isNotBlank() }
        // 34148 data rows behind a header line.
        assertEquals("data rows in cities.csv", 34148, lines.size)

        val codes = lines.map { line -> line.split(",", limit = 7)[2] }
        val distinct = codes.toSet()
        assertEquals("distinct countryCode values", 244, distinct.size)
        assertTrue("every country code is 2-3 chars", distinct.all { it.length in 2..3 })
        // The non-empty, well-formed invariant matters more than the exact letter case.
        assertTrue("every country code is non-blank", distinct.none { it.isBlank() })
    }

    @Test
    fun everyDataRowCarriesAllSevenGazetteerColumns() {
        val lines = file.readLines().drop(1).filter { it.isNotBlank() }
        val malformed = lines.filter { it.split(",", limit = 7).size < 7 }
        assertEquals("rows missing one of the seven columns (name, country, code, lat, lng, elevation, tz)",
            emptyList<String>(), malformed)
    }

    private fun assets(name: String): File {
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
