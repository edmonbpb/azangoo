package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * The shipped set is the 26 Sibseiah recitations plus two alert tones. These checks pin that
 * contract: the picker order is stable, a choice saved by an older build whose track is no longer
 * shipped still resolves to something audible, and no asset key depends on the default locale.
 */
class SoundSpecTest {
    private val recitations = listOf(
        SoundSpec.BUNDLED_AZAN_SIB_01, SoundSpec.BUNDLED_AZAN_SIB_02,
        SoundSpec.BUNDLED_AZAN_SIB_03, SoundSpec.BUNDLED_AZAN_SIB_04,
        SoundSpec.BUNDLED_AZAN_SIB_05, SoundSpec.BUNDLED_AZAN_SIB_06,
        SoundSpec.BUNDLED_AZAN_SIB_07, SoundSpec.BUNDLED_AZAN_SIB_08,
        SoundSpec.BUNDLED_AZAN_SIB_09, SoundSpec.BUNDLED_AZAN_SIB_10,
        SoundSpec.BUNDLED_AZAN_SIB_11, SoundSpec.BUNDLED_AZAN_SIB_12,
        SoundSpec.BUNDLED_AZAN_SIB_13, SoundSpec.BUNDLED_AZAN_SIB_14,
        SoundSpec.BUNDLED_AZAN_SIB_15, SoundSpec.BUNDLED_AZAN_SIB_16,
        SoundSpec.BUNDLED_AZAN_SIB_17, SoundSpec.BUNDLED_AZAN_SIB_18,
        SoundSpec.BUNDLED_AZAN_SIB_19, SoundSpec.BUNDLED_AZAN_SIB_20,
        SoundSpec.BUNDLED_AZAN_SIB_21, SoundSpec.BUNDLED_AZAN_SIB_22,
        SoundSpec.BUNDLED_AZAN_SIB_23, SoundSpec.BUNDLED_AZAN_SIB_24,
        SoundSpec.BUNDLED_AZAN_SIB_25, SoundSpec.BUNDLED_AZAN_SIB_26
    )

    @Test fun bundledOptionsHaveCompleteStableOrder() {
        val expected = recitations + listOf(
            SoundSpec.BUNDLED_CHIME,
            SoundSpec.BUNDLED_BEEP,
            SoundSpec.SILENT
        )
        assertEquals(expected, SoundSpec.bundledOptions)
    }

    @Test fun exactlyTwentySixRecitationsAreShipped() {
        assertEquals(
            "The picker must offer exactly the 26 shipped recitations",
            recitations,
            SoundSpec.bundledOptions.filter {
                it.kind == SoundSpec.Kind.BUNDLED && it.value !in setOf("chime", "beep")
            }
        )
    }

    @Test fun everyShippedChoiceDecodesBackToItself() {
        for (spec in SoundSpec.bundledOptions) {
            assertEquals(spec, SoundSpec.decode(spec.encode()))
        }
    }

    @Test fun vibrateOnlyModeRoundTripsAndCountsAsSilent() {
        val encoded = SoundSpec.VIBRATE_ONLY_SPEC.encode()
        assertEquals("vibrateonly", encoded)
        assertEquals(SoundSpec.VIBRATE_ONLY_SPEC, SoundSpec.decode(encoded))
        assertTrue("a vibrate-only adhan must be treated as silent (no audio)", SoundSpec.VIBRATE_ONLY_SPEC.isSilent)
        assertTrue("and must be flagged as vibrate-only", SoundSpec.VIBRATE_ONLY_SPEC.isVibrateOnly)
    }

    @Test fun aChoiceWhoseTrackWasRemovedFallsBackToTheDefaultCall() {
        for (legacy in listOf(
            "bundled:adhan",
            "bundled:azan_qatar",
            "bundled:azan_suraihi",
            "bundled:azan_fouad",
            "bundled:azan_04",
            "bundled:azan_12",
            "bundled:azan_harak"
        )) {
            assertEquals(
                "A saved choice for a removed track must migrate to the default call, not silence",
                SoundSpec.BUNDLED_ADHAN,
                SoundSpec.decode(legacy)
            )
        }
    }

    @Test fun assetKeysStayAsciiUnderPersianDefaultLocale() {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("fa"))
            assertEquals(
                (1..26).map { index -> "azan_sib_%02d".format(Locale.US, index) },
                recitations.map { it.value }
            )
        } finally {
            Locale.setDefault(previousLocale)
        }
    }
}
