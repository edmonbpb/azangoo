package com.azangoo.adhan

import android.content.Context
import android.content.Intent
import com.azangoo.adhan.alarm.AdhanService
import com.azangoo.adhan.alarm.AlarmReceiver
import com.azangoo.adhan.alarm.NotificationActionReceiver
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.overlay.OverlayService
import com.azangoo.adhan.ui.AboutActivity
import com.azangoo.adhan.ui.AdhanActivity
import com.azangoo.adhan.ui.CityPickerActivity
import com.azangoo.adhan.ui.MainActivity
import com.azangoo.adhan.ui.OnboardingActivity
import com.azangoo.adhan.ui.PermissionHealthActivity
import com.azangoo.adhan.ui.PrayerLogActivity
import com.azangoo.adhan.ui.QiblaActivity
import com.azangoo.adhan.ui.ReportActivity
import com.azangoo.adhan.ui.SettingsActivity
import com.azangoo.adhan.ui.SplashActivity
import com.azangoo.adhan.ui.ThemePickerActivity

/**
 * Every cross-component intent in one place. The alarm path, the notification and the UI all build
 * their Intents through here, which is what keeps the Android 10 launch strategy consistent: a
 * full-screen intent, an overlay tap and the launcher icon all resolve to the same Activity call.
 */
object Intents {

    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_EVENT_ID = "event_id"
    const val EXTRA_LEAD_MINUTES = "lead_minutes"
    const val EXTRA_REMINDER = "reminder"
    const val EXTRA_DAY = "day"
    const val EXTRA_DISMISS_TOKEN = "dismiss_token"
    const val EXTRA_PLAYING = "playing"
    const val EXTRA_WELCOME = "welcome"

    /** The length the service actually resolved for the current sound file, in seconds. */
    const val EXTRA_TOTAL_SECONDS = "total_seconds"

    const val ACTION_PLAYING = "com.azangoo.adhan.action.PLAYING"

    const val ACTION_PLAY = "com.azangoo.adhan.action.PLAY"
    const val ACTION_STOP = "com.azangoo.adhan.action.STOP"
    const val ACTION_SNOOZE = "com.azangoo.adhan.action.SNOOZE"
    const val ACTION_DISMISS = "com.azangoo.adhan.action.DISMISS"
    const val ACTION_RESCHEDULE = "com.azangoo.adhan.action.RESCHEDULE"
    const val ACTION_REFRESH_OVERLAY = "com.azangoo.adhan.action.REFRESH"
    const val ACTION_REFRESH_POSITION = "com.azangoo.adhan.action.REFRESH_POSITION"
    const val ACTION_UPDATE = "android.appwidget.action.APPWIDGET_UPDATE"

    fun refreshPosition(context: Context): Intent =
        Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_REFRESH_POSITION
        }

    fun adhanScreen(context: Context, prayer: Prayer, eventId: Int): Intent =
        Intent(context, AdhanActivity::class.java).apply {
            data = android.net.Uri.parse("azangoo://adhan-screen")
            putExtra(EXTRA_PRAYER, prayer.name)
            putExtra(EXTRA_EVENT_ID, eventId)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        }

    fun main(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

    fun alarm(context: Context, event: ScheduleRepository.Event): Intent =
        Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_PLAY
            putExtra(EXTRA_PRAYER, event.prayer.name)
            putExtra(EXTRA_EVENT_ID, event.id)
            putExtra(EXTRA_LEAD_MINUTES, event.leadMinutes)
            putExtra(EXTRA_REMINDER, event.reminder)
        }

    fun playService(context: Context, prayer: Prayer, eventId: Int): Intent =
        Intent(context, AdhanService::class.java).apply {
            action = ACTION_PLAY
            putExtra(EXTRA_PRAYER, prayer.name)
            putExtra(EXTRA_EVENT_ID, eventId)
        }

    fun stopService(context: Context): Intent =
        Intent(context, AdhanService::class.java).apply { action = ACTION_STOP }

    fun notificationAction(context: Context, action: String, eventId: Int, prayer: Prayer): Intent =
        Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_EVENT_ID, eventId)
            putExtra(EXTRA_PRAYER, prayer.name)
        }

    fun settings(context: Context): Intent =
        Intent(context, SettingsActivity::class.java)

    fun themePicker(context: Context): Intent =
        Intent(context, ThemePickerActivity::class.java)

    fun qibla(context: Context): Intent =
        Intent(context, QiblaActivity::class.java)

    fun cityPicker(context: Context): Intent =
        Intent(context, CityPickerActivity::class.java)

    fun permissionHealth(context: Context): Intent =
        Intent(context, PermissionHealthActivity::class.java)

    /** The onboarding wizard; clear-task so Back never returns to the splash. */
    fun onboarding(context: Context): Intent =
        Intent(context, OnboardingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }

    /** The one-shot welcome splash shown after onboarding finishes, before MainActivity. */
    fun welcomeSplash(context: Context): Intent =
        Intent(context, SplashActivity::class.java).apply {
            putExtra(EXTRA_WELCOME, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }

    fun prayerLog(context: Context): Intent =
        Intent(context, PrayerLogActivity::class.java)

    fun about(context: Context): Intent =
        Intent(context, AboutActivity::class.java)

    fun report(context: Context): Intent =
        Intent(context, ReportActivity::class.java)

    fun overlay(context: Context, show: Boolean): Intent =
        Intent(context, OverlayService::class.java).apply {
            action = if (show) ACTION_PLAY else ACTION_STOP
        }

    fun prayerOf(intent: Intent?): Prayer =
        runCatching { Prayer.valueOf(intent?.getStringExtra(EXTRA_PRAYER) ?: Prayer.FAJR.name) }
            .getOrDefault(Prayer.FAJR)
}
