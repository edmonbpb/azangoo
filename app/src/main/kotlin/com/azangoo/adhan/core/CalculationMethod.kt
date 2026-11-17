package com.azangoo.adhan.core

import com.azangoo.adhan.R

/**
 * The calculation authorities the app ships with. The twilight angles, Maghrib buffers and Isha
 * intervals below were read back from a reference implementation's echoed `meta` block rather than
 * transcribed by hand, and `PrayerTimesFixtureTest` re-checks each one against recorded fixtures
 * (see tools/fetch_prayer_fixtures.py).
 */
object CalculationMethod {

    val MUSLIM_WORLD_LEAGUE = CalculationParameters(
        id = "MWL", fajrAngle = 18.0, ishaAngle = 17.0
    )

    val ISNA = CalculationParameters(
        id = "ISNA", fajrAngle = 15.0, ishaAngle = 15.0
    )

    val EGYPTIAN = CalculationParameters(
        id = "EGYPTIAN", fajrAngle = 19.5, ishaAngle = 17.5
    )

    val MAKKAH = CalculationParameters(
        id = "MAKKAH", fajrAngle = 18.5, ishaAngle = 0.0, ishaIntervalMinutes = 90
    )

    val KARACHI = CalculationParameters(
        id = "KARACHI", fajrAngle = 18.0, ishaAngle = 18.0
    )

    val DUBAI = CalculationParameters(
        id = "DUBAI", fajrAngle = 18.2, ishaAngle = 18.2
    )

    val QATAR = CalculationParameters(
        id = "QATAR", fajrAngle = 18.0, ishaAngle = 0.0, ishaIntervalMinutes = 90
    )

    val KUWAIT = CalculationParameters(
        id = "KUWAIT", fajrAngle = 18.0, ishaAngle = 17.5
    )

    val GULF = CalculationParameters(
        id = "GULF", fajrAngle = 19.5, ishaAngle = 0.0, ishaIntervalMinutes = 90
    )

    val SINGAPORE = CalculationParameters(
        id = "SINGAPORE", fajrAngle = 20.0, ishaAngle = 18.0
    )

    val MALAYSIA = CalculationParameters(
        id = "MALAYSIA", fajrAngle = 20.0, ishaAngle = 18.0
    )

    val INDONESIA = CalculationParameters(
        id = "INDONESIA", fajrAngle = 20.0, ishaAngle = 18.0
    )

    val TURKEY = CalculationParameters(
        id = "TURKEY", fajrAngle = 18.0, ishaAngle = 17.0,
        highLatitudeRule = HighLatitudeRule.TWILIGHT_ANGLE,
        roundingRule = RoundingRule.NONE
    )

    val TEHRAN = CalculationParameters(
        id = "TEHRAN", fajrAngle = 17.7, ishaAngle = 14.0,
        adjustments = PrayerAdjustments(maghrib = 4.5)
    )

    val MOROCCO = CalculationParameters(
        id = "MOROCCO", fajrAngle = 19.0, ishaAngle = 17.0
    )

    val ALGERIA = CalculationParameters(
        id = "ALGERIA", fajrAngle = 18.0, ishaAngle = 17.0
    )

    val TUNISIA = CalculationParameters(
        id = "TUNISIA", fajrAngle = 18.0, ishaAngle = 18.0
    )

    val UOIF_FRANCE = CalculationParameters(
        id = "UOIF", fajrAngle = 12.0, ishaAngle = 12.0
    )

    val RUSSIA = CalculationParameters(
        id = "RUSSIA", fajrAngle = 16.0, ishaAngle = 15.0
    )

    val JORDAN = CalculationParameters(
        id = "JORDAN", fajrAngle = 18.0, ishaAngle = 18.0,
        adjustments = PrayerAdjustments(maghrib = 5.0)
    )

    val LISBON = CalculationParameters(
        id = "LISBON", fajrAngle = 18.0, ishaAngle = 0.0, ishaIntervalMinutes = 77,
        adjustments = PrayerAdjustments(maghrib = 3.0)
    )

    val JAFARI = CalculationParameters(
        id = "JAFARI", fajrAngle = 16.0, ishaAngle = 14.0,
        adjustments = PrayerAdjustments(maghrib = 4.0)
    )

    val MOON_SIGHTING_COMMITTEE = CalculationParameters(
        id = "MOONSIGHTING", fajrAngle = 18.0, ishaAngle = 18.0
    )

    /** A user-defined authority built from raw angles. */
    fun custom(fajrAngle: Double, ishaAngle: Double) = CalculationParameters(
        id = "CUSTOM", fajrAngle = fajrAngle, ishaAngle = ishaAngle
    )

    val all by lazy {
        listOf(
            MUSLIM_WORLD_LEAGUE, ISNA, EGYPTIAN, MAKKAH, KARACHI, DUBAI, QATAR, KUWAIT, GULF,
            SINGAPORE, MALAYSIA, INDONESIA, TURKEY, TEHRAN, MOROCCO, ALGERIA, TUNISIA,
            UOIF_FRANCE, RUSSIA, JORDAN, LISBON, JAFARI, MOON_SIGHTING_COMMITTEE
        )
    }

    fun byId(id: String): CalculationParameters =
        all.firstOrNull { it.id == id } ?: MUSLIM_WORLD_LEAGUE

    /**
     * Resource id of the human-readable name of [id], for the settings spinner and the header line.
     *
     * These are proper nouns - the name of a moon-sighting authority - so they live in strings.xml
     * instead of Kotlin: a Persian reader needs them transliterated, not translated, and no amount
     * of `Locale` plumbing can put an institution name in another script.
     *
     * The `else` branch is not decorative: [custom] and `SettingsStore.METHOD_CUSTOM` both put
     * "CUSTOM" through this picker, so a hand-built angle pair still needs a name.
     */
    fun labelRes(id: String): Int = when (id) {
        "MWL" -> R.string.method_mwl
        "ISNA" -> R.string.method_isna
        "EGYPTIAN" -> R.string.method_egyptian
        "MAKKAH" -> R.string.method_makkah
        "KARACHI" -> R.string.method_karachi
        "DUBAI" -> R.string.method_dubai
        "QATAR" -> R.string.method_qatar
        "KUWAIT" -> R.string.method_kuwait
        "GULF" -> R.string.method_gulf
        "SINGAPORE" -> R.string.method_singapore
        "MALAYSIA" -> R.string.method_malaysia
        "INDONESIA" -> R.string.method_indonesia
        "TURKEY" -> R.string.method_turkey
        "TEHRAN" -> R.string.method_tehran
        "MOROCCO" -> R.string.method_morocco
        "ALGERIA" -> R.string.method_algeria
        "TUNISIA" -> R.string.method_tunisia
        "UOIF" -> R.string.method_uoif_france
        "RUSSIA" -> R.string.method_russia
        "JORDAN" -> R.string.method_jordan
        "LISBON" -> R.string.method_lisbon
        "JAFARI" -> R.string.method_jafari
        "MOONSIGHTING" -> R.string.method_moonsighting
        else -> R.string.method_custom
    }
}
