package com.azangoo.adhan.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.PrayerLog
import com.azangoo.adhan.data.PrayerOutcome
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.notif.AdhanDisplayMode
import com.azangoo.adhan.notif.AdhanLaunchPlanner
import com.azangoo.adhan.notif.Notifier
import com.azangoo.adhan.ui.AdhanActivity
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

/**
 * The one entry point for every scheduled wake-up.
 *
 * Handling is deliberately split in two: the sound is handed to [AdhanService] first, because a
 * started foreground service cannot be blocked by Android 10's background-Activity-start rules,
 * and only afterwards is a display mode chosen. That ordering is the workaround - the call to
 * prayer is audible even when every visual path is refused.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        // A notification is drawn by the system, not by an Activity, so the language that
        // LocalizedActivity applies never reaches one. appContext deliberately stays raw: the
        // `as? App` foreground check below only succeeds on the real Application, and only the
        // notification builders need the localised view of the same context.
        val notifContext = App.effectiveContext(appContext)
        when (intent.action) {
            Intents.ACTION_REFRESH_POSITION -> {
                refreshPositionAndReschedule(appContext)
                return
            }
            Intents.ACTION_PLAY -> Unit
            else -> return
        }

        val prayer = Intents.prayerOf(intent)
        val eventId = intent.getIntExtra(Intents.EXTRA_EVENT_ID, prayer.name.hashCode())
        val reminder = intent.getBooleanExtra(Intents.EXTRA_REMINDER, false)
        val lead = intent.getIntExtra(Intents.EXTRA_LEAD_MINUTES, 0)
        val now = System.currentTimeMillis()

        // Covers the exact alarm and its inexact safety net racing each other.
        val previous = delivered.put(eventId, now)
        if (previous != null && now - previous < DEDUP_WINDOW_MS) {
            android.util.Log.i(TAG, "duplicate delivery for $eventId ignored")
            // Bookkeeping, never a fake failure: the prayer log must show this quiet delivery for
            // what it is rather than as noise masking the real outcome.
            runCatching { PrayerLog.record(appContext, prayer, PrayerOutcome.DUPLICATE_IGNORED, "dup=$eventId") }
            return
        }
        if (prayerKey(appContext, prayer) in dismissedToday) {
            android.util.Log.i(TAG, "prayer $prayer dismissed by the user today; staying quiet")
            return
        }

        val pendingResult = goAsync()
        val settings = SettingsStore.get(appContext)
        val zone = ScheduleRepository.get(appContext).zone()
        if (reminder) {
            val event = ScheduleRepository.Event(
                prayer = prayer,
                day = LocalDate.now(zone),
                at = LocalDateTime.now(zone),
                leadMinutes = lead,
                reminder = true,
                zone = zone
            )
            Notifier.post(notifContext, Notifier.ID_SERVICE_BASE + eventId, Notifier.preReminder(notifContext, event))
            AlarmScheduler.chainNext(appContext, LocalDateTime.now(zone))
            pendingResult.finish()
            return
        }
        if (!settings.isEnabled(prayer)) {
            runCatching { PrayerLog.record(appContext, prayer, PrayerOutcome.DISABLED, "off") }
            AlarmScheduler.chainNext(appContext, LocalDateTime.now(zone))
            pendingResult.finish()
            return
        }

        val mode = runCatching { AdhanLaunchPlanner.plan(appContext) }
            .getOrDefault(AdhanDisplayMode.HEADS_UP)
        if (mode != AdhanDisplayMode.NOTIFICATION_ONLY) {
            // The Adhan may run for minutes; keep it off the broadcast thread but stay inside the
            // foreground-service grace window by starting the service synchronously.
            AdhanService.start(appContext, prayer, eventId)
        }
        val screen = AdhanActivity.intent(appContext, prayer, eventId)
        val posted = runCatching {
            Notifier.post(
                notifContext,
                Notifier.notificationIdFor(eventId),
                Notifier.prayerAlert(notifContext, prayer, eventId, mode, screen)
            )
        }.onFailure { android.util.Log.e(TAG, "could not post the alert", it) }.isSuccess
        // Only claim "a notification appeared" once it actually did: a failed post is silence too.
        if (mode == AdhanDisplayMode.NOTIFICATION_ONLY && posted) {
            runCatching {
                PrayerLog.record(appContext, prayer, PrayerOutcome.SHOWN_ONLY, "mode=NOTIFICATION_ONLY")
            }
        }

        // With the overlay grant the ROM also permits a direct start, which is what makes the
        // screen appear instantly instead of after the intent is dispatched. The same is true
        // whenever one of our own screens is already on top: a foreground process may start its
        // own Activity on every release this app supports, with no permission involved, and on
        // Android 14+ the full-screen intent itself is withheld while the screen is on.
        val app = appContext as? App
        if (app?.isInForeground == true || AdhanLaunchPlanner.mayStartActivityDirectly(appContext)) {
            runCatching { appContext.startActivity(screen) }
                .onFailure { android.util.Log.w(TAG, "direct start refused", it) }
        }

        AlarmScheduler.chainNext(appContext, LocalDateTime.now(zone))
        pendingResult.finish()
    }

    /**
     * Daily position refresh. Flying to another timezone is the one thing that can silently make
     * every stored alarm wrong, so this runs before Fajr each day and from the main screen.
     */
    private fun refreshPositionAndReschedule(context: Context) {
        val settings = SettingsStore.get(context)
        if (settings.locationMode != SettingsStore.MODE_GPS || !LocationController.hasPermission(context)) {
            AlarmScheduler.rescheduleAll(context, "daily")
            return
        }
        val pendingResult = goAsync()
        val completion = BroadcastCompletion { pendingResult.finish() }
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        // Never leave the broadcast hanging if the fix callback is dropped.
        val timeout = Runnable {
            completion.finishOnce {
                runCatching { AlarmScheduler.rescheduleAll(context, "position-timeout") }
            }
        }
        handler.postDelayed(timeout, 35_000)
        LocationController.updatePosition(context) {
            handler.removeCallbacks(timeout)
            val won = completion.finishOnce {
                runCatching { AlarmScheduler.rescheduleAll(context, "position-refresh") }
            }
            // Timeout may have finished the broadcast first, but a fresh position could still
            // have been persisted; reschedule tardily without finishing the PendingResult again.
            if (!won) {
                runCatching { AlarmScheduler.rescheduleAll(context, "position-refresh-late") }
            }
        }
    }

    private fun prayerKey(context: Context, prayer: Prayer): String =
        LocalDate.now(ScheduleRepository.get(context).zone()).toString() + "/" + prayer.name

    companion object {
        private const val TAG = "AlarmReceiver"
        private const val DEDUP_WINDOW_MS = 5 * 60_000L
        private val delivered = ConcurrentHashMap<Int, Long>()
        private val dismissedToday = mutableSetOf<String>()

        /** Called from the alert's delete/close action. */
        fun markDismissed(context: Context, prayer: Prayer) {
            val key = keyFor(context, prayer)
            // Yesterday's entries would otherwise live for the life of the process.
            if (dismissedToday.size > MAX_DISMISSALS) dismissedToday.clear()
            dismissedToday.add(key)
        }

        fun clearDismissed(context: Context, prayer: Prayer) {
            dismissedToday.remove(keyFor(context, prayer))
        }

        fun clearDismissals() = dismissedToday.clear()

        /** Lets a deliberately re-armed event (a snooze) through the dedup window. */
        fun forgetDelivery(eventId: Int) {
            delivered.remove(eventId)
        }

        private fun keyFor(context: Context, prayer: Prayer): String =
            LocalDate.now(ScheduleRepository.get(context).zone()).toString() + "/" + prayer.name

        private const val MAX_DISMISSALS = 12
    }
}
