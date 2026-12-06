package com.azangoo.adhan.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the only arithmetic that stands between the user and a cut-off Adhan.
 *
 * Playback follows the real length of the file. A wrong conversion here would either clip the call
 * (rounding down a fraction of a second) or let a stream that cannot report a length run unbounded -
 * and neither fault shows up as anything a person could see before the sound stops early.
 */
class AdhanDurationTest {

    @Test
    fun anUnreportedLengthFallsBackToTheFailsafeLength() {
        // 0 and -1 are what MediaPlayer reports when it does not know; both mean "no length".
        assertEquals(300, AdhanDuration.playbackSeconds(0))
        assertEquals(300, AdhanDuration.playbackSeconds(-1))
    }

    @Test
    fun theRealLengthIsKeptInWholeSeconds() {
        assertEquals(64, AdhanDuration.playbackSeconds(64_000))
        assertEquals(131, AdhanDuration.playbackSeconds(131_000))
    }

    @Test
    fun aPartialSecondIsRoundedUpSoItIsNeverCutShort() {
        // 500 ms must not become 0 seconds of playback.
        assertEquals(1, AdhanDuration.playbackSeconds(500))
        assertEquals(1, AdhanDuration.playbackSeconds(1_000))
        assertEquals(2, AdhanDuration.playbackSeconds(1_001))
    }

    @Test
    fun onlyAPositiveLengthCountsAsKnown() {
        assertTrue(AdhanDuration.isKnown(1))
        assertTrue(AdhanDuration.isKnown(64_000))
        assertFalse(AdhanDuration.isKnown(0))
        assertFalse(AdhanDuration.isKnown(-1))
    }
}
