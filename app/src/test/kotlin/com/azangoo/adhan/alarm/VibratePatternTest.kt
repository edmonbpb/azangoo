package com.azangoo.adhan.alarm

import com.azangoo.adhan.data.SettingsStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The vibrate waveforms and the 5-second preview repeat logic, exercised on the JVM.
 *
 * [Vibration] is kept free of Android APIs on purpose, so the exact arrays the real adhan and the
 * preview both use can be pinned here. Any change to the waveform constants or the repeat math
 * shows up in this file, not on a device.
 */
class VibratePatternTest {

    // ---- waveformFor: per-prayer path (what the preview and the adhan both use) -------------------

    @Test fun noneMapsToNoWaveform() {
        assertNull(Vibration.waveformFor(SettingsStore.VIBRATE_NONE))
    }

    @Test fun shortMapsToHalfSecondBuzz() {
        assertArrayEquals(
            longArrayOf(0, 600),
            Vibration.waveformFor(SettingsStore.VIBRATE_SHORT)
        )
    }

    @Test fun longMapsToContinuousDash() {
        assertArrayEquals(
            longArrayOf(0, 1200),
            Vibration.waveformFor(SettingsStore.VIBRATE_LONG)
        )
    }

    @Test fun pulseMapsToShortLongDoubleTap() {
        assertArrayEquals(
            longArrayOf(0, 300, 200, 300, 200, 600),
            Vibration.waveformFor(SettingsStore.VIBRATE_PULSE)
        )
    }

    // ---- legacy on/off path, identical to SHORT ---------------------------------------------------

    @Test fun legacyOnUsesTheShortWaveform() {
        assertArrayEquals(longArrayOf(0, 600), Vibration.legacyWaveformFor(true))
    }

    @Test fun legacyOffMapsToNoWaveform() {
        assertNull(Vibration.legacyWaveformFor(false))
    }

    // ---- previewWaveform: repeat a wave until roughly the 5-second window -------------------------

    @Test fun previewRepeatsShortToFillFiveSeconds() {
        val total = Vibration.previewWaveform(
            Vibration.PREVIEW_WINDOW_MS,
            Vibration.waveformFor(SettingsStore.VIBRATE_SHORT)!!
        ).sum()
        // 8 x 600ms = 4800ms, the largest whole multiple below 5000ms.
        assertEquals(4800L, total)
    }

    @Test fun previewRepeatsLongToFillFiveSeconds() {
        val total = Vibration.previewWaveform(
            Vibration.PREVIEW_WINDOW_MS,
            Vibration.waveformFor(SettingsStore.VIBRATE_LONG)!!
        ).sum()
        // 4 x 1200ms = 4800ms.
        assertEquals(4800L, total)
    }

    @Test fun previewRepeatsPulseToFillFiveSeconds() {
        val repeated = Vibration.previewWaveform(
            Vibration.PREVIEW_WINDOW_MS,
            Vibration.waveformFor(SettingsStore.VIBRATE_PULSE)!!
        )
        // Three full copies of the 6-entry pulse => 18 entries, 3 x 1600ms = 4800ms.
        assertEquals(18L, repeated.size.toLong())
        assertEquals(4800L, repeated.sum())
    }

    @Test fun previewKeepsTheWaveAlternationWhenRepeated() {
        val repeated = Vibration.previewWaveform(5000L, longArrayOf(0, 600))
        // Repeating [0,600] joins the copies with an off entry, so the run is a clean 0,600,0,600...
        // ramp: vibrate always lands on odd indices, each preceded by a 0 pause.
        assertEquals(0L, repeated[0])
        for (i in repeated.indices) {
            if (i % 2 == 0) {
                assertEquals(0L, repeated[i])
            } else {
                assertEquals(600L, repeated[i])
            }
        }
    }

    @Test fun previewHandlesShortWindowAndEmptyWave() {
        // A window shorter than one wave copy still returns one copy, not an empty array.
        assertArrayEquals(
            longArrayOf(0, 600),
            Vibration.previewWaveform(100L, longArrayOf(0, 600))
        )
        // An empty wave comes back unchanged rather than crashing the repeat math.
        assertArrayEquals(
            longArrayOf(),
            Vibration.previewWaveform(5000L, longArrayOf())
        )
        // A non-positive window leaves the wave untouched too.
        assertArrayEquals(
            longArrayOf(0, 600),
            Vibration.previewWaveform(0L, longArrayOf(0, 600))
        )
    }
}
