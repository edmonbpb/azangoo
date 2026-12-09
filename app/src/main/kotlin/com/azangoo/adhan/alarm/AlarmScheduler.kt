package com.azangoo.adhan.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import com.azangoo.adhan.Intents
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.PrayerLog
import com.azangoo.adhan.data.PrayerOutcome
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.overlay.OverlayAccess
import com.azangoo.adhan.widget.WidgetUpdater
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Exact, Doze-proof scheduling that keeps only one exact alarm in flight.
 *
 * Why it is shaped this way on a low-RAM device with an aggressive ROM:
 *  - `setExactAndAllowWhileIdle` because inexact alarms are deferred by up to 30 minutes in Doze,
 *    which is fatal for a prayer app.
 *  - Only the *next* event is registered; the receiver re-arms the one after it. Five exact alarms
 *    per day cost wakelocks and, on Android 12+, eat the per-app exact-alarm allowance.
 *  - Each exact alarm is paired with an inexact safety-net alarm 90 s later. If the ROM drops or
 *    reorders the exact one, the net still fires, and [AlarmReceiver] refuses a second delivery of
 *    the same armed instant so the user never hears the Adhan twice.
 *  - From API 31 the platform elongates any `setWindow` under 10 minutes, so the net can land up to
 *    ~11.5 minutes late. That is why the de-duplication keys on the armed instant rather than on a
 *    time window: a late net shares the exact alarm's key and is swallowed, while a re-arm (snooze,
 *    city correction) carries a new instant and is allowed through.
 */
object AlarmScheduler {

    private const val TAG = "AlarmScheduler"
    private const val HORIZON_DAYS = 3
    private const val NET_REQUEST_OFFSET = 7

    /** Cancel everything and re-arm from the current settings. Call after any change. */
    fun rescheduleAll(context: Context, reason: String = "manual") {
        val appContext = context.applicationContext
        // Every caller of this method is a change the widget must reflect: a settings edit, a new
        // city, a clock or timezone jump, boot, or onboarding finishing. Updating here, before the
        // early return below, also repaints the "Not set" state on an install with no position.
        runCatching { WidgetUpdater.updateAll(appContext) }
        cancelAll(appContext)
        val schedule = ScheduleRepository.get(appContext)
        val next = schedule.next(LocalDateTime.now(schedule.zone())) ?: run {
            android.util.Log.i(TAG, "no enabled prayer; nothing to schedule ($reason)")
            return
        }
        // Only mark the day as scheduled when an alarm was actually armed: a no-position build must
        // not claim it scheduled the next day.
        if (scheduleEvent(appContext, next)) {
            SettingsStore.get(appContext).lastScheduledDay = next.day.toString()
            android.util.Log.i(TAG, "scheduled ${next.prayer} at ${next.at} ($reason)")
        }
    }

    /**
     * Arm the exact alarm plus its safety net for one event.
     * @return true when the alarms were armed, false when no position made scheduling impossible (the
     *   [NOT_SCHEDULED] "no-coords" early return).
     */
    fun scheduleEvent(context: Context, event: ScheduleRepository.Event): Boolean {
        val appContext = context.applicationContext
        // No position means no way to compute a meaningful next time; say why instead of scheduling
        // something the user never asked for. This is the genuinely-not-ready case, not a permission
        // denial, so it is logged even on the quiet paths.
        if (!SettingsStore.get(appContext).hasCoordinates) {
            runCatching {
                PrayerLog.record(appContext, event.prayer, PrayerOutcome.NOT_SCHEDULED, "no-coords")
            }
            return false
        }
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = event.epochMillis.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        val pending = pendingFor(context, event, NET_REQUEST_OFFSET)
        if (OverlayAccess.canScheduleExactAlarms(context)) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } catch (_: SecurityException) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                // The ROM refused an exact alarm despite the grant; note why it may be late. Logged
                // only on this security fallback, never on the ordinary no-grant path, so a healthy
                // install does not accumulate noise entries.
                runCatching {
                    PrayerLog.record(appContext, event.prayer, PrayerOutcome.NOT_SCHEDULED, "security-ex")
                }
            }
        } else {
            // Without the exact-alarm grant this is the best the platform allows; the notification
            // still appears and the permission-health screen explains what to turn on.
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
        val net = pendingFor(context, event, 0)
        manager.setWindow(
            AlarmManager.RTC_WAKEUP,
            triggerAt + 90_000L,
            60_000L,
            net
        )
        return true
    }

    /** Called by the receiver once an event has been handled. */
    fun chainNext(context: Context, from: LocalDateTime) {
        val appContext = context.applicationContext
        val schedule = ScheduleRepository.get(appContext)
        schedule.upcoming(from, 2).firstOrNull()?.let { scheduleEvent(appContext, it) }
        // The prayer that just fired has moved past; the widget must show the next one now rather
        // than waiting for a settings edit.
        runCatching { WidgetUpdater.updateAll(appContext) }
    }

    fun cancelAll(context: Context) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val schedule = ScheduleRepository.get(context)
        val from = LocalDateTime.now(schedule.zone()).minusDays(1)
        for (offset in 0..HORIZON_DAYS) {
            val day = from.toLocalDate().plusDays(offset.toLong())
            for (prayer in Prayer.alarmOrder) {
                val at = runCatching { schedule.timesFor(day).timeOf(prayer) }.getOrNull() ?: continue
                val event = ScheduleRepository.Event(prayer, day, at, 0, false, schedule.zone())
                manager.cancel(pendingFor(context, event, NET_REQUEST_OFFSET))
                manager.cancel(pendingFor(context, event, 0))
                val lead = SettingsStore.get(context).preReminderMinutes(prayer)
                if (lead > 0) {
                    val reminder = event.copy(at = at.minusMinutes(lead.toLong()), leadMinutes = lead, reminder = true)
                    manager.cancel(pendingFor(context, reminder, NET_REQUEST_OFFSET))
                    manager.cancel(pendingFor(context, reminder, 0))
                }
            }
        }
    }

    private fun pendingFor(
        context: Context,
        event: ScheduleRepository.Event,
        requestOffset: Int
    ): PendingIntent {
        // Both the exact alarm and its net use this one builder, deliberately: the receiver's
        // duplicate guard keys on the identical extras (event id plus armed instant), so any drift
        // between the two would turn the net into a second playback. Only the request code differs.
        return PendingIntent.getBroadcast(
            context.applicationContext,
            event.id + requestOffset,
            Intents.alarm(context, event),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Used by the diagnostics screen. */
    fun describeNext(context: Context): String {
        val schedule = ScheduleRepository.get(context)
        val next = schedule.next(LocalDateTime.now(schedule.zone())) ?: return "—"
        return "${next.prayer} · ${next.at}"
    }
}
