package com.azangoo.adhan.core

object CoordsValidator {
    fun parse(raw: String): Double? {
        val t = raw.trim().replace(',', '.')
        if (t.isEmpty()) return null
        val v = t.toDoubleOrNull() ?: return null
        if (v.isNaN() || v.isInfinite()) return null
        return v
    }
    fun validLatitude(v: Double): Boolean = v in -90.0..90.0
    fun validLongitude(v: Double): Boolean = v in -180.0..180.0
    fun validate(latRaw: String, lonRaw: String): Pair<Double, Double>? {
        val lat = parse(latRaw) ?: return null
        val lon = parse(lonRaw) ?: return null
        if (!validLatitude(lat) || !validLongitude(lon)) return null
        return lat to lon
    }
}
