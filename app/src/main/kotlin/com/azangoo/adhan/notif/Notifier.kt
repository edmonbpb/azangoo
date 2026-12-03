package com.azangoo.adhan.notif

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.data.SoundSpec
import com.azangoo.adhan.data.SoundResolver
import com.azangoo.adhan.overlay.OverlayAccess
import com.azangoo.adhan.util.TimeFormat
import java.text.SimpleDateFormat
import java.util.Date

/**
 * All notification construction.
 *
 * Channel design is the heart of the Android 10 workaround, so each channel is deliberately
 * separate:
 *  - ADHAN: silent, high priority, carries a full-screen intent. Android 10 blocks background
 *    Activity starts but explicitly permits a CATEGORY_ALARM notification's full-screen intent to
 *    launch the Adhan screen, so the sound stays on the service side and the channel makes no
 *    noise of its own (which would double-play).
 *  - ADHAN_RINGING: the fallback when full-screen intents are unavailable - a loud heads-up
 *    notification that IS the alert.
 *  - SERVICE / SILENT / REMINDER: ongoing and low-noise channels, so the user can mute one class
 *    of message without losing the call to prayer itself.
 */
object Notifier {

    const val CHANNEL_ADHAN = "adhan"
    const val CHANNEL_RINGING = "adhan_ringing"
    const val CHANNEL_REMINDER = "reminder"
    const val CHANNEL_SERVICE = "service"
    const val CHANNEL_SILENT = "silent"

    private const val TAG = "Notifier"

    const val ID_SERVICE_BASE = 1000
    const val ID_ONGOING_PLAYING = 1001
    const val ID_PERMISSION_HINT = 1002
    const val ID_PRE_NEXT = 1003

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        // A channel's name and description are fixed the moment Android accepts them; the only way
        // to change one afterwards is to delete the channel, which would also throw away the user's
        // per-channel mute and custom sound. So this has to be right the first time - and the first
        // call is Application.onCreate, before any Activity exists and before any locale has been
        // applied to anything. It therefore localises for itself rather than trusting the caller.
        val localized = App.effectiveContext(context)
        val manager = localized.getSystemService(NotificationManager::class.java)
        val ringAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ADHAN,
                localized.getString(R.string.channel_adhan),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = localized.getString(R.string.channel_adhan_desc)
                // Silent by design: AdhanService owns the audio so it cannot be doubled.
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
                enableLights(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RINGING,
                localized.getString(R.string.channel_adhan_ringing),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = localized.getString(R.string.channel_adhan_ringing_desc)
                setSound(SoundResolver.bundledUri(context, SoundSpec.BUNDLED_ADHAN), ringAttributes)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REMINDER,
                localized.getString(R.string.channel_reminder),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = localized.getString(R.string.channel_reminder_desc)
                setSound(
                    SoundResolver.bundledUri(context, SoundSpec.BUNDLED_CHIME),
                    ringAttributes
                )
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SERVICE,
                localized.getString(R.string.channel_service),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = localized.getString(R.string.channel_service_desc)
                setSound(null, null)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SILENT,
                localized.getString(R.string.channel_silent),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = localized.getString(R.string.channel_silent_desc)
                setSound(null, null)
            }
        )
    }

    fun notificationIdFor(event: ScheduleRepository.Event): Int = notificationIdFor(event.id)

    fun notificationIdFor(eventId: Int): Int = 2000 + (eventId % 400)

    /**
     * Posts through [NotificationManagerCompat] so the SDK-level checks stay in one place.
     *
     * Lint cannot see through [canPostNotifications]: it reads areNotificationsEnabled(), which is
     * false exactly when POST_NOTIFICATIONS is denied on API 33+, so notify() below is already
     * guarded and the check is deliberately not repeated here.
     */
    @SuppressLint("MissingPermission")
    fun post(context: Context, id: Int, notification: Notification) {
        if (!canPostNotifications(context)) {
            android.util.Log.w(TAG, "notifications are disabled on this device; alert $id skipped")
            return
        }
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
            .onFailure { android.util.Log.e(TAG, "notify($id) failed", it) }
    }

    /**
     * The prayer alert. Whether it carries a full-screen intent is decided by
     * [AdhanLaunchPlanner] - this function just builds what it is told to.
     */
    fun prayerAlert(
        context: Context,
        prayer: Prayer,
        eventId: Int,
        mode: AdhanDisplayMode,
        playAdhanScreen: Intent
    ): Notification {
        val settings = SettingsStore.get(context)
        val schedule = ScheduleRepository.get(context)
        val title = context.getString(prayerLabel(prayer))
        // Same pattern pair as TimeFormat.civil, so the alert and the main screen agree on the clock.
        val time = TimeFormat.toArabicIndicDigits(
            SimpleDateFormat(if (prefers24Hour(context)) "HH:mm" else "h:mm a", App.locale()).format(
                Date(schedule.today().timeOf(prayer)?.atZone(schedule.zone())?.toInstant()?.toEpochMilli() ?: System.currentTimeMillis())
            ),
            App.locale()
        )
        val usesFullScreen = mode == AdhanDisplayMode.FULL_SCREEN_INTENT
        val channel = if (mode == AdhanDisplayMode.NOTIFICATION_ONLY) CHANNEL_SILENT
        else if (usesFullScreen) CHANNEL_ADHAN else CHANNEL_RINGING
        val contentIntent = PendingIntent.getActivity(
            context, eventId, playAdhanScreen, pendingFlags()
        )
        val actions = alertActions(context, prayer, eventId)

        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.notification_time_now, time))
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                context.getString(R.string.notification_adhan_now, title)
            ))
            .setContentIntent(contentIntent)
            .setDeleteIntent(pendingFor(
                context, eventId, Intents.notificationAction(context, Intents.ACTION_DISMISS, eventId, prayer)
            ))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(if (mode == AdhanDisplayMode.NOTIFICATION_ONLY) NotificationCompat.PRIORITY_DEFAULT
            else NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setTimeoutAfter(settings.adhanDurationSeconds * 1000L + 60_000L)
            .setColor(ContextCompat_color(context))
            .apply {
                if (usesFullScreen) {
                    // Android 10 permits this one background Activity start; no overlay permission
                    // is consulted on this path.
                    setFullScreenIntent(contentIntent, true)
                    setSound(null)
                } else if (mode == AdhanDisplayMode.HEADS_UP) {
                    // On API 26+ the channel is what actually makes the noise; this only records the
                    // intent so a pre-Oreo-style ROM that ignores channels still gets a sound.
                    setSound(SoundResolver.bundledUri(context, settings.soundFor(prayer)))
                    setVibrate(if (settings.vibrate) longArrayOf(0, 600, 400, 600) else longArrayOf(0))
                } else {
                    setSound(null)
                }
                actions.forEach { (label, intent) ->
                    addAction(NotificationCompat.Action(0, label, intent))
                }
            }
            .build()
    }

    fun ongoingPlaying(context: Context, prayer: Prayer): Notification =
        NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_playing, context.getString(prayerLabel(prayer))))
            .setContentText(context.getString(R.string.notification_playing_hint))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setContentIntent(pendingActivity(context, Intents.main(context)))
            .addAction(
                R.drawable.ic_stop,
                context.getString(R.string.stop),
                pendingFor(context, 91, Intents.stopService(context))
            )
            .build()

    fun preReminder(context: Context, event: ScheduleRepository.Event): Notification {
        val minutes = event.leadMinutes
        return NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(event.prayer.let { prayerLabel(it) }))
            .setContentText(context.getString(R.string.notification_in_minutes, minutes))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setSilent(false)
            .setContentIntent(pendingActivity(context, Intents.main(context)))
            .setTimeoutAfter(minutes * 60_000L)
            .build()
    }

    /** A persistent, tappable warning that something will stop the Adhan from sounding. */
    fun permissionWarning(context: Context, message: String): Notification =
        NotificationCompat.Builder(context, CHANNEL_SILENT)
            .setSmallIcon(R.drawable.ic_alert)
            .setContentTitle(context.getString(R.string.permission_health))
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingActivity(context, Intents.permissionHealth(context)))
            .build()

    fun cancel(context: Context, id: Int) {
        NotificationManagerCompat.from(context).cancel(id)
    }

    fun canPostNotifications(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun alertActions(
        context: Context,
        prayer: Prayer,
        eventId: Int
    ): List<Pair<CharSequence, PendingIntent>> = listOf(
        context.getString(R.string.stop) to Intents.notificationAction(
            context, Intents.ACTION_STOP, eventId, prayer
        ),
        context.getString(R.string.snooze_5min) to Intents.notificationAction(
            context, Intents.ACTION_SNOOZE, eventId, prayer
        )
    ).map { (label, intent) ->
        label to pendingFor(context, intent.action.hashCode() + eventId, intent)
    }

    private fun prayerLabel(prayer: Prayer): Int = when (prayer) {
        Prayer.FAJR -> R.string.fajr
        Prayer.SUNRISE -> R.string.sunrise
        Prayer.DHUHR -> R.string.dhuhr
        Prayer.ASR -> R.string.asr
        Prayer.MAGHRIB -> R.string.maghrib
        Prayer.ISHA -> R.string.isha
    }

    /**
     * Whether the user asked for a 24-hour clock, read so a bad value cannot break the alert.
     *
     * `display24Hour` is a Boolean in SharedPreferences, so a value of the wrong type (a corrupt or
     * half-migrated preferences file) throws on read rather than returning a default. An unbuildable
     * notification would take the call to prayer's alert with it, so the fallback is 24-hour - the
     * clock this notification showed before the preference was honoured at all.
     */
    private fun prefers24Hour(context: Context): Boolean = runCatching {
        SettingsStore.get(context).display24Hour
    }.getOrDefault(true)

    private fun pendingFlags(): Int =
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun pendingFor(context: Context, requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(context, requestCode, intent, pendingFlags())

    fun pendingActivity(context: Context, intent: Intent): PendingIntent =
        PendingIntent.getActivity(context, intent.hashCode(), intent, pendingFlags())

    private fun ContextCompat_color(context: Context): Int = runCatching {
        val value = android.util.TypedValue()
        context.theme.resolveAttribute(androidx.appcompat.R.attr.colorPrimary, value, true)
        value.data
    }.getOrDefault(Color.TRANSPARENT)
}

/** Which display path to take, given what the ROM will actually let us do. */
enum class AdhanDisplayMode {
    /** Full-screen intent notification -> AdhanActivity opens over the lock screen. */
    FULL_SCREEN_INTENT,

    /** Loud heads-up notification; the user taps to open the Adhan screen. */
    HEADS_UP,

    /** Silent notification only - the "I want visual only" preference. */
    NOTIFICATION_ONLY
}

/**
 * The Android 10 "display over other apps" problem, solved by refusing to depend on it.
 *
 * Android 10 blocks background Activity starts and restricts what SYSTEM_ALERT_WINDOW may draw, so
 * a conventional "show a full-screen Adhan from a BroadcastReceiver" app silently stops working on
 * that release. This planner is the replacement, ordered by how much the user kept enabled:
 *
 *  1. The audio is ALWAYS played by [com.azangoo.adhan.alarm.AdhanService], a started foreground
 *     service. Foreground services are exempt from background-start limits, so the call to prayer
 *     is heard whether or not anything is ever drawn. The permission can no longer break the core
 *     feature.
 *  2. For the visual, a CATEGORY_ALARM notification carrying
 *     `setFullScreenIntent()` is the officially sanctioned way to put an Activity on screen from
 *     the background on API 29; combined with `showWhenLocked`/`turnScreenOn` it also works over
 *     the lock screen. No overlay permission is consulted on this path.
 *  3. If the user revoked full-screen-intent use (Android 14 toggle) or turned the feature off, the
 *     app drops to a loud heads-up alert that is itself the notification.
 *  4. If the user *has* granted "display over other apps", that grant is used only for what it is
 *     genuinely good at: a small, always-present next-prayer ticker - an enhancement, never a gate.
 */
object AdhanLaunchPlanner {

    fun plan(context: Context, overlayGranted: Boolean = OverlayAccess.canDrawOverlays(context)): AdhanDisplayMode {
        val settings = SettingsStore.get(context)
        if (settings.useNotificationInsteadOfAlarm) return AdhanDisplayMode.NOTIFICATION_ONLY
        val wantsFullScreen = settings.adhanLaunchMode == SettingsStore.LAUNCH_FULL_SCREEN_INTENT
        return when {
            !wantsFullScreen -> AdhanDisplayMode.HEADS_UP
            !OverlayAccess.hasFullScreenIntentAccess(context) -> AdhanDisplayMode.HEADS_UP
            else -> AdhanDisplayMode.FULL_SCREEN_INTENT
        }
    }

    /** True when we may startActivity() ourselves from the service because SAW was granted. */
    fun mayStartActivityDirectly(context: Context): Boolean = OverlayAccess.canDrawOverlays(context)
}
