package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * The shipped set is four recitations plus two alert tones. These checks pin that contract: the
 * picker order is stable, a choice saved by an older build whose track is no longer shipped still
 * resolves to something audible, and no asset key depends on the default locale.
 */
class SoundSpecTest {
    private val recitations = listOf(
        SoundSpec.BUNDLED_ADHAN,
        SoundSpec.BUNDLED_AZAN_QATAR,
        SoundSpec.BUNDLED_AZAN_SURAIHI,
        SoundSpec.BUNDLED_AZAN_FOUAD
    )

    @Test fun bundledOptionsHaveCompleteStableOrder() {
        val expected = recitations + listOf(
            SoundSpec.BUNDLED_CHIME,
            SoundSpec.BUNDLED_BEEP,
            SoundSpec.SILENT
        )
        assertEquals(expected, SoundSpec.bundledOptions)
    }

    @Test fun exactlyFourRecitationsAreShipped() {
        assertEquals(
            "The picker must offer exactly the four shipped recitations",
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
            "bundled:azan_sib_07",
            "bundled:azan_sib",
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
                listOf("adhan", "azan_qatar", "azan_suraihi", "azan_fouad"),
                recitations.map { it.value }
            )
        } finally {
            Locale.setDefault(previousLocale)
        }
    }
}
