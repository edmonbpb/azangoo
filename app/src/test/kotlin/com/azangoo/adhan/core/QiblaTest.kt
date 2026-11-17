package com.azangoo.adhan.core

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Locale
import kotlin.math.abs

/**
 * Geometric properties of [Qibla.bearing].
 *
 * No published city bearings are asserted: they cannot be re-derived from this repository, and a
 * wrong constant copied into a test is worse than no test. What *is* verifiable from first
 * principles is the great-circle initial-bearing formula itself - the meridian cases, the range,
 * finiteness and continuity.
 */
class QiblaTest {

    @Test
    fun aPointDueNorthOfTheKaabaLooksSouth() {
        // Same meridian, farther north: the Kaaba is exactly south.
        assertBearing(25.0, Qibla.KAABA_LONGITUDE, 180.0)
    }

    @Test
    fun aPointDueSouthOfTheKaabaLooksNorth() {
        assertBearing(15.0, Qibla.KAABA_LONGITUDE, 0.0)
    }

    @Test
    fun bearingAtTheKaabaItselfIsFiniteAndInRange() {
        val bearing = Qibla.bearing(Coordinates(Qibla.KAABA_LATITUDE, Qibla.KAABA_LONGITUDE, 0.0))
        assertTrue("bearing is $bearing", !bearing.isNaN() && !bearing.isInfinite())
        assertTrue("bearing $bearing leaves [0,360)", bearing >= 0.0 && bearing < 360.0)
    }

    @Test
    fun everyBearingLiesInsideTheCompassRange() {
        val problems = mutableListOf<String>()
        for (latDeg in -89..89 step 3) {
            for (lngDeg in -180..180 step 3) {
                val lat = latDeg.toDouble()
                val lng = lngDeg.toDouble()
                val bearing = Qibla.bearing(Coordinates(lat, lng, 0.0))
                if (bearing.isNaN() || bearing.isInfinite()) {
                    problems += "($lat,$lng) produced $bearing"
                } else if (bearing < 0.0 || bearing >= 360.0) {
                    problems += "($lat,$lng) produced out-of-range bearing $bearing"
                }
            }
        }
        if (problems.isNotEmpty()) {
            fail("bearings must be finite and in [0,360):\n" + problems.take(10).joinToString("\n"))
        }
    }

    /**
     * Walking a parallel must turn the compass slowly: a one degree of longitude step at 35 N may
     * never swing the bearing by more than five degrees, wherever the observer is.
     */
    @Test
    fun bearingVariesContinuouslyAlongTheThirtyFifthParallel() {
        val latitude = 35.0
        var previous: Double? = null
        var worst = 0.0
        var worstAt = 0.0
        for (degree in 0..360) {
            // Coordinates rejects |lng| > 180, so fold the 0..360 sweep into that domain.
            val longitude = if (degree <= 180) degree.toDouble() else degree.toDouble() - 360.0
            val bearing = Qibla.bearing(Coordinates(latitude, longitude, 0.0))
            previous?.let { before ->
                val step = abs(signedDelta(bearing, before))
                if (step > worst) {
                    worst = step
                    worstAt = longitude
                }
            }
            previous = bearing
        }
        assertTrue(
            "bearing jumps ${fmt(worst)} deg in one degree of longitude at $worstAt (was asked " +
                "to stay under 5 deg)",
            worst <= 5.0
        )
        // The sweep must also actually turn the whole way round, or the check is vacuous.
        assertTrue("sweep never moved: $worst", worst > 0.5)
    }

    @Test
    fun theTwoMeridianCasesAreExactToWithinATenthOfADegree() {
        // Both points share the Kaaba's longitude, so the answer is the meridian itself, not a
        // numerically fragile slant.
        assertBearing(Qibla.KAABA_LATITUDE + 0.001, Qibla.KAABA_LONGITUDE, 180.0)
        assertBearing(Qibla.KAABA_LATITUDE - 0.001, Qibla.KAABA_LONGITUDE, 0.0)
    }

    // ------------------------------------------------------------------ helpers

    private fun assertBearing(latitude: Double, longitude: Double, expected: Double) {
        val bearing = Qibla.bearing(Coordinates(latitude, longitude, 0.0))
        val delta = abs(signedDelta(bearing, expected))
        assertTrue(
            "bearing from ($latitude,$longitude) is ${fmt(bearing)} deg, expected ${fmt(expected)} " +
                "deg (off by ${fmt(delta)})",
            delta <= MERIDIAN_TOLERANCE_DEGREES
        )
    }

    /** Shortest signed distance around the compass, so 359 -> 1 counts as 2 deg not 358. */
    private fun signedDelta(from: Double, to: Double): Double {
        var d = (from - to) % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }

    private fun fmt(value: Double): String = String.format(Locale.ROOT, "%.3f", value)

    companion object {
        private const val MERIDIAN_TOLERANCE_DEGREES = 0.01
    }
}
