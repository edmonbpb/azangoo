package com.azangoo.adhan.journey

import com.azangoo.adhan.core.CompassGuidance
import com.azangoo.adhan.core.Coordinates
import com.azangoo.adhan.core.Qibla
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Journey: the user opens Qibla, holds the phone flat and turns until the needle is aligned.
 *
 * The bearing must be the direction to Makkah from where the user stands, and the hint must tell them
 * to turn the way they actually have to turn. A sign error here sends the user in the opposite
 * direction, and nothing on screen looks broken.
 */
class QiblaJourneyTest {

    @Test
    fun fourCitiesPointAtMakkah() {
        assertBearing("Tehran", Coordinates(35.6892, 51.3890, 0.0), 218.4)
        assertBearing("London", Coordinates(51.5074, -0.1278, 0.0), 118.99)
        assertBearing("New York", Coordinates(40.7128, -74.0060, 0.0), 58.48)
        assertBearing("Jakarta", Coordinates(-6.2088, 106.8456, 0.0), 295.15)
    }

    @Test
    fun theHintTurnsTheWayTheUserHasToTurn() {
        assertEquals(CompassGuidance.Guidance.ALIGNED, CompassGuidance.guidanceFor(0.0))
        assertEquals(CompassGuidance.Guidance.ALIGNED, CompassGuidance.guidanceFor(-5.0))
        assertEquals(CompassGuidance.Guidance.NEAR_SLOW, CompassGuidance.guidanceFor(7.0))
        assertEquals(CompassGuidance.Guidance.TURN_LEFT, CompassGuidance.guidanceFor(-20.0))
        assertEquals(CompassGuidance.Guidance.TURN_RIGHT, CompassGuidance.guidanceFor(20.0))
    }

    @Test
    fun standingOnTheKaabaShowsNoBearing() {
        assertTrue(CompassGuidance.isNearKaaba(0.4))
        assertFalse(CompassGuidance.isNearKaaba(1.4))
    }

    private fun assertBearing(name: String, origin: Coordinates, expected: Double) {
        val actual = Qibla.bearing(origin)
        val delta = kotlin.math.abs(normalise(actual - expected))
        assertTrue(
            "$name: bearing to Makkah is $actual°, expected about $expected°",
            delta <= 0.6
        )
    }

    private fun normalise(degrees: Double): Double {
        var value = degrees % 360.0
        if (value > 180.0) value -= 360.0
        if (value < -180.0) value += 360.0
        return value
    }
}
