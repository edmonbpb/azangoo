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
        // App.localized() already folds the text-size step into the configuration. Scaling again
        // here would square the multiplier - 1.15 would render as 1.32 - so the scale is applied
        // only on the fallback branch, where no App context was involved.
        val localized = (newBase.applicationContext as? App)?.localized()
            ?: Fonts.withTypefaceScale(newBase, SettingsStore.get(this).fontSize)
        super.attachBaseContext(localized)
    }

    /** The theme this screen inflates against. Overridden where a screen has its own palette. */
    protected open fun themeRes(): Int = Skins.theme(SettingsStore.get(this).skin)

    /**
     * The theme has to be set before the first inflation, otherwise every view is already inflated
     * against the manifest theme and the skin choice would only show up on the next launch. The style
     * is read here so a switch repaints on the next create.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(themeRes())
        // Same rule as setTheme above: before the first inflation, or the typeface would only show
        // up on the next create. Applied over the skin theme, which stays underneath.
        Fonts.overrideStyle(SettingsStore.get(this).fontFamily)?.let { theme.applyStyle(it, true) }
        super.onCreate(savedInstanceState)
    }
}
