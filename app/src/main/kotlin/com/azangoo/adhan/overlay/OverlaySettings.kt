package com.azangoo.adhan.overlay

import android.content.Context
import com.azangoo.adhan.data.SettingsStore

/**
 * Where the user dropped the ticker.
 *
 * This object exists separately from the rest of [SettingsStore] because a drag writes on every
 * gesture-outcome, far more often than any other preference. For that reason it used to write the
 * position straight to SharedPreferences to avoid contending with the settings store's own reads.
 * The writes now go through the single store path ([SettingsStore.overlayX]/[overlayY], same keys,
 * same defaults), so there is exactly one source of truth; the split is kept only to give a drag a
 * tiny object to call without passing a settings store around.
 */
object OverlaySettings {

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    var x: Int = 0
        get() = settings()?.overlayX ?: field
        private set

    var y: Int = 0
        get() = settings()?.overlayY ?: field
        private set

    fun save(newX: Int, newY: Int) {
        val store = settings() ?: run {
            x = newX
            y = newY
            return
        }
        x = newX
        y = newY
        store.overlayX = newX
        store.overlayY = newY
    }

    /** The typed store; null only before [init] (the Application inits it on every start). */
    private fun settings(): SettingsStore? = appContext?.let { SettingsStore.get(it) }
}
