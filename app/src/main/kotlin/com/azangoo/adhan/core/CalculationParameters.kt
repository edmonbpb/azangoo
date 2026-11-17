package com.azangoo.adhan.core

/** The five obligatory prayers plus the informative events the UI shows. */
enum class Prayer(val order: Int) {
    FAJR(0),
    SUNRISE(1),
    DHUHR(2),
    ASR(3),
    MAGHRIB(4),
    ISHA(5);

    /** SUNRISE is an event, not an obligatory prayer, so it never alarms on its own. */
    val isObligatory: Boolean get() = this != SUNRISE

    companion object {
        val alarmOrder = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)
    }
}

/**
 * Per-prayer manual correction in minutes, applied after the astronomical value.
 * Fractional minutes exist because some authorities define Maghrib as sunset + 4.5 min.
 */
data class PrayerAdjustments(
    val fajr: Double = 0.0,
    val sunrise: Double = 0.0,
    val dhuhr: Double = 0.0,
    val asr: Double = 0.0,
    val maghrib: Double = 0.0,
    val isha: Double = 0.0
) {
    fun forPrayer(prayer: Prayer): Double = when (prayer) {
        Prayer.FAJR -> fajr
        Prayer.SUNRISE -> sunrise
        Prayer.DHUHR -> dhuhr
        Prayer.ASR -> asr
        Prayer.MAGHRIB -> maghrib
        Prayer.ISHA -> isha
    }

    operator fun plus(other: PrayerAdjustments) = PrayerAdjustments(
        fajr + other.fajr, sunrise + other.sunrise, dhuhr + other.dhuhr,
        asr + other.asr, maghrib + other.maghrib, isha + other.isha
    )

    companion object {
        fun of(minutes: Double) = PrayerAdjustments(minutes, minutes, minutes, minutes, minutes, minutes)
        val NONE = PrayerAdjustments()
    }
}

/**
 * What to do when a twilight never occurs (high latitudes in summer) or when the conventional
 * fajr/isha would fall inside another prayer's window.
 */
enum class HighLatitudeRule(val fajrPortion: Double, val ishaPortion: Double) {
    /** Leave the value null; the UI shows "--" and no alarm is scheduled. */
    NONE(Double.NaN, Double.NaN),

    /** Half of the night. */
    MIDDLE_OF_THE_NIGHT(0.5, 0.5),

    /** One seventh of the night (Muslim World League recommendation). */
    SEVENTH_OF_THE_NIGHT(1.0 / 7.0, 1.0 / 7.0),

    /** Forty percent of the night (Ahl al-Bayt tradition). */
    AHLUL_BAYT(0.4, 0.4),

    /** angle/60 of the night, measured from sunrise/sunset (Diyanet & Turkish style). */
    TWILIGHT_ANGLE(Double.NaN, Double.NaN);

    val isNone: Boolean get() = this == NONE
}

enum class ShadowFactor(val value: Double) {
    /** Shafi'i, Maliki, Hanbali. */
    STANDARD(1.0),

    /** Hanafi. */
    HANAFI(2.0)
}

enum class RoundingRule {
    /** Truncate to the second; the UI decides how to display. */
    NONE,

    /** Nearest whole minute (default, matches most printed timetables). */
    MINUTE,

    /** Round up to the next 1/4 hour, as used by some Saudi timetables. */
    QUARTER_HOUR,

    /** Round up to the next 5 minutes (the "ihtiyat" style used in parts of Turkey). */
    FIVE_MINUTES;

    fun apply(epochSeconds: Double): Double = when (this) {
        NONE -> epochSeconds
        MINUTE -> Astronomy.ceilTo(epochSeconds, 60.0)
        QUARTER_HOUR -> Astronomy.ceilTo(epochSeconds, 900.0)
        FIVE_MINUTES -> Astronomy.ceilTo(epochSeconds, 300.0)
    }
}

/**
 * Everything that distinguishes one published timetable authority from another.
 * Angles are the sun's geometric altitude below the horizon in degrees.
 */
data class CalculationParameters(
    val id: String,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaIntervalMinutes: Int? = null,
    val maghribAngle: Double? = null,
    val dhuhrMinutes: Int = 0,
    val adjustments: PrayerAdjustments = PrayerAdjustments.NONE,
    val highLatitudeRule: HighLatitudeRule = HighLatitudeRule.SEVENTH_OF_THE_NIGHT,
    val roundingRule: RoundingRule = RoundingRule.MINUTE,
    val asrShadowFactor: ShadowFactor = ShadowFactor.STANDARD,
    /** Sunset depression override, degrees. -0.833 is sea level. */
    val horizonDip: Double = Astronomy.STANDARD_ALTITUDE
)
