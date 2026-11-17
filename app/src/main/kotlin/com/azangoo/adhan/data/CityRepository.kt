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
    val timezoneId: String
) {
    val coordinates get() = Coordinates(latitude, longitude, elevation)

    fun matches(query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim()
        return name.contains(q, true) || country.contains(q, true) || countryCode.contains(q, true)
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
        return cities.filter { it.matches(trimmed) }
            .sortedWith(compareBy(
                { !it.name.startsWith(trimmed, true) },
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

    fun byName(name: String): City? = cities.firstOrNull { it.name.equals(name, true) }

    /** The city whose timezone should be used for a manual selection. */
    fun timezoneOf(city: City): TimeZone = runCatching { TimeZone.getTimeZone(city.timezoneId) }
        .getOrDefault(TimeZone.getDefault())

    private fun readAsset(context: Context): List<City> {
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
                            timezoneId = parts.getOrNull(6) ?: ""
                        )
                    }
                }
            }
        }
        return out
    }

    companion object {
        private const val CSV = "cities.csv"
        private const val POPULAR_LIMIT = 60

        @Volatile
        private var instance: CityRepository? = null

        fun get(context: Context): CityRepository =
            instance ?: synchronized(this) {
                instance ?: CityRepository(context.applicationContext).also { instance = it }
            }
    }
}
