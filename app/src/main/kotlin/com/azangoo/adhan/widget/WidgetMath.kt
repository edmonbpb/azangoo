package com.azangoo.adhan.widget

import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.core.PrayerTimes
import java.time.LocalDate
import java.time.LocalDateTime

enum class SlotState { PAST, NEXT, UPCOMING }

data class StripCell(val prayer: Prayer, val at: LocalDateTime, val state: SlotState)

/** The arithmetic behind the widgets, kept free of Android so a JVM test can pin it. */
object WidgetMath {

    /** The five daily prayers in chronological order, for the 4x2 horizontal strip. */
    val DAILY_FIVE = listOf(
        Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA
    )

    /** All six solar/prayer slots in chronological order, for the roomy 4x3 grid. */
    val FULL_SIX = listOf(
        Prayer.FAJR, Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA
    )

    /** Five daily prayer cells in [DAILY_FIVE] order; missing high-latitude slots are skipped. */
    fun strip(
        times: PrayerTimes,
        enabled: Set<Prayer>,
        next: Prayer?,
        now: LocalDateTime
    ): List<StripCell> = buildStrip(DAILY_FIVE, times, enabled, next, now)

    /** All six slots in [FULL_SIX] order for the 4x3 widget. */
    fun fullStrip(
        times: PrayerTimes,
        enabled: Set<Prayer>,
        next: Prayer?,
        now: LocalDateTime
    ): List<StripCell> = buildStrip(FULL_SIX, times, enabled, next, now)

    private fun buildStrip(
        order: List<Prayer>,
        times: PrayerTimes,
        enabled: Set<Prayer>,
        next: Prayer?,
        now: LocalDateTime
    ): List<StripCell> = order.mapNotNull { prayer ->
        val at = times.timeOf(prayer) ?: return@mapNotNull null
        // Past wins at the exact boundary: the adhan for that moment has already begun.
        val state = when {
            !at.isAfter(now) -> SlotState.PAST
            prayer == next && prayer in enabled -> SlotState.NEXT
            else -> SlotState.UPCOMING
        }
        StripCell(prayer, at, state)
    }

    /** Elapsed share of the window as 0..100; never throws, whatever the caller hands over. */
    fun percent(previous: LocalDateTime?, next: LocalDateTime?, now: LocalDateTime): Int {
        if (previous == null || next == null) return 0
        if (!next.isAfter(previous)) return 0
        if (!now.isBefore(next)) return 100
        val total = java.time.Duration.between(previous, next).toMillis()
        if (total <= 0L) return 0
        val elapsed = java.time.Duration.between(previous, now).toMillis()
        return (elapsed * 100L / total).toInt().coerceIn(0, 100)
    }

    /** True when [next] falls on a later calendar day than [today]. */
    fun isTomorrow(next: LocalDateTime?, today: LocalDate): Boolean =
        next != null && next.toLocalDate().isAfter(today)
}
