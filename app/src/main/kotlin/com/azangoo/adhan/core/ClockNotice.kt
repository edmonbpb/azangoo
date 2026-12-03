package com.azangoo.adhan.core

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Whether the phone's clock agrees with the official clock of the country the user follows.
 *
 * The app is offline, so it cannot ask a time server. The one official clock it can know offline is the
 * set of offset rules inside `java.time` for the chosen city's zone - those rules are the country's law,
 * including its daylight-saving steps, not a guess. Two things are therefore checkable:
 *
 * - the phone sits in a different zone from the city, or on the other side of a DST step, so the clock on
 *   screen is minutes away from the official one;
 * - the phone's clock is set by hand (automatic time, or automatic time zone, switched off), so nothing
 *   keeps it right and it may already be wrong by an amount no offline app can measure.
 *
 * A phone in the right zone with both switches on is reported as agreeing. That is an honest limit: a few
 * seconds of drift cannot be measured without a network, and a skew that small does not move a prayer
 * time by a minute. The card is a warning about a clock that is demonstrably wrong, never a claim that
 * a silent clock is exactly right.
 */
data class ClockNotice(
    val kind: Kind,
    /** Official clock minus phone clock, in whole minutes; zero unless [kind] is ZONE_MISMATCH. */
    val driftMinutes: Long,
    val deviceOffset: ZoneOffset,
    val officialOffset: ZoneOffset
) {
    enum class Kind { NONE, ZONE_MISMATCH, MANUAL_CLOCK }

    val isWarning: Boolean get() = kind != Kind.NONE

    /** The distance without a sign, for a message that must not print a plus or a minus. */
    val minutesAway: Long get() = if (driftMinutes < 0) -driftMinutes else driftMinutes
}

object ClockCheck {

    /**
     * Compares one instant in the phone's zone rules with the same instant in the city's.
     *
     * [autoTime] and [autoTimeZone] are `Settings.Global.AUTO_TIME` / `AUTO_TIME_ZONE`: false means the
     * user set that part by hand, which is exactly the case a warning has to cover.
     */
    fun at(
        instant: Instant,
        deviceZone: ZoneId,
        officialZone: ZoneId,
        autoTime: Boolean,
        autoTimeZone: Boolean
    ): ClockNotice {
        val deviceOffset = deviceZone.rules.getOffset(instant)
        val officialOffset = officialZone.rules.getOffset(instant)
        val drift = ((officialOffset.totalSeconds - deviceOffset.totalSeconds) / 60).toLong()
        val kind = when {
            drift != 0L -> ClockNotice.Kind.ZONE_MISMATCH
            !autoTime || !autoTimeZone -> ClockNotice.Kind.MANUAL_CLOCK
            else -> ClockNotice.Kind.NONE
        }
        return ClockNotice(kind, drift, deviceOffset, officialOffset)
    }
}
