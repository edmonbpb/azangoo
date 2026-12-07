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
    private val alternateName: (code: String, fallback: String) -> String = ::persianCountryName,
    private val sortLocale: Locale = Locale.getDefault()
) {

    /**
     * A country: its code, the name shown to the user, [latin], the gazetteer's English name, and
     * [persian], the Persian name. All three names are kept so a search matches either script in
     * either UI language: in an English UI the visible name is already the Latin one, so the Persian
     * name has to travel separately or a Persian query would find nothing.
     */
    data class CountryEntry(val code: String, val name: String, val latin: String, val persian: String)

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
     * list on every keystroke and each lookup resolves a locale country name. Each entry also keeps
     * the gazetteer's English name and the Persian name, so a search can match either script in
     * either UI language.
     */
    fun countryEntries(): List<CountryEntry> = entriesCache ?: run {
        val list = ArrayList<CountryEntry>(ordered.size)
        for ((code, csvName) in ordered) {
            val resolved = displayName(code, csvName)
                .takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
            val persianResolved = alternateName(code, csvName)
                .takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
                ?: csvName
            list.add(CountryEntry(code, resolved ?: csvName, csvName, persianResolved))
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

private val PERSIAN_LOCALE: Locale = Locale.forLanguageTag("fa")

/**
 * The Persian name of [code]'s country, resolved through the platform's own CLDR data so the app
 * does not have to ship 244 translations. Kept independent of the UI language on purpose: the
 * search box must accept Persian in an English UI too.
 */
private fun persianCountryName(code: String, fallback: String): String {
    val localized = runCatching { Locale("", code).getDisplayCountry(PERSIAN_LOCALE) }.getOrNull()
    return localized
        ?.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
        ?: fallback
}
