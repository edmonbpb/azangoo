package com.azangoo.adhan.ui

import com.azangoo.adhan.R
import com.azangoo.adhan.data.SettingsStore

/**
 * Hand-picked one-tap combinations of skin, layout, header and text size.
 *
 * The appearance picker lets a user choose each dimension separately; a preset applies several at
 * once so someone who does not want to think about each slider can still change the whole look in
 * one tap. Every field is restricted to the values [SettingsStore] accepts, and every label and
 * description lives in resources (localised, never here).
 */
data class AppearancePreset(
    val id: String,
    val labelRes: Int,
    val skin: String,
    val layoutStyle: String,
    val headerStyle: String,
    val fontSize: Int
)

/**
 * The three presets offered. Values are chosen to be legible rather than extreme: each is a skin,
 * [SettingsStore.HEADER_STYLES] member and a font-size step (0-3) that [Fonts.scale] understands.
 */
val APPEARANCE_PRESETS: List<AppearancePreset> = listOf(
    AppearancePreset(
        id = "balanced",
        labelRes = R.string.appearance_preset_balanced,
        skin = SettingsStore.SKIN_GLASS,
        layoutStyle = SettingsStore.LAYOUT_ARC,
        headerStyle = "spread",
        fontSize = 1
    ),
    AppearancePreset(
        id = "night",
        labelRes = R.string.appearance_preset_night,
        skin = "oled",
        layoutStyle = SettingsStore.LAYOUT_CELESTIAL,
        headerStyle = "center",
        fontSize = 0
    ),
    AppearancePreset(
        id = "vivid",
        labelRes = R.string.appearance_preset_vivid,
        skin = "kashi",
        layoutStyle = SettingsStore.LAYOUT_MINIMAL,
        headerStyle = "chips",
        fontSize = 2
    )
)

/**
 * Look up a preset by id, or null when the id is unknown (an id saved by a newer build, or a typo in
 * storage). The caller decides what to do with null - falling back to the default screen is what the
 * rest of the app does with any unrecognised preference value.
 */
fun appearancePreset(id: String): AppearancePreset? =
    APPEARANCE_PRESETS.firstOrNull { it.id == id }
