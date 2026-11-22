package com.azangoo.adhan.core

import com.azangoo.adhan.core.CompassGuidance.Guidance
import org.junit.Assert.assertEquals
import org.junit.Test

class CompassGuidanceTest {

    @Test
    fun alignedAtZeroAndWithinFive() {
        assertEquals(Guidance.ALIGNED, CompassGuidance.guidanceFor(0.0))
        assertEquals(Guidance.ALIGNED, CompassGuidance.guidanceFor(5.0))
        assertEquals(Guidance.ALIGNED, CompassGuidance.guidanceFor(-5.0))
    }

    @Test
    fun nearSlowJustOutsideFiveAndUpToTen() {
        assertEquals(Guidance.NEAR_SLOW, CompassGuidance.guidanceFor(5.1))
        assertEquals(Guidance.NEAR_SLOW, CompassGuidance.guidanceFor(10.0))
        assertEquals(Guidance.NEAR_SLOW, CompassGuidance.guidanceFor(-6.0))
        assertEquals(Guidance.NEAR_SLOW, CompassGuidance.guidanceFor(-10.0))
    }

    @Test
    fun turnLeftBeyondTenNegative() {
        assertEquals(Guidance.TURN_LEFT, CompassGuidance.guidanceFor(-12.0))
        assertEquals(Guidance.TURN_LEFT, CompassGuidance.guidanceFor(-10.1))
        assertEquals(Guidance.TURN_LEFT, CompassGuidance.guidanceFor(-180.0))
    }

    @Test
    fun turnRightBeyondTenPositive() {
        assertEquals(Guidance.TURN_RIGHT, CompassGuidance.guidanceFor(12.0))
        assertEquals(Guidance.TURN_RIGHT, CompassGuidance.guidanceFor(10.1))
        assertEquals(Guidance.TURN_RIGHT, CompassGuidance.guidanceFor(180.0))
    }
}
