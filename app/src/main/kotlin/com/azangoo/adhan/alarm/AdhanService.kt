package com.azangoo.adhan.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.audio.AdhanDuration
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
    private var currentEventId: Int = 0
    private var foregrounded = false

    // Torch blink state. cameraId is resolved lazily on first use (it is a cheap query and may be
    // needed only near the start of play), and null when no usable back camera exists.
    private var flashCameraId: String? = null
    private var torchOn = false
    private val flashTask = Runnable { blinkTorch() }
    private val flashFinishTask = Runnable { stopFlash(); finishUp(false) }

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
        currentPrayer = prayer
        currentEventId = eventId
        val spec = settings.soundFor(prayer)
        if (spec.isVibrateOnly) {
            // "Silent + vibrate": no audio at all, so there is no player callback that would ever
            // finish the service. The outcome is SILENT (nothing played), but the chosen per-prayer
            // vibrate and flash still run so the user is told the adhan arrived. With the flash on we
            // keep the service up only for the blink's fixed max [FLASH_MAX_MS], then finish; with the
            // flash off we can tear down immediately. A STOP arriving here cancels everything through
            // [stopPlaying], and the flash's [flashFinishTask] is removed by [stopFlash] the same way
            // the blink loop is.
            runCatching { PrayerLog.record(this, prayer, PrayerOutcome.SILENT, "spec=vibrate-only") }
            vibrateWithPattern(prayer)
            if (SettingsStore.get(this).flashFor(prayer)) {
                startFlashLoop(prayer)
                mainHandler.postDelayed(flashFinishTask, FLASH_MAX_MS)
            } else {
                finishUp(false)
            }
            return
        }
        if (spec.isSilent) {
            runCatching { PrayerLog.record(this, prayer, PrayerOutcome.SILENT, "spec=silent") }
            vibrateWithPattern(prayer)
            // A silent prayer still shows its alert; the alert is not ours to remove.
            finishUp(false)
            return
        }
        val notification = Notifier.ongoingPlaying(l10n(), prayer)
        startForeground(Notifier.ID_ONGOING_PLAYING, notification)
        foregrounded = true
        publish(prayer, true)

        val started = runCatching {
            player.start(
                spec = spec,
                volumeOverride = settings.volume,
                // The player fades itself out and reports here; drop the foreground notification
                // only once the sound is really gone.
                onFinished = { mainHandler.post { if (!player.isPlaying) finishUp(true) } }
            )
        }.getOrDefault(false)

        if (!started) {
            runCatching { PrayerLog.record(this, prayer, PrayerOutcome.NO_AUDIO, "start=false") }
            // SoundSpec.start() already falls back to the bundled call, so reaching here means the
            // device has no playable audio at all. The notification is still on screen; say so
            // rather than failing silently.
            Toast.makeText(l10n(), R.string.audio_error, Toast.LENGTH_LONG).show()
            finishUp(false)
            return
        }
        vibrateWithPattern(prayer)
        startFlashLoop(prayer)
        runCatching { PrayerLog.record(this, prayer, PrayerOutcome.PLAYED) }
        // Belt-and-braces stop in case the media callback is never delivered by a buggy Go codec.
        // The player resolves the real length after prepare(), so this can only be timed once the
        // start() call above has returned. +10 keeps us strictly after the player's own failsafe,
        // so this never cuts its fade short.
        val total = player.lastPlaybackSeconds
        mainHandler.removeCallbacks(safetyStopTask)
        mainHandler.postDelayed(
            safetyStopTask,
            (total + AdhanDuration.FAILSAFE_SLACK_SECONDS + 10) * 1000L
        )
        publish(prayer, true, total)
    }

    /**
     * Runs the vibrate for one prayer's adhan. Per-prayer override wins: when [SettingsStore.vibrateFor]
     * is on, the prayer's chosen [SettingsStore.vibratePatternFor] selects the waveform. With the
     * override off the old global [SettingsStore.vibrate] switch still applies a short pulse, so
     * existing users keep today's behaviour. Never vibrates for NONE.
     */
    private fun vibrateWithPattern(prayer: Prayer) {
        val manager = getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator ?: return
        val settings = SettingsStore.get(this)
        val usePerPrayer = settings.vibrateFor(prayer)
        val pattern = when {
            usePerPrayer && settings.vibratePatternFor(prayer) == SettingsStore.VIBRATE_PULSE ->
                longArrayOf(0, 300, 200, 300, 200, 600)
            usePerPrayer && settings.vibratePatternFor(prayer) == SettingsStore.VIBRATE_LONG ->
                longArrayOf(0, 1200)
            usePerPrayer && settings.vibratePatternFor(prayer) != SettingsStore.VIBRATE_NONE ->
                longArrayOf(0, 600)
            !usePerPrayer && settings.vibrate -> longArrayOf(0, 600)
            else -> return
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.vibrate(
                    android.os.VibrationEffect.createWaveform(pattern, -1)
                )
            } else {
                @Suppress("DEPRECATION") manager.vibrate(pattern, -1)
            }
        }
    }

    // ---- torch blink --------------------------------------------------------------------------

    /**
     * Whether the [android.Manifest.permission.CAMERA] grant needed for [CameraManager.setTorchMode]
     * is present. Missing permission is not an error: the flash simply never starts, and sound and
     * vibrate are unaffected.
     */
    private fun flashPermissionGranted(): Boolean =
        checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** Id of the back (LENS_FACING_BACK) camera, or any camera when none is labelled back, else null. */
    private fun backCameraId(): String? = runCatching {
        val manager = getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        val ids = manager.cameraIdList
        ids.firstOrNull {
            runCatching {
                manager.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }.getOrDefault(false)
        } ?: ids.firstOrNull()
    }.getOrNull()

    /**
     * Starts blinking the torch every 3s for [prayer]'s adhan. A no-op unless [SettingsStore.flashFor]
     * is on, the CAMERA permission is granted and a back camera exists. Each blink turns the torch on
     * briefly (250ms) then off, so the loop reads as a flash rather than a steady light.
     */
    private fun startFlashLoop(prayer: Prayer) {
        if (!SettingsStore.get(this).flashFor(prayer)) return
        if (!flashPermissionGranted()) return
        val id = flashCameraId ?: backCameraId()?.also { flashCameraId = it } ?: return
        if (torchOn) return
        blinkTorch(id)
    }

    /** One 250ms torch blink, then reschedules itself 3s later; [stopFlash] breaks the chain. */
    private fun blinkTorch(id: String) {
        setTorch(id, true)
        mainHandler.postDelayed({ setTorch(id, false) }, 250L)
        mainHandler.removeCallbacks(flashTask)
        mainHandler.postDelayed(flashTask, 3000L)
    }

    private fun blinkTorch() {
        flashCameraId?.let { blinkTorch(it) }
    }

    private fun setTorch(id: String, on: Boolean) {
        runCatching {
            val manager = getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            manager.setTorchMode(id, on)
            torchOn = on
        }
    }

    /** Stops the blink and the fixed-max finish, and turns the torch off. Safe when the loop never ran. */
    private fun stopFlash() {
        mainHandler.removeCallbacks(flashTask)
        mainHandler.removeCallbacks(flashFinishTask)
        flashCameraId?.let { setTorch(it, false) }
        torchOn = false
    }

    private fun stopPlaying() {
        mainHandler.removeCallbacks(safetyStopTask)
        stopFlash()
        runCatching { player.stop() }
        finishUp(true)
    }

    /**
     * Tears the service down. [cancelAlert] is false for the paths where no sound ever played: the
     * visual alert posted by the receiver does not belong to this service, so removing it there
     * would take away an alert the user still needs.
     */
    private fun finishUp(cancelAlert: Boolean) {
        mainHandler.removeCallbacks(safetyStopTask)
        stopFlash()
        val prayer = currentPrayer ?: Prayer.FAJR
        val eventId = currentEventId
        currentPrayer = null
        currentEventId = 0
        publish(prayer, false)
        Notifier.cancel(this, Notifier.ID_ONGOING_PLAYING)
        // eventId 0 means no playback ever ran in this instance, so no alert belongs to us; cancelling
        // on it would hit notificationIdFor(0), which a real alert could coincidentally own.
        if (cancelAlert && eventId != 0) Notifier.cancel(this, Notifier.notificationIdFor(eventId))
        if (foregrounded) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foregrounded = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        stopFlash()
        runCatching { player.stop() }
        currentPrayer?.let { publish(it, false) }
        currentPrayer = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun publish(prayer: Prayer, playing: Boolean, totalSeconds: Int = 0) {
        Playing.publish(prayer, playing, totalSeconds)
        // The ticker shows "now playing" while the call is up, then returns to the countdown.
        if (OverlayService.isRunning) OverlayService.refresh()
        runCatching {
            androidx.localbroadcastmanager.content.LocalBroadcastManager
                .getInstance(applicationContext)
                .sendBroadcast(Intent(Intents.ACTION_PLAYING).apply {
                    putExtra(Intents.EXTRA_PRAYER, prayer.name)
                    putExtra(Intents.EXTRA_PLAYING, playing)
                    if (totalSeconds > 0) putExtra(Intents.EXTRA_TOTAL_SECONDS, totalSeconds)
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

        /** Length of the current playback in seconds; 0 until the player has resolved the file. */
        @Volatile
        var totalSeconds: Int = 0
            private set

        fun publish(value: Prayer?, playing: Boolean, total: Int = 0) {
            prayer = value
            active = playing
            totalSeconds = total
        }
    }

    companion object {
        private const val TAG = "AdhanService"

        /** Fixed max length of the torch blink for a no-audio (silent + vibrate) adhan. */
        private const val FLASH_MAX_MS = 30_000L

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
