package com.azangoo.adhan.ui

import com.azangoo.adhan.data.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the three appearance presets: every field must be a value [SettingsStore] actually accepts,
 * or applying the preset would silently fall back, and the text-size step must be one [Fonts.scale]
 * understands.
 */
class AppearancePresetsTest {

    @Test fun exactlyThreePresetsAreOffered() {
        assertEquals(3, APPEARANCE_PRESETS.size)
        // Ids must be unique so a stored id always maps to one preset.
        assertEquals(3, APPEARANCE_PRESETS.map { it.id }.toSet().size)
    }

    @Test fun everyPresetReferencesAValidSkin() {
        for (preset in APPEARANCE_PRESETS) {
            assertTrue(
                "preset ${preset.id} skin '${preset.skin}' is not a pickable skin",
                preset.skin in SettingsStore.SKINS
            )
        }
    }

    @Test fun everyPresetReferencesAValidLayoutStyle() {
        for (preset in APPEARANCE_PRESETS) {
            assertTrue(
                "preset ${preset.id} layout '${preset.layoutStyle}' is not known",
                preset.layoutStyle in SettingsStore.LAYOUTS
            )
        }
    }

    @Test fun everyPresetReferencesAValidHeaderStyle() {
        for (preset in APPEARANCE_PRESETS) {
            assertTrue(
                "preset ${preset.id} header '${preset.headerStyle}' is not known",
                preset.headerStyle in SettingsStore.HEADER_STYLES
            )
        }
    }

    @Test fun everyPresetUsesASupportedTextSizeStep() {
        for (preset in APPEARANCE_PRESETS) {
            // Fonts.scale coerces to 0..3; a preset must land on a real step, not a clamped one.
            val step = preset.fontSize
            assertTrue(
                "preset ${preset.id} font step $step is out of range",
                step in 0..3
            )
            assertTrue("Fonts.scale must map step $step to a real multiplier", Fonts.scale(step) != 1.00f || step == 0)
        }
    }
}
