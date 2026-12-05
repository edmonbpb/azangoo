package com.azangoo.adhan.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.azangoo.adhan.Intents
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.PrayerLog
import com.azangoo.adhan.data.PrayerOutcome
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.notif.Notifier
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Handles the buttons on the alert notification: stop, snooze, dismiss.
 *
 * These run as broadcasts rather than as Activity callbacks because the user may answer the Adhan
 * from the lock screen without ever opening anything - which is exactly the interaction a Go device
 * user has on a small screen.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val prayer = Intents.prayerOf(intent)
        val eventId = intent.getIntExtra(Intents.EXTRA_EVENT_ID, 0)
        when (intent.action) {
            Intents.ACTION_STOP, Intents.ACTION_DISMISS -> {
                silence(appContext, prayer, eventId)
                AlarmScheduler.chainNext(appContext, LocalDateTime.now(ScheduleRepository.get(appContext).zone()))
            }
            Intents.ACTION_SNOOZE -> {
                AdhanService.stop(appContext)
                Notifier.cancel(appContext, Notifier.notificationIdFor(eventId))
                AlarmReceiver.forgetDelivery(eventId)
                // A snooze is a promise to ask again, so the "quiet for today" flag must not stand.
                AlarmReceiver.clearDismissed(appContext, prayer)
                snooze(appContext, prayer)
            }
            else -> Unit
        }
    }

    private fun silence(context: Context, prayer: Prayer, eventId: Int) {
        // A NOTIFICATION_ONLY alert never sounded; stopping it is not "the user silenced the adhan",
        // and rewriting the record would turn a correct "shown only" into a false accusation.
        val today = java.time.Instant.ofEpochMilli(System.currentTimeMillis())
            .atZone(ScheduleRepository.get(context).zone())
            .toLocalDate()
            .toString()
        val alreadyShownOnly = runCatching {
            PrayerLog.forDay(context, today)[prayer]?.outcome == PrayerOutcome.SHOWN_ONLY
        }.getOrDefault(false)
        if (!alreadyShownOnly) {
            runCatching { PrayerLog.record(context, prayer, PrayerOutcome.DISMISSED, "stop") }
        }
        AdhanService.stop(context)
        Notifier.cancel(context, Notifier.notificationIdFor(eventId))
        AlarmReceiver.markDismissed(context, prayer)
        // The event id is derived from prayer+day, so a snooze re-arms the same id. Without clearing
        // the dedup record the replay would be swallowed as a duplicate delivery.
        AlarmReceiver.forgetDelivery(eventId)
    }

    /**
     * A snooze is a one-off alarm, not a settings change: it persists nothing and rewrites nothing,
     * so it goes straight through the same scheduler the real events use.
     */
    private fun snooze(context: Context, prayer: Prayer) {
        val schedule = ScheduleRepository.get(context)
        val event = ScheduleRepository.Event(
            prayer = prayer,
            day = LocalDate.now(schedule.zone()),
            at = LocalDateTime.now(schedule.zone()).plusMinutes(SNOOZE_MINUTES),
            leadMinutes = 0,
            reminder = false,
            zone = schedule.zone()
        )
        AlarmScheduler.scheduleEvent(context, event)
    }

    private companion object {
        const val SNOOZE_MINUTES = 5L
    }
}
