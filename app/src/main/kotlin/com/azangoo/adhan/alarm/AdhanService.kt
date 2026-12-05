package com.azangoo.adhan.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.audio.AdhanPlayer
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.PrayerLog
import com.azangoo.adhan.data.PrayerOutcome
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.notif.Notifier
import com.azangoo.adhan.overlay.OverlayService

/**
 * Owns the sound of the call to prayer.
 *
 * This service exists for one architectural reason: a *started* foreground service is not subject
 * to Android 10's background Activity-start limits, so if the audio lives here the Adhan is audible
 * even when every visual path (full-screen intent, heads-up, overlay) is refused by the ROM. The
 * alarm receiver therefore calls [start] before it even considers what to show.
 *
 * `mediaPlayback` is the declared foreground type because it is the type Android 10 actually
 * permits to be started from a broadcast; `dataSync` and the later types do not exist on that
 * release, and every Go device this targets ships API 29 behaviour.
 */
class AdhanService : Service() {

    private lateinit var player: AdhanPlayer
    private val mainHandler = Handler(Looper.getMainLooper())
    private val safetyStopTask = Runnable { if (player.isPlaying) stopPlaying() }
    private var currentPrayer: Prayer? = null
    private var foregrounded = false

    override fun onCreate() {
        super.onCreate()
        player = AdhanPlayer(this)
        Notifier.createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Every entry point here is a startForegroundService() promise, and the promise has to be
        // kept before any branch may stopSelf(): a disabled prayer or a STOP that arrives first
        // would otherwise leave the service foreground-less and Android kills the whole process
        // with ForegroundServiceDidNotStartInTimeException.
        enterForeground(intent)
        when (intent?.action) {
            Intents.ACTION_STOP -> {
                stopPlaying()
                return START_NOT_STICKY
            }
            else -> Unit
        }
        val prayer = Intents.prayerOf(intent)
        val eventId = intent?.getIntExtra(Intents.EXTRA_EVENT_ID, prayer.name.hashCode())
            ?: prayer.name.hashCode()
        play(prayer, eventId)
        // START_NOT_STICKY: a re-delivered intent after a process kill would replay an Adhan for a
        // prayer that passed minutes ago. The next alarm re-arms us instead.
        return START_NOT_STICKY
    }

    /**
     * This service's own context, carrying the chosen app language.
     *
     * A Service is not an Activity, so nothing has applied the language to it: `this` still
     * resolves every string in the system locale, and both the foreground notification and the
     * Toast below are rendered from it. A blank stored tag returns the context untouched, which is
     * correct - "follow system" already means this.
     */
    private fun l10n(): Context = App.effectiveContext(this)

    /** Promotes the service immediately; [play] re-posts the real notification for the prayer. */
    private fun enterForeground(intent: Intent?) {
        val prayer = runCatching { Intents.prayerOf(intent) }.getOrNull() ?: Prayer.FAJR
        runCatching {
            startForeground(Notifier.ID_ONGOING_PLAYING, Notifier.ongoingPlaying(l10n(), prayer))
            foregrounded = true
        }
    }

    private fun play(prayer: Prayer, eventId: Int) {
        val settings = SettingsStore.get(this)
        if (!settings.isEnabled(prayer)) {
            stopSelf()
            return
        }
        val spec = settings.soundFor(prayer)
        if (spec.isSilent) {
            runCatching { PrayerLog.record(this, prayer, PrayerOutcome.SILENT, "spec=silent") }
            if (settings.vibrate) vibrateOnce()
            finishUp(prayer)
            return
        }
        currentPrayer = prayer
        val notification = Notifier.ongoingPlaying(l10n(), prayer)
        startForeground(Notifier.ID_ONGOING_PLAYING, notification)
        foregrounded = true
        publish(prayer, true)

        val started = runCatching {
            player.start(
                spec = spec,
                maxSeconds = settings.adhanDurationSeconds,
                volumeOverride = settings.volume,
                // The player fades itself out and reports here; drop the foreground notification
                // only once the sound is really gone.
                onFinished = { mainHandler.post { if (!player.isPlaying) finishUp(prayer) } }
            )
        }.getOrDefault(false)

        if (!started) {
            runCatching { PrayerLog.record(this, prayer, PrayerOutcome.NO_AUDIO, "start=false") }
            // SoundSpec.start() already falls back to the bundled call, so reaching here means the
            // device has no playable audio at all. The notification is still on screen; say so
            // rather than failing silently.
            Toast.makeText(l10n(), R.string.audio_error, Toast.LENGTH_LONG).show()
            finishUp(prayer)
            return
        }
        if (settings.vibrate) vibrateOnce()
        runCatching { PrayerLog.record(this, prayer, PrayerOutcome.PLAYED) }
        // Belt-and-braces stop in case the media callback is never delivered by a buggy Go codec.
        mainHandler.removeCallbacks(safetyStopTask)
        mainHandler.postDelayed(
            safetyStopTask,
            settings.adhanDurationSeconds * 1000L + 8_000L
        )
    }

    private fun vibrateOnce() {
        val manager = getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.vibrate(android.os.VibrationEffect.createOneShot(600, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION") manager.vibrate(600)
            }
        }
    }

    private fun stopPlaying() {
        mainHandler.removeCallbacks(safetyStopTask)
        runCatching { player.stop() }
        finishUp(currentPrayer ?: Prayer.FAJR)
    }

    private fun finishUp(prayer: Prayer) {
        mainHandler.removeCallbacks(safetyStopTask)
        publish(prayer, false)
        currentPrayer = null
        Notifier.cancel(this, Notifier.ID_ONGOING_PLAYING)
        if (foregrounded) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foregrounded = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { player.stop() }
        currentPrayer?.let { publish(it, false) }
        currentPrayer = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun publish(prayer: Prayer, playing: Boolean) {
        Playing.publish(prayer, playing)
        // The ticker shows "now playing" while the call is up, then returns to the countdown.
        if (OverlayService.isRunning) OverlayService.refresh()
        runCatching {
            androidx.localbroadcastmanager.content.LocalBroadcastManager
                .getInstance(applicationContext)
                .sendBroadcast(Intent(Intents.ACTION_PLAYING).apply {
                    putExtra(Intents.EXTRA_PRAYER, prayer.name)
                    putExtra(Intents.EXTRA_PLAYING, playing)
                })
        }
    }

    /** Shared, process-wide "is the call to prayer audible right now" flag. */
    object Playing {
        @Volatile
        var prayer: Prayer? = null
            private set

        @Volatile
        var active: Boolean = false
            private set

        fun publish(value: Prayer?, playing: Boolean) {
            prayer = value
            active = playing
        }
    }

    companion object {
        private const val TAG = "AdhanService"

        fun start(context: Context, prayer: Prayer, eventId: Int) {
            runCatching {
                context.startForegroundService(Intents.playService(context, prayer, eventId))
            }.onFailure {
                // On some Go ROMs a broadcast cannot start a foreground service at all. The
                // notification alert still fires, so the user is not left without a call to prayer.
                android.util.Log.w(TAG, "foreground start refused; relying on the notification", it)
                runCatching { context.startService(Intents.playService(context, prayer, eventId)) }
            }
        }

        fun stop(context: Context) {
            runCatching { context.startService(Intents.stopService(context)) }
                .onFailure { runCatching { context.stopService(Intents.stopService(context)) } }
        }
    }
}
