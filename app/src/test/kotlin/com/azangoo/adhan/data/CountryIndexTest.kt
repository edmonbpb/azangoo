package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the pure country index used by the onboarding city step.
 *
 * [CountryIndex] is Context-free, so this runs on a plain JVM. The localised name is injected, so
 * the fallback rule (blank/equal-to-code -> the city's Latin country name) is checked with a
 * hand-built lookup instead of relying on the machine's CLDR, which differs from a device's ICU.
 * The Persian name is injected the same way wherever it is asserted, so those tests stay
 * deterministic too.
 */
class CountryIndexTest {

    private val cities: List<City> = readCities()

    @Test
    fun countriesAreDistinctAndAll244ArePresent() {
        val entries = CountryIndex(cities).countryEntries()
        val codes = entries.map { it.code }
        assertEquals("there are 244 country codes in the gazetteer", 244, codes.size)
        assertEquals("no duplicate codes", codes.size, codes.toSet().size)
        // Every code in the file must be offered, not just a first page of them.
        assertEquals(
            "every CSV country code appears in the picker",
            cities.map { it.countryCode }.filter { it.isNotEmpty() }.toSet(),
            codes.toSet()
        )
    }

    @Test
    fun countriesAreSortedAlphabeticallyInTheDefaultLocale() {
        val names = CountryIndex(cities).countryEntries().map { it.name }
        val collator = java.text.Collator.getInstance(java.util.Locale.getDefault())
        val sorted = names.sortedWith { a, b -> collator.compare(a, b) }
        assertEquals("country names are sorted for browsing", sorted, names)
    }

    @Test
    fun citiesInReturnsOnlyThatCountryTheCountry() {
        val index = CountryIndex(cities)
        val iran = index.citiesIn("IR")
        assertFalse("Iran has cities", iran.isEmpty())
        assertTrue("every IR city has code IR", iran.all { it.countryCode == "IR" })
        // A country the app never ships must yield nothing, not a TableFlip.
        assertTrue(index.citiesIn("ZZ").isEmpty())
    }

    @Test
    fun blankDisplayNameFallsBackToTheLatinCsvCountryName() {
        val index = CountryIndex(cities, displayName = { _, _ -> "" })
        val tehransCountry = cities.first { it.countryCode == "IR" }.country
        val entry = index.countryEntries().first { it.code == "IR" }
        assertEquals("IR should fall back to its Latin CSV name when localised name is blank", tehransCountry, entry.name)
    }

    @Test
    fun codeLikeDisplayNameFallsBackToTheLatinCsvCountryName() {
        val index = CountryIndex(cities, displayName = { code, _ -> code }) // a lookup that echoes the code
        val tehransCountry = cities.first { it.countryCode == "IR" }.country
        val entry = index.countryEntries().first { it.code == "IR" }
        assertEquals("a name equal to the code is treated as missing", tehransCountry, entry.name)
    }

    @Test
    fun everyEntryKeepsItsLatinNameForCrossScriptSearch() {
        val index = CountryIndex(
            cities,
            displayName = { _, _ -> "نمایش" },
            alternateName = { _, _ -> "چین" }
        )
        val china = index.countryEntries().first { it.code == "CN" }
        assertEquals("localised name is shown", "نمایش", china.name)
        assertEquals("the gazetteer's Latin name is kept for search", "China", china.latin)
        assertEquals("the Persian name is kept for search", "چین", china.persian)
    }

    @Test
    fun aPersianQueryMatchesEvenWhenTheDisplayLanguageIsEnglish() {
        val index = CountryIndex(
            cities,
            displayName = { code, fallback -> fallback },   // English UI: display name == CSV English name
            alternateName = { _, _ -> "چین" }
        )
        val china = index.countryEntries().first { it.code == "CN" }
        assertFalse(
            "the English display name does not contain the Persian query",
            PersianText.matches(china.name, PersianText.fold("چین"))
        )
        assertTrue(
            "the Persian name carries the query in an English UI",
            PersianText.matches(china.persian, PersianText.fold("چين"))   // Arabic yeh, as copied keyboards emit
        )
    }

    @Test
    fun aLatinQueryFoldsOntoTheLatinNameAndAPersianQueryOntoTheDisplayName() {
        val index = CountryIndex(cities, displayName = { _, _ -> "چین" })
        val entry = index.countryEntries().first { it.code == "CN" }
        // Lowercase Latin, as typed on a keyboard, against the CSV's capitalised name.
        assertTrue("an English query matches the Latin name", PersianText.matches(entry.latin, PersianText.fold("china")))
        // The Arabic yeh a copied or legacy Persian name carries, against the display name's Farsi yeh.
        assertTrue(
            "a Persian query typed with Arabic letters matches the display name",
            PersianText.matches(entry.name, PersianText.fold("چين"))
        )
        assertFalse(
            "an unrelated query matches neither script",
            PersianText.matches(entry.name, PersianText.fold("ژاپن")) ||
                PersianText.matches(entry.latin, PersianText.fold("ژاپن"))
        )
    }

    // ---- support ------------------------------------------------------------------------------------

    private fun readCities(): List<City> {
        val file = assets("cities.csv")
        return file.readLines().drop(1).filter { it.isNotBlank() }.map { line ->
            val p = line.split(',', limit = 7)
            City(
                name = p[0],
                country = p[1],
                countryCode = p[2],
                latitude = p[3].toDouble(),
                longitude = p[4].toDouble(),
                elevation = p.getOrNull(5)?.toDoubleOrNull() ?: 0.0,
                timezoneId = p.getOrNull(6) ?: ""
            )
        }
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
