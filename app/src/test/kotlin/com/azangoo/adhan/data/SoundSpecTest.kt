package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * A saved random-Sib choice must keep resolving after the picker starts offering individual tracks.
 * These checks pin the stable collection and the migration without starting Android playback.
 */
class SoundSpecTest {
    private val expectedSibValues = (1..34).map { String.format(Locale.ROOT, "azan_sib_%02d", it) }

    @Test fun sibCollectionHasThirtyFourStableChoices() {
        assertEquals(expectedSibValues, SoundSpec.sibOptions.map { it.value })
        assertTrue(
            "Every Sib choice must use SoundSpec.Kind.BUNDLED",
            SoundSpec.sibOptions.all { it.kind == SoundSpec.Kind.BUNDLED }
        )
    }

    @Test fun bundledOptionsHaveCompleteStableOrder() {
        val expected = listOf(
            SoundSpec.BUNDLED_ADHAN,
            SoundSpec.BUNDLED_AZAN_QATAR,
            SoundSpec.BUNDLED_AZAN_SURAIHI,
            SoundSpec.BUNDLED_AZAN_FOUAD
        ) + SoundSpec.sibOptions + listOf(
            SoundSpec.BUNDLED_AZAN_HARAK,
            SoundSpec.BUNDLED_AZAN_01,
            SoundSpec.BUNDLED_AZAN_02,
            SoundSpec.BUNDLED_AZAN_03,
            SoundSpec.BUNDLED_AZAN_04,
            SoundSpec.BUNDLED_AZAN_05,
            SoundSpec.BUNDLED_AZAN_06,
            SoundSpec.BUNDLED_AZAN_07,
            SoundSpec.BUNDLED_AZAN_08,
            SoundSpec.BUNDLED_AZAN_09,
            SoundSpec.BUNDLED_AZAN_10,
            SoundSpec.BUNDLED_AZAN_11,
            SoundSpec.BUNDLED_AZAN_12,
            SoundSpec.BUNDLED_CHIME,
            SoundSpec.BUNDLED_BEEP,
            SoundSpec.SILENT
        )
        assertEquals(expected, SoundSpec.bundledOptions)
    }

    @Test fun sibCollectionStaysAsciiUnderPersianDefaultLocale() {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("fa"))
            assertEquals(expectedSibValues, SoundSpec.sibOptions.map { it.value })
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    @Test fun legacyRandomChoiceMigratesToFirstTrack() {
        assertEquals(SoundSpec(SoundSpec.Kind.BUNDLED, "azan_sib_01"), SoundSpec.decode("bundled:azan_sib"))
    }
}
