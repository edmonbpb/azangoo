package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the one arithmetic a live compass dial cannot survive getting wrong.
 *
 * Every case here is a wrap-around: the difference of two angles is only obvious when both are
 * small, and the errors only appear at north. A dial with a sign error still draws a needle and
 * still moves, so nothing on screen would report the fault - these numbers are the only witness.
 */
class CompassMathTest {

    @Test
    fun aStillPhoneDrawsTheNeedleAtTheQiblaBearing() {
        assertEquals(120f, CompassMath.needleRotation(120.0, 0.0), 0.001f)
        assertEquals(0f, CompassMath.needleRotation(0.0, 0.0), 0.001f)
    }

    @Test
    fun turningThePhoneRightMovesTheNeedleLeftByTheSameAmount() {
        // Phone now points at 30 degrees true, Qibla at 120: the needle sits 90 degrees clockwise.
        assertEquals(90f, CompassMath.needleRotation(120.0, 30.0), 0.001f)
        // Phone points at 150, past the Qibla: the needle must sit 30 degrees anticlockwise,
        // which this module expresses as 330 rather than -30.
        assertEquals(330f, CompassMath.needleRotation(120.0, 150.0), 0.001f)
    }

    @Test
    fun theResultIsAlwaysAWrappedPositiveAngle() {
        // -10 degrees is the same direction as 350; the wrap goes forward, never negative.
        assertEquals(350f, CompassMath.needleRotation(-10.0, 0.0), 0.001f)
        assertEquals(350f, CompassMath.needleRotation(0.0, 10.0), 0.001f)
        assertEquals(45f, CompassMath.needleRotation(405.0, 360.0), 0.001f)
        assertEquals(0f, CompassMath.needleRotation(360.0, 0.0), 0.001f)
        // A full turn each way must still land on the same needle.
        assertEquals(180f, CompassMath.needleRotation(180.0 + 720.0, 720.0), 0.001f)
    }

    @Test
    fun smoothingAcrossNorthTakesTheShortWay() {
        // 359 to 1 is two degrees forward, not 358 backwards.
        val smoothed = CompassMath.smooth(359.0, 1.0, 0.5)
        assertEquals(0f, smoothed, 0.01f)
        // And the mirror case must not jump either.
        val back = CompassMath.smooth(1.0, 359.0, 0.5)
        assertEquals(0f, back, 0.01f)
    }

    @Test
    fun smoothingKeepsTheOlderValueWhenTheWeightIsSmall() {
        // A quarter of the way from 0 to 40 is 10, not 40: the needle must lag, not snap.
        assertEquals(10f, CompassMath.smooth(0.0, 40.0, 0.25), 0.01f)
        assertEquals(40f, CompassMath.smooth(0.0, 40.0, 1.0), 0.01f)
        assertEquals(0f, CompassMath.smooth(0.0, 40.0, 0.0), 0.01f)
    }

    @Test
    fun theShortestDeltaNeverExceedsAHalfTurn() {
        assertEquals(2.0, CompassMath.shortestDelta(359.0, 1.0), 0.0001)
        assertEquals(-2.0, CompassMath.shortestDelta(1.0, 359.0), 0.0001)
        assertEquals(180.0, CompassMath.shortestDelta(0.0, 180.0), 0.0001)
        assertEquals(0.0, CompassMath.shortestDelta(45.0, 45.0), 0.0001)
        for (from in 0 until 360 step 15) {
            for (to in 0 until 360 step 15) {
                val delta = CompassMath.shortestDelta(from.toDouble(), to.toDouble())
                assertTrue("delta $delta from $from to $to", delta in -180.0..180.0)
            }
        }
    }

    /**
     * The sun's azimuth, which is the whole of the no-compass fallback.
     *
     * The three cases are the ones a person can check against their own eyes: at the equinox the
     * noon sun is due south from Tehran, three hours earlier it is southeast, three hours later
     * southwest. A sign error here would point the fallback hint at the wrong half of the sky, and
     * nothing on a phone with no sensor would contradict it.
     */
    @Test
    fun theSunAzimuthMatchesTheSkyAtTehran() {
        val tehran = 35.7
        assertEquals(180.0, CompassMath.sunAzimuth(tehran, 0.0, 0.0), 0.01)
        assertEquals(120.27, CompassMath.sunAzimuth(tehran, 0.0, -45.0), 0.01)
        assertEquals(239.73, CompassMath.sunAzimuth(tehran, 0.0, 45.0), 0.01)
        // At the summer solstice the noon sun is still due south of Tehran, not overhead.
        assertEquals(180.0, CompassMath.sunAzimuth(tehran, 23.44, 0.0), 0.01)
    }

    /**
     * The fallback hint's second number: how far to turn from the sun to face the Qibla.
     *
     * It is the same wrap-around arithmetic as the needle, which is why it is asserted through the
     * same helper rather than restated: a caller that subtracts inside a string template instead
     * would produce "-41 degrees" at night, which reads as nonsense to the reader.
     */
    /**
     * The hour angle that drives the sun hint, checked against the one number everyone knows.
     *
     * At solar noon the hour angle is zero. Tehran is 51.4 degrees east, so its clock runs
     * 3h25m ahead of UTC: at 08:35 UTC the sun is overhead, and at 05:35 UTC it should be three
     * hours before transit, i.e. -45 degrees. Getting this sign wrong would tell a user with no
     * compass to turn the wrong way, and the dial cannot contradict it.
     */
    @Test
    fun theHourAngleIsZeroAtSolarNoon() {
        val tehran = 51.4
        // 08:35 UTC is 12:00 local solar time to within a minute, ignoring the equation of time.
        assertEquals(0.0, CompassMath.hourAngle(8 * 3600L + 35 * 60L, tehran, 0.0), 0.3)
        // Three hours earlier.
        assertEquals(-45.0, CompassMath.hourAngle(5 * 3600L + 35 * 60L, tehran, 0.0), 0.3)
        // And after noon it is positive.
        assertEquals(45.0, CompassMath.hourAngle(11 * 3600L + 35 * 60L, tehran, 0.0), 0.3)
        // The equation of time shifts it by a quarter of an hour for one hour of value at most.
        assertEquals(15.0, CompassMath.hourAngle(8 * 3600L + 35 * 60L, tehran, 1.0), 0.3)
    }

    @Test
    fun theTurnFromTheSunIsExpressedAsAPositiveAngle() {
        assertEquals(40f, CompassMath.needleRotation(160.0, 120.0), 0.001f)
        assertEquals(320f, CompassMath.needleRotation(120.0, 160.0), 0.001f)
    }

    @Test
    fun alignmentIsJudgedThroughTheWrapAround() {
        assertTrue(CompassMath.isAligned(0.0, 359.0, tolerance = 5.0))
        assertTrue(CompassMath.isAligned(359.0, 0.0, tolerance = 5.0))
        assertTrue(CompassMath.isAligned(120.0, 124.0, tolerance = 5.0))
        assertFalse(CompassMath.isAligned(120.0, 130.0, tolerance = 5.0))
        // Ten degrees from the Qibla is not "facing it" at the default tolerance either.
        assertFalse(CompassMath.isAligned(0.0, 10.0))
        assertTrue(CompassMath.isAligned(0.0, 4.0))
    }
}
