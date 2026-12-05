package com.azangoo.adhan.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * One day of prayer times for one place, expressed in that place's civil time.
 *
 * Fajr, sunrise and isha are nullable because above ~48-49 deg latitude twilight never completes
 * in summer; [HighLatitudeRule] decides whether a fallback value is produced.
 */
data class PrayerTimes(
    val date: LocalDate,
    val zone: ZoneId,
    val fajr: LocalDateTime?,
    val sunrise: LocalDateTime?,
    val dhuhr: LocalDateTime,
    val asr: LocalDateTime?,
    val sunset: LocalDateTime,
    val maghrib: LocalDateTime,
    val isha: LocalDateTime?,
    /** Astronomical midnight: halfway from sunset to the next sunrise. */
    val midnight: LocalDateTime,
    /** Shar'i midnight: halfway from sunset to the next Fajr - the conventional end of Isha. */
    val shariMidnight: LocalDateTime,
    /** Start of the last third of the night (Tahajjud). */
    val lastThird: LocalDateTime,
    /** Fajr minus the safety window; when Imsak is enabled this is when eating stops. */
    val imsak: LocalDateTime?,
    val params: CalculationParameters
) {
    fun timeOf(prayer: Prayer): LocalDateTime? = when (prayer) {
        Prayer.FAJR -> fajr
        Prayer.SUNRISE -> sunrise
        Prayer.DHUHR -> dhuhr
        Prayer.ASR -> asr
        Prayer.MAGHRIB -> maghrib
        Prayer.ISHA -> isha
    }

    /** Next prayer today that is enabled, or null once the day's prayers are past. */
    fun timeForNext(now: LocalDateTime, enabled: Set<Prayer>): Pair<Prayer, LocalDateTime>? {
        for (p in Prayer.alarmOrder) {
            if (p !in enabled) continue
            val t = timeOf(p) ?: continue
            if (t.isAfter(now)) return p to t
        }
        return null
    }

    fun secondsUntilNext(now: LocalDateTime, enabled: Set<Prayer>): Long =
        timeForNext(now, enabled)?.let { Duration.between(now, it.second).seconds } ?: -1L

    /**
     * Most recent prayer time at or before [now], used only to anchor the progress bar so it fills
     * at a rate that matches the countdown beside it. Sunrise counts, because Maghrib really does
     * begin at sunset and the gap since Dhuhr would otherwise read as a stalled bar.
     */
    fun previousBefore(now: LocalDateTime): LocalDateTime? =
        listOf(fajr, sunrise, dhuhr, asr, maghrib, isha)
            .filterNotNull()
            .filter { !it.isAfter(now) }
            .maxOrNull()

    /** Day length in seconds, 0 when the sun never rises or never sets. */
    val dayLengthSeconds: Int
        get() {
            val rise = sunrise ?: return 0
            return Duration.between(rise, sunset).seconds.toInt()
        }

    /** True when a prayer's time is already inside a "just missed" window the app should show. */
    fun isExpired(prayer: Prayer, now: LocalDateTime): Boolean {
        val t = timeOf(prayer) ?: return false
        return now.isAfter(t)
    }
}

/**
 * Turns a [CalculationParameters] set plus a position into a [PrayerTimes].
 *
 * Solving happens on a continuous "hours since the unix epoch" axis, so half-hour and 45-minute
 * zones, the international date line, and DST transitions need no special cases.
 */
object PrayerTimeCalculator {

    private const val HALF_DAY = 43200.0

    /**
     * @param shadowOverride Asr shadow factor; when null the value inside [params] is used.
     * @param imsakMinutes minutes subtracted from Fajr for the Imsak reminder; 0 disables it.
     */
    fun calculate(
        date: LocalDate,
        coordinates: Coordinates,
        zone: ZoneId,
        params: CalculationParameters,
        shadowOverride: ShadowFactor? = null,
        imsakMinutes: Int = 0
    ): PrayerTimes {
        val today = SolarDay.of(date, coordinates, zone)
        val yesterday = SolarDay.of(date.minusDays(1), coordinates, zone)
        val tomorrow = SolarDay.of(date.plusDays(1), coordinates, zone)

        val sunriseFix = today.morningEvent(params.horizonDip)
        val sunsetFix = today.eveningEvent(params.horizonDip)
        // Inside the polar circles the sun neither rises nor sets. Printed timetables for those
        // places put sunrise, sunset and mid-day all on the same instant, so the day collapses to
        // a point and the night becomes the full 24 hours - which is what the portion rules below
        // then divide. Keeping null here would show "--" beside a real Dhuhr.
        val sunrise = sunriseFix ?: today.transitEpoch
        val sunset = sunsetFix ?: today.transitEpoch
        val yesterdaySunset = yesterday.eveningEvent(params.horizonDip) ?: yesterday.transitEpoch
        val tomorrowSunrise = tomorrow.morningEvent(params.horizonDip) ?: tomorrow.transitEpoch
        val tomorrowFajr = tomorrow.morningEvent(-params.fajrAngle)

        var fajr = today.morningEvent(-params.fajrAngle)
        var isha = if (params.ishaIntervalMinutes == null) today.eveningEvent(-params.ishaAngle) else null

        // Night boundaries the portion rules divide, measured from the dusk before dawn and from
        // this dusk to the next dawn.
        val nightBeforeDawn = (sunrise - yesterdaySunset).coerceAtLeast(1.0)
        val nightAfterDusk = (tomorrowSunrise - sunset).coerceAtLeast(1.0)

        val rule = params.highLatitudeRule
        if (rule != HighLatitudeRule.NONE) {
            // Where the twilight never completes there is no crossing to find and the rule supplies
            // the value. Where a crossing does exist it is still capped: a stretched summer twilight
            // would otherwise put Fajr hours before dawn and Isha hours after dusk, which is what the
            // portion rules exist to prevent. At low latitudes the cap never binds.
            val fajrLimit = sunrise - portionOfNight(rule, params.fajrAngle, nightBeforeDawn) * nightBeforeDawn
            val ishaLimit = sunset + portionOfNight(rule, params.ishaAngle, nightAfterDusk) * nightAfterDusk
            fajr = fajr?.let { max(it, fajrLimit) } ?: fajrLimit
            if (params.ishaIntervalMinutes == null) {
                isha = isha?.let { min(it, ishaLimit) } ?: ishaLimit
            }
        }

        val shadow = (shadowOverride ?: params.asrShadowFactor).value
        val dhuhr = today.transitEpoch + params.dhuhrMinutes * 60.0
        // Maghrib is sunset; each authority's own buffer arrives via PrayerAdjustments.
        val maghrib = sunset
        // Asr only exists between Dhuhr and Maghrib. In a polar night the sun never rises, so the
        // shadow rule resolves to an altitude below the horizon and its hour angle can land outside
        // the window; folding it back keeps the day's times monotonic for the alarm scheduler.
        val asr = today.asrTime(shadow)?.let { min(max(it, dhuhr), maghrib) }
        if (params.ishaIntervalMinutes != null) {
            isha = sunset + params.adjustments.maghrib * 60.0 + params.ishaIntervalMinutes * 60.0
        }

        val dawnByFajr = tomorrowFajr ?: tomorrowSunrise
        val shariMidnight = sunset + (dawnByFajr - sunset).coerceAtLeast(1.0) / 2.0
        val midnight = sunset + (tomorrowSunrise - sunset).coerceAtLeast(1.0) / 2.0
        val lastThird = sunset + (dawnByFajr - sunset).coerceAtLeast(1.0) * (2.0 / 3.0)

        fun at(epoch: Double): LocalDateTime =
            Instant.ofEpochSecond(params.roundingRule.apply(epoch).roundToLong())
                .atZone(zone).toLocalDateTime()

        fun local(epoch: Double?, prayer: Prayer): LocalDateTime? {
            epoch ?: return null
            return at(epoch + params.adjustments.forPrayer(prayer) * 60.0)
        }

        return PrayerTimes(
            date = date,
            zone = zone,
            fajr = local(fajr, Prayer.FAJR),
            sunrise = at(sunrise),
            dhuhr = local(dhuhr, Prayer.DHUHR)!!,
            asr = local(asr, Prayer.ASR),
            sunset = at(sunset),
            maghrib = local(maghrib, Prayer.MAGHRIB)!!,
            isha = local(isha, Prayer.ISHA),
            midnight = at(midnight),
            shariMidnight = at(shariMidnight),
            lastThird = at(lastThird),
            imsak = fajr?.let { at(it + params.adjustments.fajr * 60.0 - imsakMinutes * 60.0) }
                .takeIf { imsakMinutes > 0 },
            params = params
        )
    }

    /** Fraction of the night to use as the fajr/isha fallback under [rule]. */
    private fun portionOfNight(rule: HighLatitudeRule, angle: Double, nightSeconds: Double): Double =
        when (rule) {
            HighLatitudeRule.TWILIGHT_ANGLE -> angle / 60.0
            else -> if (rule.fajrPortion.isNaN()) rule.ishaPortion else rule.fajrPortion
        }

    /** Absolute difference in minutes between two instants; used by the accuracy tests. */
    fun diffMinutes(a: Double, b: Double): Double = abs(a - b) / 60.0
}

/**
 * Solar references for one civil day.
 *
 * [transitEpoch] is the instant of true (apparent) solar noon in epoch seconds - what Dhuhr is
 * measured from - not the midpoint of the clock day.
 */
class SolarDay private constructor(
    val date: LocalDate,
    val coordinates: Coordinates,
    val zone: ZoneId,
    val transitEpoch: Double,
    private val anchorAst: Double,
    private val declinationAtTransit: Double
) {

    companion object {
        fun of(date: LocalDate, coordinates: Coordinates, zone: ZoneId): SolarDay {
            val lng = coordinates.longitude
            // Any instant near mid-day works as the fixed-point seed.
            val seed = date.atTime(12, 0).atZone(zone).toEpochSecond().toDouble()

            fun ast(t: Double): Double =
                t / 3600.0 + lng / 15.0 +
                    Astronomy.solarCoordinates(Astronomy.julianDate(t)).equationOfTime

            fun solve(target: Double, from: Double): Double {
                var t = from
                // Apparent solar time advances ~1 hour per hour, so this converges immediately.
                // The residual is in hours, [t] in epoch seconds: scale before adding.
                repeat(4) { t += (target - ast(t)) * 3600.0 }
                return t
            }

            val cycle = ((ast(seed) - 12.0) / 24.0).roundToLong()
            val anchor = 12.0 + 24.0 * cycle
            val transit = solve(anchor, seed)
            val decl = Astronomy.solarCoordinates(Astronomy.julianDate(transit)).declination
            return SolarDay(date, coordinates, zone, transit, anchor, decl)
        }
    }

    private fun astAt(t: Double): Double =
        t / 3600.0 + coordinates.longitude / 15.0 +
            Astronomy.solarCoordinates(Astronomy.julianDate(t)).equationOfTime

    private fun solveForAst(target: Double, from: Double): Double {
        var t = from
        repeat(4) { t += (target - astAt(t)) * 3600.0 }
        return t
    }

    /**
     * Instant when the sun's centre is at [altitude], on the side of transit chosen by
     * [direction] (-1 morning, +1 evening). Declination is re-evaluated at the found instant,
     * which removes the ~20 s error a fixed mid-day declination causes at high latitudes.
     */
    private fun event(altitude: Double, direction: Double): Double? {
        var guess = transitEpoch
        var found: Double? = null
        repeat(3) {
            val dec = Astronomy.solarCoordinates(Astronomy.julianDate(guess)).declination
            val hour = Astronomy.hourAngleForAltitude(
                coordinates.latitude, dec, altitude, coordinates.elevation
            ) ?: return null
            found = solveForAst(anchorAst + direction * hour / 15.0, guess)
            guess = found!!
        }
        return found
    }

    fun morningEvent(altitude: Double): Double? = event(altitude, -1.0)

    fun eveningEvent(altitude: Double): Double? = event(altitude, +1.0)

    fun asrTime(shadowFactor: Double): Double? {
        var guess = transitEpoch + 6 * 3600
        var found: Double? = null
        repeat(3) {
            val dec = Astronomy.solarCoordinates(Astronomy.julianDate(guess)).declination
            val alt = Astronomy.asrAltitude(coordinates.latitude, dec, shadowFactor)
            val hour = Astronomy.hourAngleForAltitude(
                coordinates.latitude, dec, alt, coordinates.elevation
            ) ?: return null
            found = solveForAst(anchorAst + hour / 15.0, guess)
            guess = found!!
        }
        return found
    }

    /** Sun altitude at transit; used by the "sun has passed the meridian" diagnostic. */
    fun noonAltitude(): Double = Astronomy.sunAltitude(coordinates.latitude, declinationAtTransit, 0.0)
}
