package com.azangoo.adhan.data

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * Last-resort city lookup when the bundled gazetteer has no row for what the user typed.
 *
 * The app is offline-first on purpose: the 34k-row CSV covers the world and answers instantly. But
 * the CSV is Latin-only, so a Persian speaker looking for a village the CSV spells differently, or
 * for a town in a country whose row is missing, would get an empty list. This asks
 * geocoding-api.open-meteo.com, which needs no key, returns `timezone` and `elevation` with the
 * coordinates - the two fields the prayer maths cannot invent - and speaks `language=fa`, so a
 * Persian name comes back Persian.
 *
 * Everything here is best effort. No network, a captive portal, a 5xx, malformed JSON: all of them
 * end in an empty list and the screen keeps showing whatever the offline search produced. A failed
 * lookup must never take the picker down or block the main thread.
 */
class CitySearchOnline {

    /** Outcome of an online lookup: a parsed hit list, or failure (offline, 5xx, bad body). */
    sealed class SearchResult {
        /** 2xx answer; the hits list may be empty when nothing matched. */
        data class Success(val hits: List<Hit>) : SearchResult()

        /** Non-2xx HTTP, a network error, or an exception while reading. */
        data object Failed : SearchResult()
    }

    /** One result row: the same shape the picker already draws, plus the zone the caller needs. */
    data class Hit(
        val name: String,
        val country: String,
        val countryCode: String,
        val latitude: Double,
        val longitude: Double,
        val elevation: Double,
        val timezoneId: String
    ) {
        fun toCity(): City = City(
            name = name,
            country = country,
            countryCode = countryCode,
            latitude = latitude,
            longitude = longitude,
            elevation = elevation,
            timezoneId = timezoneId
        )
    }

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "city-search-online").apply { isDaemon = true }
    }
    private var inFlight: Future<*>? = null

    /**
     * Starts a lookup, cancelling the previous one.
     *
     * Typing "تهر" then "تهرا" must not leave the first request racing the second into the list.
     * Because both run on one daemon thread, the cancelled one has no chance to publish a result
     * after the newer one has.
     *
     * [onResult] runs on the caller's thread (the single worker thread), so the caller posts to the
     * main thread itself.
     */
    fun search(query: String, onResult: (List<Hit>) -> Unit) {
        searchDetailed(query) { result ->
            onResult((result as? SearchResult.Success)?.hits ?: emptyList())
        }
    }

    /**
     * A [search] that reports failure as such, for the screen that needs to tell the user "could
     * not reach the server" apart from "nothing matched". Same cancellation, threading and query
     * minimum as [search].
     */
    fun searchDetailed(query: String, onResult: (SearchResult) -> Unit) {
        inFlight?.cancel(true)
        if (executor.isShutdown) return
        val folded = PersianText.fold(query)
        if (folded.length < MIN_QUERY) {
            inFlight = null
            return
        }
        inFlight = executor.submit {
            val result = runCatching { request(query.trim()) }
                .getOrElse { SearchResult.Failed }
            if (!Thread.currentThread().isInterrupted) onResult(result)
        }
    }

    fun cancel() {
        inFlight?.cancel(true)
        inFlight = null
    }

    fun shutdown() {
        cancel()
        executor.shutdownNow()
    }

    /**
     * Interprets a server response without any socket: 2xx answers by parsing [body] (empty is a
     * valid "nothing matched"), anything else is a failure. Exposed for the unit tests, which cannot
     * open a real connection.
     */
    internal fun interpret(code: Int, body: String): SearchResult =
        if (code in 200..299) SearchResult.Success(parse(body)) else SearchResult.Failed

    private fun request(query: String): SearchResult {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL(
            "https://geocoding-api.open-meteo.com/v1/search" +
                "?name=$encoded&count=$RESULT_LIMIT&language=fa&format=json"
        )
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/json")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return interpret(connection.responseCode, body)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    companion object {
        private const val RESULT_LIMIT = 12
        private const val TIMEOUT_MS = 6_000

        /** Two characters: "ته" is already a useful Persian prefix, one is not. */
        private const val MIN_QUERY = 2

        /**
         * The API answers `{"generationtime_ms":...}` with no `results` key when nothing matches,
         * so a missing array is an empty answer rather than an error.
         *
         * Rows without a timezone are dropped: a city whose zone the app cannot read would compute
         * prayer times in the device zone, which is exactly the wrong silent failure this app
         * spends a lot of code avoiding.
         */
        fun parse(body: String): List<Hit> {
            val results = runCatching {
                JSONObject(body).optJSONArray("results") ?: return emptyList()
            }.getOrNull() ?: return emptyList()
            val out = ArrayList<Hit>(results.length())
            for (index in 0 until results.length()) {
                val row = results.optJSONObject(index) ?: continue
                val name = row.optString("name")
                val zone = row.optString("timezone")
                if (name.isBlank() || zone.isBlank()) continue
                val lat = row.optDouble("latitude")
                val lon = row.optDouble("longitude")
                if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                    continue
                }
                val rawElev = row.optDouble("elevation", 0.0)
                val elev = if (rawElev.isFinite()) rawElev else 0.0
                out += Hit(
                    name = name,
                    country = row.optString("country"),
                    countryCode = row.optString("country_code"),
                    latitude = lat,
                    longitude = lon,
                    elevation = elev,
                    timezoneId = zone
                )
            }
            return out
        }
    }
}
