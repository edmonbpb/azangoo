package com.azangoo.adhan.data

import android.content.Context
import com.azangoo.adhan.core.Coordinates
import java.util.TimeZone

/**
 * One row of the bundled offline gazetteer. Ships as a plain CSV in assets so the app can offer
 * location selection with no network and no Google Play Services - both of which many Android Go
 * devices lack.
 */
data class City(
    val name: String,
    val country: String,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val elevation: Double,
    val timezoneId: String,
    val nameFa: String = ""
) {
    val coordinates get() = Coordinates(latitude, longitude, elevation)

    fun matches(query: String): Boolean {
        val folded = PersianText.fold(query)
        if (folded.isEmpty()) return true
        return PersianText.matches(name, folded) ||
            (nameFa.isNotEmpty() && PersianText.matches(nameFa, folded)) ||
            PersianText.matches(country, folded) ||
            countryCode.contains(folded, true) ||
            PersianText.matches(displayName, folded)
    }

    val displayName: String get() = if (country.isBlank()) name else "$name, $country"
}

class CityRepository private constructor(context: Context) {

    private val cities: List<City> = readAsset(context)

    val size: Int get() = cities.size

    val popular: List<City> get() = cities.filter { it.countryCode.isNotEmpty() }.take(POPULAR_LIMIT)

    fun search(query: String, limit: Int = 200): List<City> {
        if (query.isBlank()) return cities.take(limit)
        val trimmed = query.trim()
        val folded = PersianText.fold(trimmed)
        return cities.filter { it.matches(trimmed) }
            .sortedWith(compareBy(
                { !(it.name.startsWith(trimmed, true) ||
                    (it.nameFa.isNotEmpty() && PersianText.fold(it.nameFa).startsWith(folded))) },
                { it.name.indexOf(trimmed, ignoreCase = true).coerceAtLeast(0) },
                { it.name.length })
            )
            .take(limit)
    }

    fun nearest(coordinates: Coordinates, limit: Int = 12): List<City> =
        cities.map { it to Coordinates.distanceKm(coordinates, it.coordinates) }
            .sortedBy { it.second }
            .take(limit)
            .map { it.first }

    fun byName(name: String): City? = cities.firstOrNull {
        it.name.equals(name, true) ||
            (it.nameFa.isNotEmpty() && PersianText.matches(it.nameFa, PersianText.fold(name)))
    }

    /** The city whose timezone should be used for a manual selection. */
    fun timezoneOf(city: City): TimeZone = runCatching { TimeZone.getTimeZone(city.timezoneId) }
        .getOrDefault(TimeZone.getDefault())

    private fun readAsset(context: Context): List<City> {
        val faNames = readFaNames(context)
        val out = ArrayList<City>(4096)
        runCatching {
            context.assets.open(CSV).bufferedReader().useLines { lines ->
                lines.forEachIndexed { index, line ->
                    if (index == 0 || line.isBlank()) return@forEachIndexed
                    val parts = line.split(',', limit = 7)
                    if (parts.size < 6) return@forEachIndexed
                    runCatching {
                        out += City(
                            name = parts[0],
                            country = parts[1],
                            countryCode = parts[2],
                            latitude = parts[3].toDouble(),
                            longitude = parts[4].toDouble(),
                            elevation = parts.getOrNull(5)?.toDoubleOrNull() ?: 0.0,
                            timezoneId = parts.getOrNull(6) ?: "",
                            nameFa = faNames[parts[0] to parts[2]] ?: ""
                        )
                    }
                }
            }
        }
        return out
    }

    /**
     * Persian names for a subset of the gazetteer (~556 rows), keyed by the (name, countryCode)
     * pair that joins them to `cities.csv`. Missing or corrupt file means an empty map: the app
     * keeps working with Latin names only, never crashes over a lookup table.
     */
    private fun readFaNames(context: Context): Map<Pair<String, String>, String> {
        val map = HashMap<Pair<String, String>, String>(600)
        runCatching {
            context.assets.open(CSV_FA).bufferedReader().useLines { lines ->
                lines.forEachIndexed { index, line ->
                    if (index == 0 || line.isBlank()) return@forEachIndexed
                    val parts = line.split(',', limit = 3)
                    if (parts.size < 3) return@forEachIndexed
                    val fa = parts[2].trim()
                    if (fa.isNotEmpty()) map[parts[0].trim() to parts[1].trim()] = fa
                }
            }
        }
        return map
    }

    companion object {
        private const val CSV = "cities.csv"
        private const val CSV_FA = "cities_fa.csv"
        private const val POPULAR_LIMIT = 60

        @Volatile
        private var instance: CityRepository? = null

        fun get(context: Context): CityRepository =
            instance ?: synchronized(this) {
                instance ?: CityRepository(context.applicationContext).also { instance = it }
            }
    }
}
