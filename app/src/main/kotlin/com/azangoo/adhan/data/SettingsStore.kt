package com.azangoo.adhan.data

import android.content.Context
import android.content.SharedPreferences
import com.azangoo.adhan.App
import com.azangoo.adhan.core.CalculationMethod
import com.azangoo.adhan.core.CalculationParameters
import com.azangoo.adhan.core.HighLatitudeRule
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.core.PrayerAdjustments
import com.azangoo.adhan.core.RoundingRule
import com.azangoo.adhan.core.ShadowFactor
import java.util.Locale

/**
 * The single source of truth for user intent. Everything else - scheduler, notifier, player, UI -
 * reads through this class, so a change made in Settings cannot be missed by the alarm path.
 *
 * Backed by [SharedPreferences] because Go devices can kill the process at any moment and we must
 * survive that without a database.
 */
class SettingsStore private constructor(context: Context) {

    private val prefs: SharedPreferences = defaultPrefs(context)

    /** Groups multiple [prefs] writes into one atomic commit. See [edit]. */
    private val writeLock = Any()

    init {
        // Runs once per process, at the single place the store is created. Deliberately not in the
        // languageTag getter: that is read on every locale decision and must stay a plain read.
        migrateRetiredLanguageTags()
        migrateRetiredSkins()
    }

    // ---- location -------------------------------------------------------------------------------

    /** "gps", "manual" (a city from the bundled list) or "device" (last known fix). */
    var locationMode: String
        get() = prefs.getString(KEY_LOCATION_MODE, MODE_GPS) ?: MODE_GPS
        set(value) = prefs.edit().putString(KEY_LOCATION_MODE, value).apply()

    var latitude: Double
        get() = Float.fromBits(prefs.getInt(KEY_LAT_BITS, 0)).toDouble()
        set(value) = prefs.edit().putInt(KEY_LAT_BITS, value.toFloat().toRawBits()).apply()

    var longitude: Double
        get() = Float.fromBits(prefs.getInt(KEY_LNG_BITS, 0)).toDouble()
        set(value) = prefs.edit().putInt(KEY_LNG_BITS, value.toFloat().toRawBits()).apply()

    var elevationMeters: Double
        get() = prefs.getFloat(KEY_ELEVATION, 0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_ELEVATION, value.toFloat()).apply()

    val hasCoordinates: Boolean get() = prefs.contains(KEY_LAT_BITS)

    var cityName: String
        get() = prefs.getString(KEY_CITY_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CITY_NAME, value).apply()

    var countryName: String
        get() = prefs.getString(KEY_COUNTRY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_COUNTRY, value).apply()

    var timezoneId: String
        get() = prefs.getString(KEY_TIMEZONE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TIMEZONE, value).apply()

    /** Stamp used to decide whether a GPS fix is still fresh enough to skip a re-fix. */
    var locationFixTime: Long
        get() = prefs.getLong(KEY_FIX_TIME, 0L)
        set(value) = prefs.edit().putLong(KEY_FIX_TIME, value).apply()

    /**
     * Persists a complete location in one atomic commit.
     *
     * Setting latitude, longitude, elevation, zone and the two names through their individual
     * setters would fan out into five `apply()` calls, and the alarm path could read half of a
     * location with the other half stale. This writes every field under [writeLock] so a reader on
     * another thread sees the whole location or none of it.
     *
     * The encodings are exactly the ones the individual setters use: latitude/longitude as float
     * raw bits, elevation as a float, the rest as their plain types. [fixTime] is the GPS-fix epoch
     * millis; null writes the current time, matching every existing fix path that stamps "now".
     */
    fun saveLocation(
        mode: String,
        latitude: Double,
        longitude: Double,
        elevationMeters: Double,
        cityName: String,
        countryName: String,
        timezoneId: String,
        fixTime: Long? = null
    ) = edit {
        putString(KEY_LOCATION_MODE, mode)
        putInt(KEY_LAT_BITS, latitude.toFloat().toRawBits())
        putInt(KEY_LNG_BITS, longitude.toFloat().toRawBits())
        putFloat(KEY_ELEVATION, elevationMeters.toFloat())
        putString(KEY_CITY_NAME, cityName)
        putString(KEY_COUNTRY, countryName)
        putString(KEY_TIMEZONE, timezoneId)
        putLong(KEY_FIX_TIME, fixTime ?: System.currentTimeMillis())
    }

    // ---- calculation --------------------------------------------------------------------------

    val calculationParams: CalculationParameters
        get() {
            val base = if (methodId == METHOD_CUSTOM) {
                CalculationMethod.custom(customFajrAngle.toDouble(), customIshaAngle.toDouble())
            } else {
                CalculationMethod.byId(methodId)
            }
            return base.copy(
                adjustments = base.adjustments + PrayerAdjustments.of(userOffsetMinutes.toDouble()),
                asrShadowFactor = shadowFactor,
                highLatitudeRule = highLatitudeRule,
                roundingRule = roundingRule
            )
        }

    var methodId: String
        get() = prefs.getString(KEY_METHOD, METHOD_MWL_DEFAULT) ?: METHOD_MWL_DEFAULT
        set(value) = prefs.edit().putString(KEY_METHOD, value).apply()

    var customFajrAngle: Float
        get() = prefs.getFloat(KEY_CUSTOM_FAJR, 18f)
        set(value) = prefs.edit().putFloat(KEY_CUSTOM_FAJR, value).apply()

    var customIshaAngle: Float
        get() = prefs.getFloat(KEY_CUSTOM_ISHA, 17f)
        set(value) = prefs.edit().putFloat(KEY_CUSTOM_ISHA, value).apply()

    var shadowFactor: ShadowFactor
        get() = if (prefs.getBoolean(KEY_HANAFI, false)) ShadowFactor.HANAFI else ShadowFactor.STANDARD
        set(value) = prefs.edit().putBoolean(KEY_HANAFI, value == ShadowFactor.HANAFI).apply()

    var highLatitudeRule: HighLatitudeRule
        get() = enumOrDefault(KEY_HIGH_LATITUDE, HighLatitudeRule.SEVENTH_OF_THE_NIGHT)
        set(value) = prefs.edit().putString(KEY_HIGH_LATITUDE, value.name).apply()

    var roundingRule: RoundingRule
        get() = enumOrDefault(KEY_ROUNDING, RoundingRule.MINUTE)
        set(value) = prefs.edit().putString(KEY_ROUNDING, value.name).apply()

    /** A single offset applied to every prayer; many users need +1/-1 against their local mosque. */
    var userOffsetMinutes: Int
        get() = prefs.getInt(KEY_OFFSET_MINUTES, 0)
        set(value) = prefs.edit().putInt(KEY_OFFSET_MINUTES, value).apply()

    var imsakMinutes: Int
        get() = prefs.getInt(KEY_IMSAK_MINUTES, 10)
        set(value) = prefs.edit().putInt(KEY_IMSAK_MINUTES, value).apply()

    var hijriOffsetDays: Int
        get() = prefs.getInt(KEY_HIJRI_OFFSET, 0)
        set(value) = prefs.edit().putInt(KEY_HIJRI_OFFSET, value).apply()

    // ---- alarms and sounds --------------------------------------------------------------------

    fun isEnabled(prayer: Prayer): Boolean =
        prayer != Prayer.SUNRISE && prefs.getBoolean("${KEY_PRAYER_ON}${prayer.name}", prayer != Prayer.ISHA)

    fun setEnabled(prayer: Prayer, enabled: Boolean) {
        prefs.edit().putBoolean("$KEY_PRAYER_ON$prayer", enabled).apply()
    }

    val enabledPrayers: Set<Prayer>
        get() = Prayer.alarmOrder.filter { isEnabled(it) }.toSet()

    /** Minutes before the prayer at which the early reminder notification appears. */
    fun preReminderMinutes(prayer: Prayer): Int =
        prefs.getInt("${KEY_PRE_REMINDER}${prayer.name}", 0)

    fun setPreReminderMinutes(prayer: Prayer, minutes: Int) {
        prefs.edit().putInt("$KEY_PRE_REMINDER$prayer", minutes).apply()
    }

    /** Where the sound for a prayer comes from. See [SoundSpec]. */
    fun soundFor(prayer: Prayer): SoundSpec =
        SoundSpec.decode(prefs.getString("${KEY_SOUND}${prayer.name}", null) ?: defaultSound.encode())

    fun setSoundFor(prayer: Prayer, spec: SoundSpec) {
        prefs.edit().putString("$KEY_SOUND$prayer", spec.encode()).apply()
    }

    // ---- per-prayer vibrate and flash --------------------------------------------------------

    /** Whether the adhan for [prayer] should vibrate (in addition to or instead of sound). */
    fun vibrateFor(prayer: Prayer): Boolean =
        prefs.getBoolean("$KEY_VIBRATE_ON${prayer.name}", false)

    fun setVibrateFor(prayer: Prayer, on: Boolean) {
        prefs.edit().putBoolean("$KEY_VIBRATE_ON$prayer", on).apply()
    }

    /** The chosen vibrate pattern id for [prayer]; see the [VIBRATE_*] constants. */
    fun vibratePatternFor(prayer: Prayer): Int =
        prefs.getInt("$KEY_VIBRATE_PATTERN${prayer.name}", VIBRATE_SHORT)

    fun setVibratePatternFor(prayer: Prayer, pattern: Int) {
        prefs.edit().putInt("$KEY_VIBRATE_PATTERN$prayer", pattern).apply()
    }

    /** Whether the phone's torch should blink every 3s while [prayer]'s adhan plays. */
    fun flashFor(prayer: Prayer): Boolean =
        prefs.getBoolean("$KEY_FLASH_ON${prayer.name}", false)

    fun setFlashFor(prayer: Prayer, on: Boolean) {
        prefs.edit().putBoolean("$KEY_FLASH_ON$prayer", on).apply()
    }

    var defaultSound: SoundSpec
        get() = SoundSpec.decode(
            prefs.getString(KEY_DEFAULT_SOUND, SoundSpec.BUNDLED_ADHAN.encode())
                ?: SoundSpec.BUNDLED_ADHAN.encode()
        ) ?: SoundSpec.BUNDLED_ADHAN
        set(value) = prefs.edit().putString(KEY_DEFAULT_SOUND, value.encode()).apply()

    var preAdhanMessageSeconds: Int
        get() = prefs.getInt(KEY_PRE_ADHAN_MESSAGE, 0)
        set(value) = prefs.edit().putInt(KEY_PRE_ADHAN_MESSAGE, value).apply()

    var volume: Float
        get() = prefs.getFloat(KEY_VOLUME, -1f)
        set(value) = prefs.edit().putFloat(KEY_VOLUME, value).apply()

    var vibrate: Boolean
        get() = prefs.getBoolean(KEY_VIBRATE, true)
        set(value) = prefs.edit().putBoolean(KEY_VIBRATE, value).apply()

    var useNotificationInsteadOfAlarm: Boolean
        get() = prefs.getBoolean(KEY_QUIET_NOTIFICATION, false)
        set(value) = prefs.edit().putBoolean(KEY_QUIET_NOTIFICATION, value).apply()

    /**
     * Prefer the phone's built-in loudspeaker for the adhan instead of whatever the audio stream
     * is silently routed to (most often a plugged headset). Read by [com.azangoo.adhan.alarm.AdhanService]
     * and pushed to the player as `preferSpeaker`.
     */
    var alwaysUseSpeaker: Boolean
        get() = prefs.getBoolean(KEY_ALWAYS_SPEAKER, false)
        set(value) = prefs.edit().putBoolean(KEY_ALWAYS_SPEAKER, value).apply()

    /**
     * One-shot dismissal of the "silent + vibrate" explanation hint. Kept so a user who has already
     * seen and dismissed it does not get nudged again on a later prayer.
     */
    var vibrateOnlyHintShown: Boolean
        get() = prefs.getBoolean(KEY_VIBRATE_ONLY_HINT, false)
        set(value) = prefs.edit().putBoolean(KEY_VIBRATE_ONLY_HINT, value).apply()

    // ---- widget mute-once ---------------------------------------------------------------------

    /** Epoch millis of the single upcoming adhan the user silenced from the widget; 0 = none. */
    var mutedPrayerEpochMillis: Long
        get() = prefs.getLong(KEY_MUTED_PRAYER_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_MUTED_PRAYER_AT, value).apply()

    // ---- presentation -------------------------------------------------------------------------

    var display24Hour: Boolean
        get() = prefs.getBoolean(KEY_24H, App.locale().equals(Locale.US).not())
        set(value) = prefs.edit().putBoolean(KEY_24H, value).apply()

    var showHijri: Boolean
        get() = prefs.getBoolean(KEY_SHOW_HIJRI, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_HIJRI, value).apply()

    var showSunriseAndImsak: Boolean
        get() = prefs.getBoolean(KEY_SHOW_EXTRA, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_EXTRA, value).apply()

    var languageTag: String
        get() = prefs.getString(KEY_LANGUAGE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value).apply()

    /**
     * Arabic and Kurdish were dropped from the language picker, so a stored "ar" or "ku" tag can no
     * longer be displayed: the picker would show the user with no row selected while the app kept
     * using a language it no longer offers. Reset those two tags to "" (follow the system locale),
     * which shows the user Persian if their phone is Persian and English otherwise.
     *
     * Only [RETIRED_LANGUAGE_TAGS] are rewritten. Any other tag is left exactly as it was, so an
     * unrecognised value for some other reason keeps its existing behaviour. Idempotent: after the
     * first run the stored tag is no longer a retired one, so this becomes a no-op that never even
     * opens an editor.
     */
    private fun migrateRetiredLanguageTags() {
        val stored = prefs.getString(KEY_LANGUAGE, null) ?: return
        if (stored !in RETIRED_LANGUAGE_TAGS) return
        prefs.edit().putString(KEY_LANGUAGE, "").apply()
    }

    /**
     * The skeuo, neumo, clay, minimal, maximal, brutal and liquid palettes were removed, leaving
     * only the four lab palettes, so a stored value naming one of them must be rewritten: the picker
     * would show no row selected while the app quietly used glass anyway. Only [RETIRED_SKINS] are
     * rewritten; any other value is left
     * exactly as it was, for the same reason the language migration leaves unrecognised tags alone.
     * Idempotent: after the first run the stored value is no longer a retired one, so this becomes a
     * no-op that never even opens an editor.
     */
    private fun migrateRetiredSkins() {
        val stored = prefs.getString(KEY_SKIN, null) ?: return
        if (stored !in RETIRED_SKINS) return
        prefs.edit().putString(KEY_SKIN, SKIN_GLASS).apply()
    }

    var darkMode: Int
        get() = prefs.getInt(KEY_DARK_MODE, 0)
        set(value) = prefs.edit().putInt(KEY_DARK_MODE, value).apply()

    /**
     * The chosen style from the four palettes. A stored value that is no longer known falls back to
     * glass, because a name the style resolver cannot map must not leave the screen without a theme.
     */
    var skin: String
        get() = prefs.getString(KEY_SKIN, SKIN_GLASS)?.takeIf { it in SKINS } ?: SKIN_GLASS
        set(value) = prefs.edit().putString(KEY_SKIN, value).apply()

    /**
     * The chosen text typeface. A stored value that is no longer a known family falls back to the
     * device default, for the same reason the skin falls back to glass: a name the renderer cannot
     * map must not leave the text in an undefined state.
     */
    var fontFamily: String
        get() = prefs.getString(KEY_FONT_FAMILY, "default")?.takeIf { it in FONT_FAMILIES } ?: "default"
        set(value) = prefs.edit().putString(KEY_FONT_FAMILY, value).apply()

    /** Four text-size steps, stored so the reader's eyes - not the ROM's font scale - decide. */
    var fontSize: Int
        get() = prefs.getInt(KEY_FONT_SIZE, 0).coerceIn(0, 3)
        set(value) = prefs.edit().putInt(KEY_FONT_SIZE, value.coerceIn(0, 3)).apply()

    /**
     * The chosen composition of the main screen. A stored value that is no longer a known layout
     * falls back to arc, for the same reason the skin falls back to glass: a name the screen
     * cannot map must not leave it in an undefined state.
     */
    var layoutStyle: String
        get() = prefs.getString(KEY_LAYOUT_STYLE, LAYOUT_ARC)?.takeIf { it in LAYOUTS } ?: LAYOUT_ARC
        set(value) = prefs.edit().putString(KEY_LAYOUT_STYLE, value).apply()

    /**
     * The chosen arrangement of the top date/time header box. Independent of [layoutStyle]:
     * the layout styles the countdown card, the header style arranges the box above it. A stored
     * value no longer in [HEADER_STYLES] falls back to [HERO_CENTER], the same way the skin and
     * layout style fall back when a stored name no longer maps.
     */
    var headerStyle: String
        get() = prefs.getString(KEY_HEADER_STYLE, HERO_CENTER)?.takeIf { it in HEADER_STYLES } ?: HERO_CENTER
        set(value) = prefs.edit().putString(KEY_HEADER_STYLE, value).apply()

    // ---- Android 10 overlay workaround --------------------------------------------------------

    /** The ticker is opt-in: with no SYSTEM_ALERT_WINDOW grant the app degrades silently. */
    var overlayTickerEnabled: Boolean
        get() = prefs.getBoolean(KEY_OVERLAY, false)
        set(value) = prefs.edit().putBoolean(KEY_OVERLAY, value).apply()

    /**
     * Where the user last dropped the next-prayer ticker on screen. Shares the [overlay_x] /
     * [overlay_y] keys with [com.azangoo.adhan.overlay.OverlaySettings] so both read one source of
     * truth; this is where a batch of location/UI writes can atomically include the position too.
     */
    var overlayX: Int
        get() = prefs.getInt(KEY_OVERLAY_X, 0)
        set(value) = prefs.edit().putInt(KEY_OVERLAY_X, value).apply()

    var overlayY: Int
        get() = prefs.getInt(KEY_OVERLAY_Y, 0)
        set(value) = prefs.edit().putInt(KEY_OVERLAY_Y, value).apply()

    /** How the Adhan screen is brought up; see ui/AdhanLaunchMode. */
    var adhanLaunchMode: String
        get() = prefs.getString(KEY_LAUNCH_MODE, LAUNCH_FULL_SCREEN_INTENT) ?: LAUNCH_FULL_SCREEN_INTENT
        set(value) = prefs.edit().putString(KEY_LAUNCH_MODE, value).apply()

    var autoDismissAdhanScreen: Boolean
        get() = prefs.getBoolean(KEY_AUTO_DISMISS, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_DISMISS, value).apply()

    var keepScreenOnDuringAdhan: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)
        set(value) = prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()

    /** Which graphical Adhan playback screen style is active; see ui/AdhanScreenStyle. */
    var adhanScreenStyle: String
        get() = prefs.getString(KEY_ADHAN_SCREEN_STYLE, "mihrab") ?: "mihrab"
        set(value) = prefs.edit().putString(KEY_ADHAN_SCREEN_STYLE, value).apply()

    // ---- bookkeeping --------------------------------------------------------------------------

    var lastScheduledDay: String
        get() = prefs.getString(KEY_LAST_SCHEDULED, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_SCHEDULED, value).apply()

    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDED, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDED, value).apply()

    /**
     * Which onboarding-schema version has been completed on this install; see [OnboardingGate].
     * 0 means "never completed the wizard" (a legacy install or a fresh one that quit mid-flow),
     * 1 means the wizard has finished. Written only at the very end of the wizard, never earlier.
     */
    var onboardingVersion: Int
        get() = prefs.getInt(KEY_ONBOARDING_VERSION, 0)
        set(value) = prefs.edit().putInt(KEY_ONBOARDING_VERSION, value).apply()

    /**
     * True once [App.onCreate] confirmed this install is fresh. Kept distinct from [onboardingVersion]
     * so a user who dies inside the wizard still routes back into it on the next launch while the
     * version stays 0.
     */
    var freshInstallConfirmed: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_FRESH, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_FRESH, value).apply()

    var qiblaAdvanced: Boolean
        get() = prefs.getBoolean(KEY_QIBLA_ADVANCED, false)
        set(value) = prefs.edit().putBoolean(KEY_QIBLA_ADVANCED, value).apply()

    // ---- support prompt -----------------------------------------------------------------------

    /** 0 until the first launch stamps this install's PackageManager time; see [App.onCreate]. */
    var supportInstallAt: Long
        get() = prefs.getLong(KEY_SUPPORT_INSTALL_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_SUPPORT_INSTALL_AT, value).apply()

    /** Incremented once per process start in [App.onCreate]; gates the prompt on real use. */
    var supportOpenCount: Int
        get() = prefs.getInt(KEY_SUPPORT_OPEN_COUNT, 0)
        set(value) = prefs.edit().putInt(KEY_SUPPORT_OPEN_COUNT, value).apply()

    /** The user's answer to stage one; one of the [SupportPromptPolicy.STAGE_*] values. */
    var supportStage1: String
        get() = prefs.getString(KEY_SUPPORT_STAGE1, SupportPromptPolicy.STAGE_NONE)
            ?: SupportPromptPolicy.STAGE_NONE
        set(value) = prefs.edit().putString(KEY_SUPPORT_STAGE1, value).apply()

    var supportDonated: Boolean
        get() = prefs.getBoolean(KEY_SUPPORT_DONATED, false)
        set(value) = prefs.edit().putBoolean(KEY_SUPPORT_DONATED, value).apply()

    /** The user asked never to be shown the prompt again; outranks every other rule. */
    var supportDismissedForever: Boolean
        get() = prefs.getBoolean(KEY_SUPPORT_DISMISSED_FOREVER, false)
        set(value) = prefs.edit().putBoolean(KEY_SUPPORT_DISMISSED_FOREVER, value).apply()

    /** Epoch millis before which the prompt stays quiet; 0 means "not snoozed". */
    var supportSnoozedUntil: Long
        get() = prefs.getLong(KEY_SUPPORT_SNOOZED_UNTIL, 0L)
        set(value) = prefs.edit().putLong(KEY_SUPPORT_SNOOZED_UNTIL, value).apply()

    /** When the prompt was last actually put on screen, for support to read back. */
    var supportLastShownAt: Long
        get() = prefs.getLong(KEY_SUPPORT_LAST_SHOWN_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_SUPPORT_LAST_SHOWN_AT, value).apply()

    /** Debug-only preview toggle, default false; see [SupportPromptPolicy.decide]. */
    var supportDebugPreview: Boolean
        get() = prefs.getBoolean(KEY_SUPPORT_DEBUG_PREVIEW, false)
        set(value) = prefs.edit().putBoolean(KEY_SUPPORT_DEBUG_PREVIEW, value).apply()

    /**
     * Batches several [SharedPreferences.Editor] writes in a single commit, serialised with [saveLocation]
     * and any other grouped write through [writeLock], so a reader never sees a half-written group.
     */
    fun edit(block: android.content.SharedPreferences.Editor.() -> Unit) {
        synchronized(writeLock) {
            prefs.edit().apply(block).apply()
        }
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val MODE_GPS = "gps"
        const val MODE_CITY = "city"
        const val MODE_MANUAL = "manual"

        const val METHOD_MWL_DEFAULT = "MWL"
        const val METHOD_CUSTOM = "CUSTOM"

        const val LAUNCH_FULL_SCREEN_INTENT = "full_screen_intent"
        const val LAUNCH_HEADS_UP = "heads_up"
        const val LAUNCH_NOTIFICATION_ONLY = "notification_only"

        const val SKIN_GLASS = "glass"

        /** The four pickable palettes, in the order the picker shows them. */
        val SKINS = listOf("emerald", "turquoise", "oled", "celestial", "kashi", "glass", "ink")

        const val LAYOUT_ARC = "arc"
        const val LAYOUT_MINIMAL = "minimal"
        const val LAYOUT_CELESTIAL = "celestial"

        /** The pickable compositions, in the order the picker shows them. */
        val LAYOUTS = listOf(LAYOUT_ARC, LAYOUT_MINIMAL, LAYOUT_CELESTIAL)

        const val HERO_CENTER = "center"
        const val HERO_SPREAD = "spread"
        const val HERO_CHIPS = "chips"
        const val HERO_COLUMNS = "columns"
        const val HERO_TRIO = "trio"
        const val HERO_GLASS = "glass"
        val HEADER_STYLES = listOf("center", "spread", "chips", "columns", "trio", "glass")

        /** The pickable typefaces, in the order the picker shows them. */
        val FONT_FAMILIES = listOf("default", "vazir", "sahel", "shabnam", "samim", "gandom")

        /**
         * Language tags that used to be offered by the picker and have since been removed. Stored
         * values in here are migrated to "" (follow the system) exactly once; nothing else is.
         */
        private val RETIRED_LANGUAGE_TAGS = setOf("ar", "ku")

        /**
         * Palettes removed in the four-lab-skins rework. Stored values in here are migrated to
         * [SKIN_GLASS] exactly once; nothing else is.
         */
        private val RETIRED_SKINS = setOf("skeuo", "neumo", "clay", "minimal", "maximal", "brutal", "liquid")

        /**
         * The default preference file, named exactly the way the framework names it. Written out
         * here so the app does not carry `androidx.preference` - a library its hand-built settings
         * screen never uses - just to find a file name.
         */
        internal fun defaultPrefs(context: Context): SharedPreferences =
            context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)

        private const val KEY_LOCATION_MODE = "location_mode"
        private const val KEY_LAT_BITS = "lat_bits"
        private const val KEY_LNG_BITS = "lng_bits"
        private const val KEY_ELEVATION = "elevation"
        private const val KEY_CITY_NAME = "city_name"
        private const val KEY_COUNTRY = "country"
        private const val KEY_TIMEZONE = "timezone_id"
        private const val KEY_FIX_TIME = "location_fix_time"
        private const val KEY_METHOD = "calc_method"
        private const val KEY_CUSTOM_FAJR = "custom_fajr_angle"
        private const val KEY_CUSTOM_ISHA = "custom_isha_angle"
        private const val KEY_HANAFI = "hanafi_asr"
        private const val KEY_HIGH_LATITUDE = "high_latitude_rule"
        private const val KEY_ROUNDING = "rounding_rule"
        private const val KEY_OFFSET_MINUTES = "offset_minutes"
        private const val KEY_IMSAK_MINUTES = "imsak_minutes"
        private const val KEY_HIJRI_OFFSET = "hijri_offset"
        private const val KEY_PRAYER_ON = "prayer_on_"
        private const val KEY_PRE_REMINDER = "pre_reminder_"
        private const val KEY_SOUND = "sound_"
        private const val KEY_VIBRATE_ON = "vibrate_on_"
        private const val KEY_VIBRATE_PATTERN = "vibrate_pattern_"
        private const val KEY_FLASH_ON = "flash_"
        private const val KEY_DEFAULT_SOUND = "default_sound"
        private const val KEY_PRE_ADHAN_MESSAGE = "pre_adhan_message"
        private const val KEY_VOLUME = "volume"
        private const val KEY_VIBRATE = "vibrate"
        private const val KEY_QUIET_NOTIFICATION = "quiet_notification"
        private const val KEY_24H = "display_24h"
        private const val KEY_SHOW_HIJRI = "show_hijri"
        private const val KEY_SHOW_EXTRA = "show_extra_events"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_SKIN = "skin"
        private const val KEY_FONT_FAMILY = "font_family"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_LAYOUT_STYLE = "layout_style"
        private const val KEY_HEADER_STYLE = "header_style"
        private const val KEY_OVERLAY = "overlay_ticker"
        private const val KEY_LAUNCH_MODE = "adhan_launch_mode"
        private const val KEY_AUTO_DISMISS = "auto_dismiss_adhan"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_ADHAN_SCREEN_STYLE = "adhan_screen_style"
        private const val KEY_LAST_SCHEDULED = "last_scheduled_day"
        private const val KEY_ONBOARDED = "onboarding_done"
        private const val KEY_ONBOARDING_VERSION = "onboarding_version"
        private const val KEY_ONBOARDING_FRESH = "onboarding_fresh_install"
        private const val KEY_QIBLA_ADVANCED = "qibla_advanced"
        private const val KEY_SUPPORT_INSTALL_AT = "support_install_at"
        private const val KEY_SUPPORT_OPEN_COUNT = "support_open_count"
        private const val KEY_SUPPORT_STAGE1 = "support_stage1"
        private const val KEY_SUPPORT_DONATED = "support_donated"
        private const val KEY_SUPPORT_DISMISSED_FOREVER = "support_dismissed_forever"
        private const val KEY_SUPPORT_SNOOZED_UNTIL = "support_snoozed_until"
        private const val KEY_SUPPORT_LAST_SHOWN_AT = "support_last_shown_at"
        private const val KEY_SUPPORT_DEBUG_PREVIEW = "support_debug_preview"
        private const val KEY_ALWAYS_SPEAKER = "always_use_speaker"
        private const val KEY_VIBRATE_ONLY_HINT = "vibrate_only_hint_shown"
        private const val KEY_OVERLAY_X = "overlay_x"
        private const val KEY_OVERLAY_Y = "overlay_y"
        private const val KEY_MUTED_PRAYER_AT = "muted_prayer_at"

        /** Vibrate-off state; stored as a pattern id so the adhan path only branches on one value. */
        const val VIBRATE_NONE = 0

        /** A short single pulse, the default. */
        const val VIBRATE_SHORT = 1

        /** A long single pulse. */
        const val VIBRATE_LONG = 2

        /** A rapid on/off pulse train. */
        const val VIBRATE_PULSE = 3

        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore =
            instance ?: synchronized(this) {
                instance ?: SettingsStore(context.applicationContext).also { instance = it }
            }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(key: String, fallback: T): T =
        runCatching { java.lang.Enum.valueOf(T::class.java, prefs.getString(key, fallback.name)!!) }
            .getOrDefault(fallback)
}
