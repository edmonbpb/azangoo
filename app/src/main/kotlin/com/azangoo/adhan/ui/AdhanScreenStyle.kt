package com.azangoo.adhan.ui

import com.azangoo.adhan.R

/**
 * The six graphical concepts for the full-screen Adhan playback page.
 * Each entry binds its persisted preference key, localized strings, layout resource,
 * and mini-preview swatch colors for [AdhanStylePickerActivity].
 */
enum class AdhanScreenStyle(
    val key: String,
    val titleRes: Int,
    val descRes: Int,
    val layoutRes: Int,
    val previewBg: Int,
    val previewAccent: Int,
    val previewSecondary: Int
) {
    MIHRAB(
        key = "mihrab",
        titleRes = R.string.adhan_style_mihrab,
        descRes = R.string.adhan_style_mihrab_desc,
        layoutRes = R.layout.activity_adhan_mihrab,
        previewBg = 0xFF0B2427.toInt(),
        previewAccent = 0xFFD9B45C.toInt(),
        previewSecondary = 0xFFE8DEC5.toInt()
    ),
    HORIZON(
        key = "horizon",
        titleRes = R.string.adhan_style_horizon,
        descRes = R.string.adhan_style_horizon_desc,
        layoutRes = R.layout.activity_adhan_horizon,
        previewBg = 0xFF4E2257.toInt(),
        previewAccent = 0xFFFF9B6A.toInt(),
        previewSecondary = 0xFFFFFFFF.toInt()
    ),
    RESONANCE(
        key = "resonance",
        titleRes = R.string.adhan_style_resonance,
        descRes = R.string.adhan_style_resonance_desc,
        layoutRes = R.layout.activity_adhan_resonance,
        previewBg = 0xFF060D0E.toInt(),
        previewAccent = 0xFF5EEAD4.toInt(),
        previewSecondary = 0xFFB7D7D0.toInt()
    ),
    GIRIH(
        key = "girih",
        titleRes = R.string.adhan_style_girih,
        descRes = R.string.adhan_style_girih_desc,
        layoutRes = R.layout.activity_adhan_girih,
        previewBg = 0xFF073037.toInt(),
        previewAccent = 0xFFD9B45C.toInt(),
        previewSecondary = 0xFF4FD1C5.toInt()
    ),
    AMOLED(
        key = "amoled",
        titleRes = R.string.adhan_style_amoled,
        descRes = R.string.adhan_style_amoled_desc,
        layoutRes = R.layout.activity_adhan_amoled,
        previewBg = 0xFF000000.toInt(),
        previewAccent = 0xFFD9B45C.toInt(),
        previewSecondary = 0xFF5EEAD4.toInt()
    ),
    SHAMSA(
        key = "shamsa",
        titleRes = R.string.adhan_style_shamsa,
        descRes = R.string.adhan_style_shamsa_desc,
        layoutRes = R.layout.activity_adhan_shamsa,
        previewBg = 0xFFF1E6CF.toInt(),
        previewAccent = 0xFF143D37.toInt(),
        previewSecondary = 0xFFB58428.toInt()
    );

    companion object {
        fun fromKey(key: String?): AdhanScreenStyle =
            key?.let { k -> entries.firstOrNull { it.key == k } } ?: MIHRAB
    }
}
