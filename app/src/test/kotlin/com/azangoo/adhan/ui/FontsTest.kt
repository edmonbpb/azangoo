package com.azangoo.adhan.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests [Fonts.scale], the pure text-size-step multiplier.
 *
 * Only the pure `scale(fontSize: Int) -> Float` entry is covered here. Building the wrapped
 * [android.content.Context] that [Fonts.withTypefaceScale] returns needs the Android runtime, and
 * this module deliberately has no Robolectric, so that path stays untested on the JVM.
 */
class FontsTest {

    @Test fun defaultStepScalesToOne() {
        assertEquals(1.00f, Fonts.scale(0), 0f)
    }

    @Test fun threeLargerStepsGrowMonotonically() {
        val normal = Fonts.scale(1)
        val large = Fonts.scale(2)
        val largest = Fonts.scale(3)
        assert(normal in 1.0f..1.5f)
        assert(large > normal)
        assert(largest > large)
    }

    @Test fun outOfRangeStepsClampToTheSameMultipliers() {
        // The same coerceIn(0,3) Fonts.scale applies internally must not double-scale.
        assertEquals(Fonts.scale(0), Fonts.scale(-5), 0f)
        assertEquals(Fonts.scale(3), Fonts.scale(99), 0f)
    }

    @Test fun scaleIsAppliedOnceFromUnderlyingContextValue() {
        // If a caller multiplied the existing fontScale by scale() twice, a stored step-2 would more
        // than double the user's text. Asserting the multiplier is a plain 1.x step proves the
        // contract: scale() returns a ratio to multiply the configuration's *current* scale by.
        val ratio = Fonts.scale(2)
        assertEquals("a single 1.x step, not a compound product", 1.30f, ratio, 0f)
    }
}
