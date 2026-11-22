package com.azangoo.adhan.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Item 9 — tests for [CompassGuidance.isNearKaaba].
 *
 * Pure JVM, JUnit4. Production implementation is
 * `fun isNearKaaba(distanceKm: Double): Boolean = distanceKm < 1.0`
 * (see `CompassGuidance.kt`, Item 8). Within 1 km of the Kaaba the
 * bearing is meaningless, so guidance should be suppressed.
 *
 * NaN semantics: in Kotlin/Java `Double.NaN < 1.0` is false, hence
 * `isNearKaaba(Double.NaN)` returns false without any production guard.
 * This test documents that observed behavior; it does not require or
 * imply a production change.
 */
class CompassGuidanceNearTest {

    @Test
    fun zeroKmIsNear() {
        assertTrue(CompassGuidance.isNearKaaba(0.0))
    }

    @Test
    fun justBelowThresholdIsNear() {
        assertTrue(CompassGuidance.isNearKaaba(0.99))
    }

    @Test
    fun atThresholdIsNotNear() {
        assertFalse(CompassGuidance.isNearKaaba(1.0))
    }

    @Test
    fun wellBeyondThresholdIsNotNear() {
        assertFalse(CompassGuidance.isNearKaaba(5.0))
    }

    @Test
    fun nanIsNotNear() {
        // `Double.NaN < 1.0` is false, so isNearKaaba(NaN) == false.
        assertFalse(CompassGuidance.isNearKaaba(Double.NaN))
    }
}
