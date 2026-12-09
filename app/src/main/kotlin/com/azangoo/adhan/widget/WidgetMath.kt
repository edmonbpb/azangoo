package com.azangoo.adhan.widget

import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.core.PrayerTimes
import java.time.LocalDate
import java.time.LocalDateTime

enum class SlotState { PAST, NEXT, UPCOMING }

data class StripCell(val prayer: Prayer, val at: LocalDateTime, val state: SlotState)

/** The arithmetic behind the widgets, kept free of Android so a JVM test can pin it. */
object WidgetMath {

    /** The five strip cells, in the order the layouts draw them. */
    private val STRIP_ORDER = listOf(
        Prayer.FAJR, Prayer.SUNRISE, Prayer.DHUHR, Prayer.MAGHRIB, Prayer.ISHA
    )

    /** Five cells in [STRIP_ORDER]; a prayer with no time for the day is dropped, not shown empty. */
    fun strip(
        times: PrayerTimes,
        enabled: Set<Prayer>,
        next: Prayer?,
        now: LocalDateTime
    ): List<StripCell> = STRIP_ORDER.mapNotNull { prayer ->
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
