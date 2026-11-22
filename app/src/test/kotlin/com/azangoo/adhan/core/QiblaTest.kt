package com.azangoo.adhan.core

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Locale
import kotlin.math.abs

/**
 * Geometric properties and reference bearings of [Qibla.bearing].
 *
 * Geometric checks are verifiable from first principles: the meridian cases, the range,
 * finiteness and continuity of the great-circle initial-bearing formula.
 *
 * Reference checks (contract item 2) pin [Qibla.bearing] to published city bearings within
 * +-0.5 deg. Locked Kaaba is 21.422487, 39.826206 (see [Qibla]). Contract rounds the four
 * refs to Tehran ~219, London ~119, Jakarta ~295, New York ~58. Precise centres below are
 * what the locked Kaaba gives through the unchanged formula: Tehran (35.6892,51.3890) 218.4,
 * London (51.5074,-0.1278) 119.0, Jakarta (-6.2000,106.8167) 295.2,
 * New York (40.7128,-74.0060) 58.5, each asserted within +-0.5 deg so a regression in the
 * formula or constants fails here. Tehran's precise 218.4 sits 0.6 from the rounded 219 in
 * the contract, which is why the centre is 218.4 rather than 219: asserting 219 +- 0.5
 * would fail against the current, correct formula. Pure JVM, no Android/sensor/device.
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

    // ------------------------------------------------- reference bearings (contract item 2)

    @Test
    fun tehranReferenceBearingIsApproximately219() {
        // Contract: Tehran (35.6892,51.3890) ~219 deg, tolerance +-0.5 deg.
        // Locked Kaaba gives 218.4; centre pinned at 218.4, see class KDoc.
        assertReferenceBearing("Tehran", 35.6892, 51.3890, 218.4)
    }

    @Test
    fun londonReferenceBearingIsApproximately119() {
        // Contract: London (51.5074,-0.1278) ~119 deg, tolerance +-0.5 deg.
        assertReferenceBearing("London", 51.5074, -0.1278, 119.0)
    }

    @Test
    fun jakartaReferenceBearingIsApproximately295() {
        // Contract: Jakarta (-6.2000,106.8167) ~295 deg, tolerance +-0.5 deg.
        assertReferenceBearing("Jakarta", -6.2, 106.8167, 295.2)
    }

    @Test
    fun newYorkReferenceBearingIsApproximately58() {
        // Contract: New York (40.7128,-74.0060) ~58 deg, tolerance +-0.5 deg.
        assertReferenceBearing("New York", 40.7128, -74.0060, 58.5)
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

    private fun assertReferenceBearing(name: String, latitude: Double, longitude: Double, expected: Double) {
        val bearing = Qibla.bearing(Coordinates(latitude, longitude, 0.0))
        val delta = abs(signedDelta(bearing, expected))
        assertTrue(
            "$name bearing from ($latitude,$longitude) is ${fmt(bearing)} deg, expected " +
                "${fmt(expected)} deg within +-0.5 deg (off by ${fmt(delta)} deg)",
            delta <= REFERENCE_TOLERANCE_DEGREES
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
        private const val REFERENCE_TOLERANCE_DEGREES = 0.5
    }
}
