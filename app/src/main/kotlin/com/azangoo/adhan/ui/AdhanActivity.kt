package com.azangoo.adhan.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.appcompat.app.AppCompatActivity
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AdhanService
import com.azangoo.adhan.alarm.AlarmReceiver
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityAdhanBinding
import com.azangoo.adhan.notif.Notifier

/**
 * The full-screen call-to-prayer page.
 *
 * It is reached in one of two sanctioned ways and never by an overlay: a `CATEGORY_ALARM`
 * notification's full-screen intent, which Android 10 explicitly allows from the background, or a
 * direct tap. `showWhenLocked` and `turnScreenOn` in the manifest do the lock-screen half, so
 * SYSTEM_ALERT_WINDOW is not consulted anywhere on this path.
 *
 * singleInstance + noHistory mean that answering the Adhan cannot leave a stale task behind, and that
 * pressing home or letting it time out really does destroy it - which matters on a Go device where
 * a retained Activity is retained RAM.
 */
class AdhanActivity : LocalizedActivity() {

    private lateinit var binding: ActivityAdhanBinding
    private lateinit var settings: SettingsStore
    private var prayer: Prayer = Prayer.FAJR
    private var eventId: Int = 0
    private var preview = false
    private var totalSeconds = 0
    private var autoCloseScheduled = false
    private val handler = Handler(Looper.getMainLooper())

    private val stoppedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!intent.getBooleanExtra(Intents.EXTRA_PLAYING, false)) {
                close()
            } else {
                val total = intent.getIntExtra(Intents.EXTRA_TOTAL_SECONDS, 0)
                if (total > 0) syncTotal(total)
            }
        }
    }

    /** The Adhan page paints its own palette, so it is the one screen that swaps the skin styles. */
    override fun themeRes(): Int = Skins.adhanTheme(SettingsStore.get(this).skin)

    override fun onCreate(savedInstanceState: Bundle?) {
        supportRequestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        super.onCreate(savedInstanceState)
        settings = SettingsStore.get(this)
        prayer = Intents.prayerOf(intent)
        eventId = intent.getIntExtra(Intents.EXTRA_EVENT_ID, prayer.name.hashCode())
        preview = eventId == PREVIEW_EVENT
        binding = ActivityAdhanBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            @Suppress("DEPRECATION")
            setShowWhenLocked(true)
            @Suppress("DEPRECATION")
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    android.view.WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        if (settings.keepScreenOnDuringAdhan) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        binding.textPrayer.setText(labelOf(prayer))
        binding.textSubtitle.setText(R.string.adhan_subtitle)
        binding.buttonStop.setOnClickListener { stopEverything() }
        binding.buttonDismiss.setOnClickListener { stopEverything() }
        binding.textOverlayNote.visibility =
            if (settings.adhanLaunchMode == SettingsStore.LAUNCH_FULL_SCREEN_INTENT) View.GONE
            else View.VISIBLE

        // Real alarm screens only display the service-owned call; previews stay silent and manual.
        if (preview) {
            binding.progressAdhan.visibility = View.GONE
            binding.buttonStop.visibility = View.GONE
            binding.textRemain.text = getString(R.string.adhan_preview_silent)
        } else {
            if (!AdhanService.Playing.active) AdhanService.start(this, prayer, eventId)
            syncTotal(AdhanService.Playing.totalSeconds)
            startProgressPulse()
        }
    }

    override fun onResume() {
        super.onResume()
        LocalBroadcastManager.getInstance(this)
            .registerReceiver(stoppedReceiver, IntentFilter(Intents.ACTION_PLAYING))
        // A cold-started service can resolve the length before this screen starts listening.
        syncTotal(AdhanService.Playing.totalSeconds)
    }

    override fun onPause() {
        runCatching {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(stoppedReceiver)
        }
        super.onPause()
    }

    /** Only ticks the bar; the audio itself is owned by the service, never by this Activity. */
    private fun startProgressPulse() {
        handler.removeCallbacks(pulse)
        handler.postDelayed(pulse, 1_000L)
    }

    private val pulse = object : Runnable {
        override fun run() {
            if (totalSeconds <= 0) syncTotal(AdhanService.Playing.totalSeconds)
            if (totalSeconds > 0) {
                val remaining = (totalSeconds - elapsed).coerceAtLeast(0)
                binding.progressAdhan.progress = 1000 - remaining * 1000 / totalSeconds
                binding.textRemain.text = getString(R.string.adhan_seconds_left, remaining)
            }
            elapsed++
            // When this screen started the service itself, the flag is set on a later main-thread
            // pass than the first tick, and a cold-started service can trail it by seconds on a
            // Go device. Hold the screen through that window before concluding nothing is playing.
            if (AdhanService.Playing.active || elapsed < STARTUP_GRACE_SECONDS) {
                handler.postDelayed(this, 1_000L)
            } else {
                close()
            }
        }
    }

    private var elapsed = 0

    /**
     * Adopts the length the service resolved. The sound file decides how long the call lasts, so the
     * screen cannot close on a timer it scheduled before that number was known.
     */
    private fun syncTotal(seconds: Int) {
        if (preview || autoCloseScheduled || seconds <= 0) return
        totalSeconds = seconds
        autoCloseScheduled = true
        if (settings.autoDismissAdhanScreen) {
            handler.postDelayed({ if (!isFinishing) close() }, (seconds + 15) * 1_000L)
        }
    }

    private fun stopEverything() {
        if (preview) {
            close()
            return
        }
        AdhanService.stop(this)
        AlarmReceiver.markDismissed(this, prayer)
        Notifier.cancel(this, Notifier.notificationIdFor(eventId))
        close()
    }

    private fun close() {
        handler.removeCallbacksAndMessages(null)
        finish()
        overridePendingTransitionSafely()
    }

    private fun overridePendingTransitionSafely() {
        runCatching { overridePendingTransition(0, 0) }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() = stopEverything()

    /**
     * During a real (non-preview) adhan, the volume-down and power keys kill the whole alert
     * (sound + vibrate + flash) exactly like the on-screen Stop button, because [stopEverything]
     * stops the service that owns all three. Previews stay silent and manual, so they never
     * interfere here.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isRealAdhan = !preview
        val isKillKey = keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_POWER
        if (isRealAdhan && isKillKey) {
            stopEverything()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun labelOf(prayer: Prayer): Int = when (prayer) {
        Prayer.FAJR -> R.string.fajr
        Prayer.SUNRISE -> R.string.sunrise
        Prayer.DHUHR -> R.string.dhuhr
        Prayer.ASR -> R.string.asr
        Prayer.MAGHRIB -> R.string.maghrib
        Prayer.ISHA -> R.string.isha
    }

    companion object {
        /** Not a real scheduled event, so it never collides with a scheduled notification id. */
        const val PREVIEW_EVENT = -1

        /** How long the screen waits for a service it started itself to raise its flag. */
        private const val STARTUP_GRACE_SECONDS = 5

        fun intent(context: Context, prayer: Prayer, eventId: Int): Intent =
            Intents.adhanScreen(context, prayer, eventId)
    }
}
