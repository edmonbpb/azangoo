package com.azangoo.adhan

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AppCompatDelegate
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.data.OnboardingGate
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.notif.Notifier
import com.azangoo.adhan.overlay.OverlaySettings
import com.azangoo.adhan.ui.Fonts
import com.azangoo.adhan.widget.WidgetUpdater
import java.util.Locale

/**
 * Process start-up.
 *
 * Deliberately tiny. On a 1 GB Go device every millisecond of Application.onCreate is time the
 * launcher animation is blocking the user, so nothing here touches disk beyond the SharedPreferences
 * already warm in the system cache; the gazetteer and prayer maths are loaded lazily by whoever asks
 * for them.
 */
class App : Application() {

    private val liveActivities = mutableListOf<ComponentActivity>()
    private var resumedCount = 0

    /** True while one of our screens is on top, which lifts the background-start ban on our own Activity. */
    val isInForeground: Boolean get() = resumedCount > 0

    override fun onCreate() {
        super.onCreate()
        instance = this
        registerActivityLifecycleCallbacks(activityTracker)
        OverlaySettings.init(this)
        Notifier.createChannels(this)
        applyThemeMode()
        val settings = SettingsStore.get(this)
        // Feeds the support prompt: how old this install is and how often it has been opened.
        runCatching {
            if (settings.supportInstallAt == 0L) {
                settings.supportInstallAt = runCatching {
                    packageManager.getPackageInfo(packageName, 0).firstInstallTime
                }.getOrDefault(System.currentTimeMillis())
            }
            settings.supportOpenCount = settings.supportOpenCount + 1
        }
        runMigration(settings)
        if (settings.onboardingDone) {
            // Cheap and idempotent: it only re-arms the single next-event alarm, and it repairs the
            // common "phone was force-stopped, alarm gone" case.
            runCatching { AlarmScheduler.rescheduleAll(this, "startup") }
        }
    }

    /**
     * The one-time onboarding migration gate. Runs exactly this process's first start; the probe is
     * only ever invoked when the gate asks for it, so an already-migrated install pays no
     * PackageManager call at all.
     */
    private fun runMigration(settings: SettingsStore) {
        val decision = OnboardingGate.decide(
            version = settings.onboardingVersion,
            freshInstallConfirmed = settings.freshInstallConfirmed,
            hasCoordinates = settings.hasCoordinates,
            probeFreshInstall = { isFreshInstall() }
        )
        decision.writeVersion?.let { settings.onboardingVersion = it }
        decision.writeFreshConfirmed?.let { settings.freshInstallConfirmed = it }
    }

    /**
     * A genuine fresh install is one whose package file was written in the same run as it was
     * installed. On any failure to read the package info the result is "not fresh", because the cost
     * of being wrong is sending an existing user into the wizard.
     */
    private fun isFreshInstall(): Boolean = runCatching {
        val info = packageManager.getPackageInfo(packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
    }.getOrDefault(false)

    /**
     * Re-inflates every screen that is currently alive after the user changes language.
     *
     * The language itself is applied by LocalizedActivity.attachBaseContext, which re-reads the
     * stored tag; this only has to make the visible screens ask for a fresh context.
     */
    fun onLanguageChanged() {
        for (activity in ArrayList(liveActivities)) runCatching { activity.recreate() }
        // The launcher renders the widget with an Application context that carries no locale of its
        // own, so a language switch leaves it in the old language until it is repainted.
        runCatching { WidgetUpdater.updateAll(this) }
    }

    /**
     * Re-inflates every screen that is currently alive after the user picks a different skin.
     *
     * The skin reaches each screen through LocalizedActivity.themeRes, which is consulted once, at
     * onCreate. Recreating only the settings screen would leave the main screen behind it painted
     * in the old palette until it was next opened, which reads as a failed switch.
     */
    fun onSkinChanged() {
        for (activity in ArrayList(liveActivities)) runCatching { activity.recreate() }
    }

    /**
     * Re-inflates every screen that is currently alive after the user changes the text size or the
     * typeface.
     *
     * Both reach a screen the same way the skin does - through attachBaseContext and the onCreate
     * style, which run only at create. Recreating only the settings screen would leave the main
     * screen behind it carrying the old size until it was next opened.
     */
    fun onFontChanged() {
        for (activity in ArrayList(liveActivities)) runCatching { activity.recreate() }
    }

    private val activityTracker = object : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, saved: Bundle?) {
            (activity as? ComponentActivity)?.let { liveActivities.add(it) }
        }

        override fun onActivityDestroyed(activity: Activity) {
            (activity as? ComponentActivity)?.let { liveActivities.remove(it) }
        }

        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) {
            resumedCount++
        }

        override fun onActivityPaused(activity: Activity) {
            if (resumedCount > 0) resumedCount--
        }

        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    }

    internal fun applyThemeMode() {
        AppCompatDelegate.setDefaultNightMode(
            when (SettingsStore.get(this).darkMode) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO
                2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    /**
     * The locale the app actually renders in: the stored tag, or the system locale when the tag is
     * blank ("follow system").
     *
     * A tag that does not parse, or that parses to an undetermined language, falls back to the
     * system locale rather than throwing - a bad preference must never take a screen down.
     */
    fun effectiveLocale(): Locale {
        val tag = SettingsStore.get(this).languageTag
        if (tag.isBlank()) return Locale.getDefault()
        return runCatching { forLanguageTag(tag) }.getOrNull()
            ?.takeIf { it.language.isNotEmpty() }
            ?: Locale.getDefault()
    }

    /** The language subtag of [effectiveLocale], lowercased: "en", "fa", ... */
    fun effectiveLanguage(): String = effectiveLocale().language.lowercase(Locale.ROOT)

    /**
     * [context] carrying [effectiveLocale] and the chosen text-size step.
     *
     * A blank tag and the default step deliberately return [context] untouched rather than wrapping
     * it: that context already carries the system locale and font scale, which is exactly what the
     * effective values resolve to, so wrapping would only cost a new Context per call.
     */
    fun effectiveContext(context: Context = this): Context {
        val localized = wrapLocale(context, SettingsStore.get(context).languageTag)
        return Fonts.withTypefaceScale(localized, SettingsStore.get(context).fontSize)
    }

    /** Wraps a context so a manual app language wins over the system one without a restart. */
    fun localized(): Context = effectiveContext(this)

    private fun wrapLocale(context: Context, tag: String): Context {
        if (tag.isBlank()) return context
        val locale = runCatching { forLanguageTag(tag) }.getOrNull() ?: return context
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }

    companion object {
        /**
         * Set once in [onCreate] so a caller that holds no Context at all - `TimeFormat`, which is
         * deliberately Context-free - can still ask which locale the app renders in.
         */
        @Volatile
        private var instance: App? = null

        /**
         * [effectiveLocale] for callers with no Context in hand. Before [onCreate] there is no
         * stored choice to read yet, so the system locale is the only answer available anyway.
         */
        fun locale(): Locale = instance?.effectiveLocale() ?: Locale.getDefault()

        /**
         * [effectiveContext] for callers that hold a Context but not the Application, e.g. the
         * Geocoder in LocationController. Falls back to the untouched context before [onCreate].
         */
        fun effectiveContext(context: Context): Context =
            instance?.effectiveContext(context) ?: context

        private fun forLanguageTag(tag: String): Locale = Locale.forLanguageTag(tag)

        fun languageTags(): List<Pair<String, Int>> = listOf(
            "" to R.string.language_system,
            "en" to R.string.language_english,
            "fa" to R.string.language_persian
        )
    }
}
