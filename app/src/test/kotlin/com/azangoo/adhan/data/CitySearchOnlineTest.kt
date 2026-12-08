package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CitySearchOnlineTest {

    @Test
    fun parseRejectsMissingCoordinates() {
        val body = """
            {
              "results": [
                {"name": "NoLat", "country": "Iran", "country_code": "IR", "longitude": 51.389, "elevation": 1200.0, "timezone": "Asia/Tehran"},
                {"name": "NoLon", "country": "Iran", "country_code": "IR", "latitude": 35.6892, "elevation": 1200.0, "timezone": "Asia/Tehran"}
              ]
            }
        """.trimIndent()

        assertTrue(CitySearchOnline.parse(body).isEmpty())
    }

    @Test
    fun parseRejectsNanAndNonNumericCoordinates() {
        val body = """
            {
              "results": [
                {"name": "NanLat", "country": "Iran", "country_code": "IR", "latitude": "NaN", "longitude": 51.389, "elevation": 1200.0, "timezone": "Asia/Tehran"},
                {"name": "NanLon", "country": "Iran", "country_code": "IR", "latitude": 35.6892, "longitude": "NaN", "elevation": 1200.0, "timezone": "Asia/Tehran"},
                {"name": "NullLat", "country": "Iran", "country_code": "IR", "latitude": null, "longitude": 51.389, "elevation": 1200.0, "timezone": "Asia/Tehran"}
              ]
            }
        """.trimIndent()

        assertTrue(CitySearchOnline.parse(body).isEmpty())
    }

    @Test
    fun parseRejectsOutOfRangeCoordinates() {
        val body = """
            {
              "results": [
                {"name": "LatHigh", "country": "X", "country_code": "XX", "latitude": 90.1, "longitude": 0.0, "elevation": 0.0, "timezone": "UTC"},
                {"name": "LatLow", "country": "X", "country_code": "XX", "latitude": -90.1, "longitude": 0.0, "elevation": 0.0, "timezone": "UTC"},
                {"name": "LonHigh", "country": "X", "country_code": "XX", "latitude": 0.0, "longitude": 180.1, "elevation": 0.0, "timezone": "UTC"},
                {"name": "LonLow", "country": "X", "country_code": "XX", "latitude": 0.0, "longitude": -180.1, "elevation": 0.0, "timezone": "UTC"}
              ]
            }
        """.trimIndent()

        assertTrue(CitySearchOnline.parse(body).isEmpty())
    }

    @Test
    fun parseSanitizesNanElevationAndKeepsValidRows() {
        val body = """
            {
              "results": [
                {"name": "Invalid", "country": "Iran", "country_code": "IR", "latitude": 95.0, "longitude": 51.389, "elevation": 100.0, "timezone": "Asia/Tehran"},
                {"name": "Tehran", "country": "Iran", "country_code": "IR", "latitude": 35.6892, "longitude": 51.389, "elevation": "NaN", "timezone": "Asia/Tehran"},
                {"name": "Qom", "country": "Iran", "country_code": "IR", "latitude": 34.6401, "longitude": 50.8764, "elevation": 932.5, "timezone": "Asia/Tehran"}
              ]
            }
        """.trimIndent()

        val hits = CitySearchOnline.parse(body)
        assertEquals(2, hits.size)

        val tehran = hits[0]
        assertEquals("Tehran", tehran.name)
        assertEquals(35.6892, tehran.latitude, 1e-6)
        assertEquals(51.389, tehran.longitude, 1e-6)
        assertEquals(0.0, tehran.elevation, 0.0)
        assertEquals("Asia/Tehran", tehran.timezoneId)

        val qom = hits[1]
        assertEquals("Qom", qom.name)
        assertEquals(932.5, qom.elevation, 1e-6)
    }

    // ---- interpret: the code/body interpreter, exposed so these run without sockets ----------------

    private val emptyBody = """{"generationtime_ms":0.2}"""

    @Test fun interpretNon2xxIsFailed() {
        val result = CitySearchOnline().interpret(500, "server exploded")
        assertTrue(result is CitySearchOnline.SearchResult.Failed)
    }

    @Test fun interpret2xxIsSuccessEvenWithEmptyResults() {
        val result = CitySearchOnline().interpret(200, emptyBody)
        assertTrue(
            "a 2xx with no results is a clean empty answer, not a failure",
            result is CitySearchOnline.SearchResult.Success && result.hits.isEmpty()
        )
    }

    @Test fun interpret2xxIsSuccessWithParsedHits() {
        val body = """
            {
              "results": [
                {"name": "Tehran", "country": "Iran", "country_code": "IR",
                 "latitude": 35.6892, "longitude": 51.3890, "elevation": 1200.0, "timezone": "Asia/Tehran"}
              ]
            }
        """.trimIndent()

        val result = CitySearchOnline().interpret(200, body) as CitySearchOnline.SearchResult.Success

        assertEquals(1, result.hits.size)
        assertEquals("Tehran", result.hits[0].name)
    }

    @Test fun interpretRedirectIsNotASuccess() {
        val result = CitySearchOnline().interpret(302, emptyBody)
        assertTrue(result is CitySearchOnline.SearchResult.Failed)
    }
}
