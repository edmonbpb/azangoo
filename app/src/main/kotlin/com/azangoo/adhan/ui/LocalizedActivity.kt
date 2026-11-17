package com.azangoo.adhan.ui

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.azangoo.adhan.App
import com.azangoo.adhan.data.SettingsStore

/**
 * The single place the manual app language reaches the screen.
 *
 * AppCompat's own per-app-locale machinery only applies its override to Activities that AppCompat
 * itself restarts, and it refuses to restart them for an app targeting API 29. Wrapping the base
 * context instead works on every release this app supports and matches what the overlay service
 * already does, so one mechanism covers both.
 */
open class LocalizedActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext((newBase.applicationContext as? App)?.localized() ?: newBase)
    }

    /** The theme this screen inflates against. Overridden where a screen has its own palette. */
    protected open fun themeRes(): Int = Skins.themeRes(SettingsStore.get(this).skin)

    /**
     * The theme has to be set before the first inflation, otherwise every view is already inflated
     * against the manifest theme and the skin choice would only show up on the next launch.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(themeRes())
        super.onCreate(savedInstanceState)
    }
}
