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
import com.azangoo.adhan.ui.AdhanStylePickerActivity
import com.azangoo.adhan.ui.CityPickerActivity
import com.azangoo.adhan.ui.DocumentActivity
import com.azangoo.adhan.ui.DonateActivity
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
    const val EXTRA_ADHAN_STYLE = "adhan_style"
    const val EXTRA_TAB = "tab"
    const val EXTRA_LEAD_MINUTES = "lead_minutes"
    const val EXTRA_REMINDER = "reminder"

    /** The instant the alarm was armed for; the exact alarm and its safety net share it. */
    const val EXTRA_TRIGGER_AT = "trigger_at"

    /**
     * The prayer's own instant, even when the delivery is an earlier reminder or a late safety net.
     * The one-shot mute is keyed on this, so a silenced adhan silences its reminder too and a tap
     * at the prayer boundary cannot land on the next prayer by accident.
     */
    const val EXTRA_PRAYER_AT = "prayer_at"
    const val EXTRA_DISMISS_TOKEN = "dismiss_token"
    const val EXTRA_PLAYING = "playing"
    const val EXTRA_WELCOME = "welcome"

    /** The length the service actually resolved for the current sound file, in seconds. */
    const val EXTRA_TOTAL_SECONDS = "total_seconds"

    /** Which long document [DocumentActivity] shows; one of [DOCUMENT_PRIVACY], [DOCUMENT_LICENSES]. */
    const val EXTRA_DOCUMENT = "document"

    const val DOCUMENT_PRIVACY = "privacy"
    const val DOCUMENT_LICENSES = "licenses"

    const val ACTION_PLAYING = "com.azangoo.adhan.action.PLAYING"

    const val ACTION_PLAY = "com.azangoo.adhan.action.PLAY"
    const val ACTION_STOP = "com.azangoo.adhan.action.STOP"
    const val ACTION_SNOOZE = "com.azangoo.adhan.action.SNOOZE"
    const val ACTION_DISMISS = "com.azangoo.adhan.action.DISMISS"
    const val ACTION_RESCHEDULE = "com.azangoo.adhan.action.RESCHEDULE"
    const val ACTION_REFRESH_OVERLAY = "com.azangoo.adhan.action.REFRESH"
    const val ACTION_REFRESH_POSITION = "com.azangoo.adhan.action.REFRESH_POSITION"

    const val ACTION_WIDGET_TOGGLE_MUTE = "com.azangoo.adhan.action.WIDGET_TOGGLE_MUTE"
    const val ACTION_WIDGET_REFRESH = "com.azangoo.adhan.action.WIDGET_REFRESH"
    const val ACTION_WIDGET_TEST_ADHAN = "com.azangoo.adhan.action.WIDGET_TEST_ADHAN"
    const val ACTION_WIDGET_ZIKR_INC = "com.azangoo.adhan.action.WIDGET_ZIKR_INC"
    const val ACTION_WIDGET_ZIKR_RESET = "com.azangoo.adhan.action.WIDGET_ZIKR_RESET"
    const val ACTION_WIDGET_TAQIB_INC = "com.azangoo.adhan.action.WIDGET_TAQIB_INC"
    const val ACTION_WIDGET_TAQIB_RESET = "com.azangoo.adhan.action.WIDGET_TAQIB_RESET"
    const val ACTION_WIDGET_TAQIB_NEXT = "com.azangoo.adhan.action.WIDGET_TAQIB_NEXT"
    const val ACTION_WIDGET_TAQIB_SELECT = "com.azangoo.adhan.action.WIDGET_TAQIB_SELECT"
    const val ACTION_WIDGET_D12_TAB = "com.azangoo.adhan.action.WIDGET_D12_TAB"
    const val ACTION_WIDGET_PIN_COMPLETED = "com.azangoo.adhan.action.WIDGET_PIN_COMPLETED"

    fun refreshPosition(context: Context): Intent =
        Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_REFRESH_POSITION
        }

    fun adhanScreen(context: Context, prayer: Prayer, eventId: Int, styleKey: String? = null): Intent =
        Intent(context, AdhanActivity::class.java).apply {
            data = android.net.Uri.parse("azangoo://adhan-screen")
            putExtra(EXTRA_PRAYER, prayer.name)
            putExtra(EXTRA_EVENT_ID, eventId)
            if (styleKey != null) putExtra(EXTRA_ADHAN_STYLE, styleKey)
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

    /**
     * The device home screen, without finishing this app's activities: the app stays alive in
     * the background so returning to it lands back where the user left off.
     */
    fun homeScreen(): Intent =
        Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun alarm(context: Context, event: ScheduleRepository.Event): Intent =
        Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_PLAY
            putExtra(EXTRA_PRAYER, event.prayer.name)
            putExtra(EXTRA_EVENT_ID, event.id)
            putExtra(EXTRA_LEAD_MINUTES, event.leadMinutes)
            putExtra(EXTRA_REMINDER, event.reminder)
            putExtra(EXTRA_TRIGGER_AT, event.epochMillis)
            putExtra(EXTRA_PRAYER_AT, event.prayerEpochMillis)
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

    /**
     * A home-screen widget button. Always an explicit-component broadcast, so no other app can
     * receive it, and the event id travels with it so the mute toggle knows which adhan it means.
     * [muteAt] is the instant the card was showing, so a tap at the prayer boundary silences the
     * prayer the user actually saw instead of the one that became next a second later.
     */
    fun widgetAction(context: Context, action: String, eventId: Int, muteAt: Long = 0L): Intent =
        Intent(context, com.azangoo.adhan.widget.WidgetActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_EVENT_ID, eventId)
            if (muteAt != 0L) putExtra(EXTRA_PRAYER_AT, muteAt)
        }

    fun settings(context: Context): Intent =
        Intent(context, SettingsActivity::class.java)

    fun themePicker(context: Context): Intent =
        Intent(context, ThemePickerActivity::class.java)

    fun adhanStylePicker(context: Context): Intent =
        Intent(context, AdhanStylePickerActivity::class.java)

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

    fun donate(context: Context): Intent =
        Intent(context, DonateActivity::class.java)

    /** The privacy policy screen; the text itself is an asset, chosen from the app language. */
    fun privacy(context: Context): Intent = document(context, DOCUMENT_PRIVACY)

    /** The sources and licences screen, same Activity as [privacy]. */
    fun licenses(context: Context): Intent = document(context, DOCUMENT_LICENSES)

    private fun document(context: Context, kind: String): Intent =
        Intent(context, DocumentActivity::class.java).apply {
            putExtra(EXTRA_DOCUMENT, kind)
        }

    fun overlay(context: Context, show: Boolean): Intent =
        Intent(context, OverlayService::class.java).apply {
            action = if (show) ACTION_PLAY else ACTION_STOP
        }

    fun prayerOf(intent: Intent?): Prayer =
        runCatching { Prayer.valueOf(intent?.getStringExtra(EXTRA_PRAYER) ?: Prayer.FAJR.name) }
            .getOrDefault(Prayer.FAJR)
}
