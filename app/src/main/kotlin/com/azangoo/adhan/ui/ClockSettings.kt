package com.azangoo.adhan.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Opens the phone's own Date & time screen, so the user never has to find it.
 *
 * The app cannot read another app's widgets, so instead of pointing at a row it does the finding: it asks
 * the platform for that exact screen. The card then names the row and the two switches to touch inside
 * it, in the phone's own menu language.
 *
 * This is the public `android.settings.DATE_SETTINGS` action on purpose, not a Settings fragment argument:
 * a Go ROM ships its own Settings app, and only the public action survives that. When a phone has no such
 * screen the whole Settings app opens instead, and the card's caption still names the first date row.
 */
object ClockSettings {

    /**
     * The name this phone's Settings app gives the Date & time screen, or null when it cannot be read.
     *
     * The platform's own label beats a guess: the phone this was measured on spells the screen
     * "Date and time" while AOSP spells it "Date & time", and naming a row the user cannot find on
     * their own screen is exactly the failure this card exists to prevent. A ROM that answers with the
     * Settings app's own name, or with nothing, is not naming this screen, so the caller falls back to
     * [com.azangoo.adhan.core.ClockLabels] - which is also the only source for the two switches,
     * since those are rows inside the screen rather than an activity that can be resolved.
     */
    fun screenLabel(context: Context): String? {
        val manager = context.packageManager
        @Suppress("DEPRECATION") // the flags overload is API 33+ only; this one works everywhere
        val resolved = runCatching {
            manager.resolveActivity(
                Intent(Settings.ACTION_DATE_SETTINGS), PackageManager.MATCH_DEFAULT_ONLY
            )
        }.getOrNull() ?: return null
        val label = runCatching { resolved.loadLabel(manager).toString().trim() }.getOrNull()
        if (label.isNullOrEmpty()) return null
        // activityInfo, not applicationInfo: resolution was asked for an Activity, and this overload
        // exists on every API level this app reaches.
        val app = runCatching {
            manager.getApplicationLabel(resolved.activityInfo.applicationInfo).toString().trim()
        }.getOrNull()
        return if (label == app) null else label
    }

    /** @return true when the Date & time screen itself was opened. */
    fun open(context: Context): Boolean {
        val direct = runCatching {
            context.startActivity(Intent(Settings.ACTION_DATE_SETTINGS))
        }.isSuccess
        if (direct) return true
        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
        return false
    }
}
