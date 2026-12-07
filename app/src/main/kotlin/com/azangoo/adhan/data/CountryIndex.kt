package com.azangoo.adhan.data

import java.text.Collator
import java.util.Locale

/**
 * A pure index over the already-loaded gazetteer [City] rows.
 *
 * Holds no `Context` on purpose: it is the layer an onboarding flow needs, and it is cheap enough to
 * build lazily on first use. The only Android-touching part is the country display-name resolution,
 * which is injected so the rest stays testable on a plain JVM and so a Persian user gets Persian
 * country names without a second file of 244 translations.
 */
class CountryIndex(
    cities: List<City>,
    private val displayName: (code: String, fallback: String) -> String =
        ::defaultDisplayName,
    private val sortLocale: Locale = Locale.getDefault()
) {

    /** A country: its two/three-letter code and the name shown to the user. */
    data class CountryEntry(val code: String, val name: String)

    private val all: List<City> = cities
    private val ordered = LinkedHashMap<String, String>()
    private val byCodeCache = HashMap<String, List<City>>()
    private var entriesCache: List<CountryEntry>? = null

    init {
        for (city in cities) {
            val code = city.countryCode
            if (code.isEmpty() || code in ordered) continue
            ordered[code] = city.country
        }
    }

    /**
     * Distinct countries, each name localised, ordered alphabetically in the user's language. The
     * gazetteer's own order is by row count, so Iran sits 24th and the last hundred countries never
     * appear without a search; sorting makes the list browsable. The fallback rule lives here rather
     * than only in [defaultDisplayName] so an injected lookup (the app's own one included) cannot
     * leak a blank name or a bare code into the picker. Built once, because the picker redraws this
     * list on every keystroke and each lookup resolves a locale country name.
     */
    fun countryEntries(): List<CountryEntry> = entriesCache ?: run {
        val list = ArrayList<CountryEntry>(ordered.size)
        for ((code, csvName) in ordered) {
            val resolved = displayName(code, csvName)
                .takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
            list.add(CountryEntry(code, resolved ?: csvName))
        }
        val collator = Collator.getInstance(sortLocale)
        list.sortWith(Comparator { a: CountryEntry, b: CountryEntry -> collator.compare(a.name, b.name) })
        list.also { entriesCache = it }
    }

    /** Every city whose country code matches [code], in stable gazetteer order. */
    fun citiesIn(code: String): List<City> = byCodeCache.getOrPut(code) {
        all.filter { it.countryCode == code }
    }
}

private fun defaultDisplayName(code: String, fallback: String): String {
    val localized = Locale("", code).getDisplayCountry(Locale.getDefault())
    return localized
        .takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
        ?: fallback
}
