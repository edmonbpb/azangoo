package com.azangoo.adhan.alarm

import com.azangoo.adhan.data.SettingsStore

/**
 * Single source of truth for the vibrate waveforms, shared by the real adhan
 * ([AdhanService.vibrateWithPattern]) and the per-prayer pattern preview in the settings dialog.
 *
 * This file must stay free of Android APIs in its pure functions so it can run on the JVM in the
 * unit tests. The [SettingsStore.VIBRATE_*] references below are `const val`, so they are inlined
 * to plain integers at compile time and never touch SharedPreferences or the Android runtime.
 */
object Vibration {
    /** The length of the preview window in milliseconds. */
    const val PREVIEW_WINDOW_MS = 5000L

    /**
     * The on/off waveform for one prayer's chosen pattern, the exact same waveform the real adhan
     * drives. Values mirror `AdhanService.vibrateWithPattern`'s per-prayer override branch.
     *
     * @return a waveform array ([offMs, onMs, ...]) for a real pattern, or `null` when the pattern
     *   is [SettingsStore.VIBRATE_NONE] (never vibrate).
     */
    fun waveformFor(pattern: Int): LongArray? = when (pattern) {
        SettingsStore.VIBRATE_NONE -> null
        SettingsStore.VIBRATE_PULSE -> longArrayOf(0, 300, 200, 300, 200, 600)
        SettingsStore.VIBRATE_LONG -> longArrayOf(0, 1200)
        else -> longArrayOf(0, 600) // VIBRATE_SHORT
    }

    /**
     * The legacy waveform used when the per-prayer override is off but the old global
     * [SettingsStore.vibrate] switch is on. It is exactly the SHORT waveform, so the legacy hand
     * and the per-prayer SHORT feel identical.
     */
    fun legacyWaveformFor(enabled: Boolean): LongArray? = if (enabled) longArrayOf(0, 600) else null

    /**
     * Repeats [waveform] over a [windowMillis]-long window by concatenating consecutive copies until
     * the combined total duration reaches the window. The result can be handed to
     * `VibrationEffect.createWaveform(..., -1)` to play once as one continuous run.
     *
     * A waveform array is an alternating list of off/on durations starting with an off entry.
     * Concatenating copies keeps that alternation, so a pause-0 bridge simply joins two vibrate
     * segments, which is exactly what repeating a pattern over a window should feel like.
     */
    fun previewWaveform(windowMillis: Long, waveform: LongArray): LongArray {
        if (waveform.isEmpty() || windowMillis <= 0) return waveform
        val total = waveform.sum()
        if (total == 0L) return waveform
        val repetitions = (windowMillis / total).toInt().coerceAtLeast(1)
        return buildList {
            repeat(repetitions) {
                waveform.forEach { add(it) }
            }
        }.toLongArray()
    }
}
