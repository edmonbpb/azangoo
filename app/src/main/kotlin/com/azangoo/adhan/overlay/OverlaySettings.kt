package com.azangoo.adhan.overlay

import android.content.Context
import com.azangoo.adhan.data.SettingsStore

/**
 * Where the user dropped the ticker.
 *
 * Stored in plain SharedPreferences rather than in the typed [com.azangoo.adhan.data.SettingsStore]
 * because a drag writes on every gesture-outcome and the settings store is read from the UI thread
 * all over the app; keeping this separate avoids contending with it.
 */
object OverlaySettings {

    private const val KEY_X = "overlay_x"
    private const val KEY_Y = "overlay_y"

    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        prefs = SettingsStore.defaultPrefs(context.applicationContext)
    }

    var x: Int = 0
        get() = prefs?.getInt(KEY_X, field) ?: field
        private set

    var y: Int = 0
        get() = prefs?.getInt(KEY_Y, field) ?: field
        private set

    fun save(newX: Int, newY: Int) {
        x = newX
        y = newY
        prefs?.edit()?.putInt(KEY_X, newX)?.putInt(KEY_Y, newY)?.apply()
    }
}
