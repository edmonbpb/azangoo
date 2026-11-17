package com.azangoo.adhan.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** WGS84 position. [elevation] is metres above sea level and only affects sunrise/sunset dip. */
data class Coordinates(
    val latitude: Double,
    val longitude: Double,
    val elevation: Double = 0.0
) {
    init {
        require(abs(latitude) <= 90.0) { "latitude out of range: $latitude" }
        require(abs(longitude) <= 180.0) { "longitude out of range: $longitude" }
    }

    companion object {
        /** Great-circle distance in kilometres (haversine). */
        fun distanceKm(a: Coordinates, b: Coordinates): Double {
            val dLat = Math.toRadians(b.latitude - a.latitude)
            val dLon = Math.toRadians(b.longitude - a.longitude)
            val la1 = Math.toRadians(a.latitude)
            val la2 = Math.toRadians(b.latitude)
            val h = sin(dLat / 2) * sin(dLat / 2) + cos(la1) * cos(la2) * sin(dLon / 2) * sin(dLon / 2)
            return 2 * 6371.0088 * kotlin.math.asin(kotlin.math.sqrt(h))
        }
    }
}

/** Qibla bearing from [origin] towards the Kaaba, degrees clockwise from true north. */
object Qibla {
    const val KAABA_LATITUDE = 21.4224779
    const val KAABA_LONGITUDE = 39.7691502

    fun bearing(origin: Coordinates): Double {
        val phiK = Math.toRadians(KAABA_LATITUDE)
        val phiO = Math.toRadians(origin.latitude)
        val dLambda = Math.toRadians(KAABA_LONGITUDE - origin.longitude)
        val y = sin(dLambda)
        val x = cos(phiO) * tan(phiK) - sin(phiO) * cos(dLambda)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    private fun tan(v: Double) = kotlin.math.tan(v)
}
