package com.azangoo.adhan.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Low-accuracy solar position model from the Astronomical Almanac (the same formulation the
 * MIT-licensed `adhan` reference implementations use), plus a solver that expresses prayer
 * events as instants rather than clock offsets so that DST and half-hour timezones are exact.
 */
internal object Astronomy {

    private const val DEG = PI / 180.0
    private const val JD_2000 = 2451545.0

    /** Hours (UT-based, may be negative) corresponding to the standard -0.833 deg horizon depression. */
    const val STANDARD_ALTITUDE = -0.833

    fun sinDeg(d: Double) = sin(d * DEG)
    fun cosDeg(d: Double) = cos(d * DEG)
    fun tanDeg(d: Double) = tan(d * DEG)
    fun asinDeg(d: Double) = asin(d) / DEG
    fun acosDeg(d: Double) = acos(d) / DEG
    fun atanDeg(d: Double) = atan(d) / DEG

    /** atan2(y, x) in degrees, wrapped to [0, 360). */
    fun atan2Deg(y: Double, x: Double): Double {
        var a = atan2(y, x) / DEG
        if (a < 0) a += 360.0
        return a
    }

    fun fixAngle(a: Double): Double {
        var v = a % 360.0
        if (v < 0) v += 360.0
        return v
    }

    /** Signed angle difference folded into (-180, 180]. */
    fun fixAngleSigned(a: Double): Double {
        var v = a % 360.0
        if (v > 180) v -= 360.0
        if (v <= -180) v += 360.0
        return v
    }

    /**
     * @param jd continuous Julian date (UT) for the instant of interest.
     * @return declination of the sun in degrees and the equation of time in hours
     *         (apparent solar time minus mean solar time).
     */
    fun solarCoordinates(jd: Double): SolarCoordinates {
        val d = jd - JD_2000
        val meanAnomaly = fixAngle(357.5291 + 0.98560028 * d)
        val meanLongitude = fixAngle(280.459 + 0.98564736 * d)
        val eclipticLongitude = fixAngle(
            meanLongitude + 1.915 * sinDeg(meanAnomaly) + 0.020 * sinDeg(2 * meanAnomaly)
        )
        val obliquity = 23.439 - 0.00000036 * d
        val declination = asinDeg(
            sinDeg(obliquity) * sinDeg(eclipticLongitude)
        )
        val rightAscension = atan2Deg(
            cosDeg(obliquity) * sinDeg(eclipticLongitude),
            cosDeg(eclipticLongitude)
        )
        val equationOfTime = fixAngleSigned(meanLongitude - rightAscension) / 15.0
        return SolarCoordinates(declination, equationOfTime)
    }

    /** Continuous Julian date for an epoch-seconds instant. */
    fun julianDate(epochSeconds: Long): Double = epochSeconds / 86400.0 + 2440587.5

    fun julianDate(epochSeconds: Double): Double = epochSeconds / 86400.0 + 2440587.5

    /**
     * Altitude of the sun in degrees at hour angle [hourAngleDeg] for latitude [latitude]
     * and solar declination [declination].
     */
    fun sunAltitude(latitude: Double, declination: Double, hourAngleDeg: Double): Double {
        val sinAlt = sinDeg(latitude) * sinDeg(declination) +
            cosDeg(latitude) * cosDeg(declination) * cosDeg(hourAngleDeg)
        return asinDeg(max(-1.0, min(1.0, sinAlt)))
    }

    /**
     * Hour angle (degrees, positive = after transit) at which the sun's centre reaches
     * [altitude] for the given latitude/declination pair, accounting for observer elevation.
     * Returns null when the event never happens that day (polar white/black nights).
     */
    fun hourAngleForAltitude(
        latitude: Double,
        declination: Double,
        altitude: Double,
        elevationMeters: Double = 0.0
    ): Double? {
        val dip = if (elevationMeters > 0) 0.0347 * sqrt(elevationMeters) else 0.0
        val a = altitude - dip
        val cosH = (sinDeg(a) - sinDeg(latitude) * sinDeg(declination)) /
            (cosDeg(latitude) * cosDeg(declination))
        if (cosH > 1.0 || cosH < -1.0) return null
        return acosDeg(cosH)
    }

    /** Shadow length factor for Asr: 1 (Shafi'i) or 2 (Hanafi). */
    fun asrAltitude(latitude: Double, declination: Double, shadowFactor: Double): Double {
        val angle = abs(latitude - declination)
        return atanDeg(1.0 / (shadowFactor + tanDeg(angle)))
    }

    /** Portion of the night that has elapsed, guarding against zero-length nights. */
    fun nightPortion(elapsedSeconds: Double, nightSeconds: Double): Double =
        if (nightSeconds <= 0) 0.0 else max(0.0, min(1.0, elapsedSeconds / nightSeconds))

    fun ceilTo(value: Double, unit: Double): Double = ceil(value / unit) * unit

    const val TWO_PI = 2 * PI
}

internal data class SolarCoordinates(val declination: Double, val equationOfTime: Double)
