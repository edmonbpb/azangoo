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
import android.widget.ProgressBar
import android.widget.TextView
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AdhanService
import com.azangoo.adhan.alarm.AlarmReceiver
import com.azangoo.adhan.core.HijriDate
import com.azangoo.adhan.core.HijriText
import com.azangoo.adhan.core.JalaliDate
import com.azangoo.adhan.core.PersianCalendarText
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.HijriCalendarStore
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.notif.Notifier
import com.azangoo.adhan.util.TimeFormat
import java.time.LocalDate
import java.time.LocalTime

/**
 * The full-screen call-to-prayer page supporting 6 selectable graphical styles.
 */
class AdhanActivity : LocalizedActivity() {

    private lateinit var settings: SettingsStore
    private var prayer: Prayer = Prayer.FAJR
    private var eventId: Int = 0
    private var preview = false
    private var totalSeconds = 0
    private var autoCloseScheduled = false
    private var elapsed = 0
    private val handler = Handler(Looper.getMainLooper())

    private var textClock: TextView? = null
    private var textSubtitle: TextView? = null
    private var textRemain: TextView? = null
    private var progressBar: ProgressBar? = null
    private var ringProgress: AdhanCircularProgressView? = null
    private var equalizer: AdhanEqualizerView? = null
    private var resonance: AdhanResonanceView? = null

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

        val chosenStyle = AdhanScreenStyle.fromKey(
            intent.getStringExtra(Intents.EXTRA_ADHAN_STYLE) ?: settings.adhanScreenStyle
        )
        setContentView(chosenStyle.layoutRes)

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

        textClock = findViewById(R.id.text_clock)
        textSubtitle = findViewById(R.id.text_subtitle)
        textRemain = findViewById(R.id.text_remain)
        progressBar = findViewById(R.id.progress_adhan)
        ringProgress = findViewById(R.id.ring_progress)
        equalizer = findViewById(R.id.adhan_eq)
        resonance = findViewById(R.id.adhan_resonance)

        findViewById<AdhanSkyHorizonView>(R.id.adhan_sky)?.setPrayer(prayer)
        if (chosenStyle == AdhanScreenStyle.RESONANCE) {
            ringProgress?.configure(0x285EEAD4, 0xFF5EEAD4.toInt(), strokeDp = 4f, fillInside = false)
        } else {
            ringProgress?.configure(0x22FFFFFF, 0xFFD9B45C.toInt(), strokeDp = 5f, fillInside = true)
        }
        equalizer?.setBarColor(
            when (chosenStyle) {
                AdhanScreenStyle.GIRIH, AdhanScreenStyle.RESONANCE -> 0xFF4FD1C5.toInt()
                else -> 0xFFE9C874.toInt()
            }
        )

        val prayerLabel = getString(labelOf(prayer))
        findViewById<TextView>(R.id.text_prayer)?.text = getString(R.string.adhan_prayer_header_fmt, prayerLabel)
        findViewById<TextView>(R.id.text_location_date)?.text = buildLocationDateLine()
        updateClockText()
        textSubtitle?.text = ADHAN_PHRASES.first()

        findViewById<View>(R.id.button_stop)?.setOnClickListener { stopEverything() }
        findViewById<View>(R.id.button_dismiss)?.setOnClickListener { stopEverything() }
        findViewById<View>(R.id.text_overlay_note)?.visibility =
            if (settings.adhanLaunchMode == SettingsStore.LAUNCH_FULL_SCREEN_INTENT) View.GONE
            else View.VISIBLE

        if (preview) {
            // Keep sample artwork & controls visible during silent preview so users can judge the design.
            ringProgress?.progress = 340
            progressBar?.progress = 340
            equalizer?.setAnimating(true)
            resonance?.setAnimating(true)
            textRemain?.text = getString(R.string.adhan_preview_silent)
            handler.postDelayed(previewPulse, 1_000L)
        } else {
            if (!AdhanService.Playing.active) AdhanService.start(this, prayer, eventId)
            equalizer?.setAnimating(true)
            resonance?.setAnimating(true)
            syncTotal(AdhanService.Playing.totalSeconds)
            startProgressPulse()
        }
    }

    override fun onResume() {
        super.onResume()
        LocalBroadcastManager.getInstance(this)
            .registerReceiver(stoppedReceiver, IntentFilter(Intents.ACTION_PLAYING))
        syncTotal(AdhanService.Playing.totalSeconds)
    }

    override fun onPause() {
        runCatching {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(stoppedReceiver)
        }
        super.onPause()
    }

    private fun updateClockText() {
        val schedule = ScheduleRepository.get(this)
        val locale = App.locale()
        val time = LocalTime.now(schedule.zone())
        textClock?.text = TimeFormat.civil(time, !settings.display24Hour, locale)
    }

    private fun buildLocationDateLine(): String {
        val schedule = ScheduleRepository.get(this)
        val today = LocalDate.now(schedule.zone())
        val locale = App.locale()
        val jalali = JalaliDate.of(today)
        val jMonths = JALALI_MONTH_RES.map { getString(it) }
        val jDate = PersianCalendarText.line(
            date = jalali,
            monthNames = jMonths,
            pattern = getString(R.string.jalali_with_year),
            dayText = TimeFormat.number(jalali.day, locale),
            yearText = TimeFormat.number(jalali.year, locale)
        )
        val hijri = HijriCalendarStore.get(this)?.hijriOf(today) ?: HijriDate.of(today, settings.hijriOffsetDays)
        val hMonths = HIJRI_MONTH_RES.map { getString(it) }
        val hDate = HijriText.format(
            date = hijri,
            monthNames = hMonths,
            pattern = getString(R.string.hijri_with_year),
            dayText = TimeFormat.number(hijri.day, locale),
            yearText = TimeFormat.number(hijri.year, locale)
        )
        val city = schedule.positionLabel(this)
        // Isolate each segment so an LTR city name (e.g. "Tehran") cannot reorder neighboring RTL numerals.
        return "\u2068$city\u2069 · \u2068$jDate\u2069 · \u2068$hDate\u2069"
    }

    /** Only ticks the bar; the audio itself is owned by the service, never by this Activity. */
    private fun startProgressPulse() {
        handler.removeCallbacks(pulse)
        handler.postDelayed(pulse, 1_000L)
    }

    private val previewPulse = object : Runnable {
        override fun run() {
            elapsed++
            updateClockText()
            textSubtitle?.text = ADHAN_PHRASES[(elapsed / 5) % ADHAN_PHRASES.size]
            val p = ((elapsed * 18) % 1000).coerceAtLeast(120)
            ringProgress?.progress = p
            progressBar?.progress = p
            handler.postDelayed(this, 1_000L)
        }
    }

    private val pulse = object : Runnable {
        override fun run() {
            updateClockText()
            textSubtitle?.text = ADHAN_PHRASES[(elapsed / 7) % ADHAN_PHRASES.size]
            if (totalSeconds <= 0) syncTotal(AdhanService.Playing.totalSeconds)
            if (totalSeconds > 0) {
                val remaining = (totalSeconds - elapsed).coerceAtLeast(0)
                val progress = 1000 - remaining * 1000 / totalSeconds
                progressBar?.progress = progress
                ringProgress?.progress = progress
                textRemain?.text = getString(R.string.adhan_seconds_left, remaining)
            }
            elapsed++
            if (AdhanService.Playing.active || elapsed < STARTUP_GRACE_SECONDS) {
                handler.postDelayed(this, 1_000L)
            } else {
                close()
            }
        }
    }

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
        equalizer?.setAnimating(false)
        resonance?.setAnimating(false)
        handler.removeCallbacksAndMessages(null)
        finish()
        overridePendingTransitionSafely()
    }

    private fun overridePendingTransitionSafely() {
        runCatching { overridePendingTransition(0, 0) }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() = stopEverything()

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
        equalizer?.setAnimating(false)
        resonance?.setAnimating(false)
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
        const val PREVIEW_EVENT = -1
        private const val STARTUP_GRACE_SECONDS = 5

        private val ADHAN_PHRASES = listOf(
            "اللَّهُ أَكْبَرُ، اللَّهُ أَكْبَرُ",
            "أَشْهَدُ أَنْ لَا إِلَٰهَ إِلَّا اللَّهُ",
            "أَشْهَدُ أَنَّ مُحَمَّدًا رَسُولُ اللَّهِ",
            "حَيَّ عَلَى الصَّلَاةِ",
            "حَيَّ عَلَى الْفَلَاحِ",
            "حَيَّ عَلَىٰ خَيْرِ الْعَمَلِ"
        )

        private val JALALI_MONTH_RES = intArrayOf(
            R.string.jalali_month_1, R.string.jalali_month_2, R.string.jalali_month_3,
            R.string.jalali_month_4, R.string.jalali_month_5, R.string.jalali_month_6,
            R.string.jalali_month_7, R.string.jalali_month_8, R.string.jalali_month_9,
            R.string.jalali_month_10, R.string.jalali_month_11, R.string.jalali_month_12
        )

        private val HIJRI_MONTH_RES = intArrayOf(
            R.string.hijri_month_1, R.string.hijri_month_2, R.string.hijri_month_3,
            R.string.hijri_month_4, R.string.hijri_month_5, R.string.hijri_month_6,
            R.string.hijri_month_7, R.string.hijri_month_8, R.string.hijri_month_9,
            R.string.hijri_month_10, R.string.hijri_month_11, R.string.hijri_month_12
        )

        fun intent(context: Context, prayer: Prayer, eventId: Int): Intent =
            Intents.adhanScreen(context, prayer, eventId)
    }
}
