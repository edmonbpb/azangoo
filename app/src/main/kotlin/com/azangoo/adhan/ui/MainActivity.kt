package com.azangoo.adhan.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.core.CalculationMethod
import com.azangoo.adhan.core.HijriDate
import com.azangoo.adhan.core.HijriText
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.core.PrayerTimes
import com.azangoo.adhan.core.Qibla
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityMainBinding
import com.azangoo.adhan.notif.Notifier
import com.azangoo.adhan.overlay.OverlayAccess
import com.azangoo.adhan.util.TimeFormat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The whole app on one screen: where you are, what time it is, what comes next.
 *
 * Built from statically inflated rows rather than a RecyclerView. Eight rows rebuilt once a day do
 * not need a recycled pool, and on a 1 GB device skipping the RecyclerView + Adapter pair is a
 * measurable amount of retained heap.
 */
class MainActivity : LocalizedActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var settings: SettingsStore
    private lateinit var schedule: ScheduleRepository
    private val handler = Handler(Looper.getMainLooper())
    private val rows = LinkedHashMap<Prayer, View>()
    private var renderedDay: LocalDate? = null

    private val askLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            // Without the flag the GPS path never counts as onboarding: the welcome card would stay
            // up and App.onCreate would refuse to re-arm the alarm on the next launch, so the Adhan
            // silently stops arriving even though the timetable on screen looks perfectly live.
            settings.onboardingDone = true
            refreshLocation()
        } else renderAll(force = true)
    }

    private val playingReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            binding.groupPlaying.visibility =
                if (intent.getBooleanExtra(Intents.EXTRA_PLAYING, false)) View.VISIBLE else View.GONE
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            renderCountdown()
            handler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsStore.get(this)
        schedule = ScheduleRepository.get(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyLayoutStyle()
        buildRows()

        binding.navTimes.setBackgroundResource(R.drawable.bg_nav_pill)
        binding.navTimes.alpha = 1f
        binding.navQibla.alpha = 0.55f
        binding.navTheme.alpha = 0.55f
        binding.navSettings.alpha = 0.55f
        binding.navQibla.setOnClickListener { startActivity(Intents.qibla(this)) }
        binding.navTheme.setOnClickListener { startActivity(Intents.themePicker(this)) }
        binding.navSettings.setOnClickListener { startActivity(Intents.settings(this)) }
        binding.navTimes.setOnClickListener { }
        binding.buttonLocation.setOnClickListener { startActivity(Intents.cityPicker(this)) }
        binding.buttonHealth.setOnClickListener { startActivity(Intents.permissionHealth(this)) }
        binding.cardNext.setOnClickListener {
            startActivity(
                Intents.adhanScreen(this, runCatching { schedule.next()?.prayer }
                    .getOrNull() ?: Prayer.FAJR, 0)
            )
        }
        binding.buttonUseLocation.setOnClickListener { askLocation.launch(LOCATION_PERMISSIONS) }
        binding.buttonChooseCity.setOnClickListener { startActivity(Intents.cityPicker(this)) }
    }

    override fun onResume() {
        super.onResume()
        Notifier.createChannels(this)
        LocalBroadcastManager.getInstance(this)
            .registerReceiver(playingReceiver, IntentFilter(Intents.ACTION_PLAYING))
        renderAll(force = true)
        applyLayoutStyle()
        handler.post(tick)
        renderHealth()
        if (settings.locationMode == SettingsStore.MODE_GPS &&
            LocationController.hasPermission(this) && !settings.hasCoordinates
        ) {
            refreshLocation()
        }
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        runCatching {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(playingReceiver)
        }
        super.onPause()
    }

    // ---- rows -----------------------------------------------------------------------------------

    /** Rebuilt only when the "show sunrise" preference flips, which is why it is not in onResume. */
    private fun buildRows() {
        val container: LinearLayout = binding.timesContainer
        container.removeAllViews()
        rows.clear()
        val shown = ArrayList<Prayer>(7)
        shown += Prayer.FAJR
        if (settings.showSunriseAndImsak) shown += Prayer.SUNRISE
        shown += listOf(Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
        for (prayer in shown) {
            val row = LayoutInflater.from(this).inflate(R.layout.item_prayer_time, container, false)
            row.findViewById<TextView>(R.id.prayer_name).setText(labelOf(prayer))
            val toggle = row.findViewById<ImageButton>(R.id.prayer_toggle)
            if (prayer == Prayer.SUNRISE) {
                toggle.visibility = View.INVISIBLE
                // Sunrise is not a prayer and never rings, so the button is hidden. Its description
                // is cleared too: the XML default still carries the %1$s placeholder unformatted,
                // and an unformatted placeholder would be read out verbatim if the row were ever
                // made visible.
                toggle.contentDescription = null
            } else {
                toggle.visibility = View.VISIBLE
                renderToggle(row, prayer)
                toggle.setOnClickListener {
                    val next = !settings.isEnabled(prayer)
                    settings.setEnabled(prayer, next)
                    AlarmScheduler.rescheduleAll(this, "toggle")
                    renderToggle(row, prayer)
                }
            }
            row.setOnClickListener {
                if (prayer != Prayer.SUNRISE) {
                    startActivity(Intents.adhanScreen(this, prayer, prayer.name.hashCode()))
                }
            }
            rows[prayer] = row
            container.addView(row)
        }
    }

    // ---- rendering ------------------------------------------------------------------------------

    private fun renderAll(force: Boolean) {
        val today = LocalDate.now(schedule.zone())
        if (force || renderedDay != today) {
            renderedDay = today
            buildRows()
            renderHeader(today)
            renderRows(schedule.timesFor(today))
        }
        renderCountdown()
    }

    private fun renderHeader(today: LocalDate) {
        binding.textCity.text = schedule.positionLabel(this)
        // ofLocalizedDate emits ASCII digits even for an Arabic-script locale, so the header date
        // needs the same rewrite the clock times get. Idempotent: an already-mapped digit is left alone.
        binding.textGregorian.text = TimeFormat.toArabicIndicDigits(
            today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(App.locale())),
            App.locale()
        )
        binding.textHijri.visibility = if (settings.showHijri) View.VISIBLE else View.GONE
        if (settings.showHijri) {
            binding.textHijri.text = hijriLine(HijriDate.of(today, settings.hijriOffsetDays))
        }
        binding.textMethod.text = getString(
            R.string.calculation_method_label,
            getString(CalculationMethod.labelRes(settings.methodId))
        )
        binding.groupWelcome.visibility = if (settings.onboardingDone) View.GONE else View.VISIBLE
    }

    /**
     * The Hijri line, in the app's own language: month names, digits and word order all resolved
     * from the effective locale.
     *
     * This line used to be `HijriDate.format(Locale.getDefault().language == "ar")`, which had two
     * separate faults. It asked the *system* locale, not the one the user picked in Settings, so it
     * disagreed with the rest of the screen whenever the app language differed. And it compared the
     * language code against the literal string "ar", so the only thing that ever switched script was
     * a code this app does not even offer - a Persian reader got Latin month names with ASCII
     * digits.
     *
     * The script question is now answered by `TimeFormat.usesArabicIndicDigits`, which reads the
     * locale's script rather than a hardcoded language list, and which `TimeFormat.number` below
     * already applies to both numbers. One predicate now drives the digits and the resource lookup
     * that supplies the names, and neither has a hardcoded "ar" left in it.
     *
     * Note the year is kept for every locale. The old `arabic` branch dropped it while the Latin
     * branch kept it, which reads as an oversight rather than a design - and now that Persian
     * resolves to the Arabic-script branch, dropping it would take the year away from exactly the
     * audience that most expects to see it. `R.string.hijri_without_year` is kept as the
     * translatable carrier of the short form for a locale that wants it.
     */
    private fun hijriLine(date: HijriDate): String {
        val locale = App.locale()
        val context = App.effectiveContext(this)
        return HijriText.format(
            date = date,
            monthNames = HIJRI_MONTH_RES.map { context.getString(it) },
            pattern = context.getString(R.string.hijri_with_year),
            dayText = TimeFormat.number(date.day, locale),
            yearText = TimeFormat.number(date.year, locale)
        )
    }

    private fun renderToggle(row: View, prayer: Prayer) {
        val toggle = row.findViewById<ImageButton>(R.id.prayer_toggle)
        if (prayer == Prayer.SUNRISE) return
        val enabled = settings.isEnabled(prayer)
        toggle.isSelected = enabled
        toggle.setImageResource(if (enabled) R.drawable.ic_bell_on else R.drawable.ic_bell_off)
        toggle.alpha = if (enabled) 1f else 0.4f
        // The talk-back label names the prayer, because a list of eight identical "alarm on" buttons
        // is useless to a screen reader. labelOf() is the same name the row shows.
        toggle.contentDescription = getString(
            if (enabled) R.string.prayer_alarm_on else R.string.prayer_alarm_off,
            getString(labelOf(prayer))
        )
    }

    private fun renderRows(times: PrayerTimes) {
        val hour12 = !settings.display24Hour
        for ((prayer, row) in rows) {
            row.findViewById<TextView>(R.id.prayer_time).text =
                times.timeOf(prayer)?.let { TimeFormat.civil(it, hour12, resources.configuration.locales[0]) } ?: "—"
            renderToggle(row, prayer)
        }
        val extras = if (settings.showSunriseAndImsak) View.VISIBLE else View.GONE
        binding.textImsak.visibility = extras
        binding.textImsak.text = getString(
            R.string.imsak_at, times.imsak?.let { TimeFormat.civil(it, hour12, resources.configuration.locales[0]) } ?: "—"
        )
        binding.textMidnight.text = getString(
            R.string.midnight_at, times.shariMidnight?.let { TimeFormat.civil(it, hour12, resources.configuration.locales[0]) } ?: "—"
        )
        binding.textQibla.text = getString(
            R.string.qibla_bearing,
            runCatching { Qibla.bearing(schedule.coordinates()) }.getOrDefault(0.0)
        )
    }

    /**
     * Applies the three layout styles. Deliberately absolute rather than diff-based: this runs in
     * onCreate and in onResume, and a user can walk settings -> picker -> back, so the style can
     * have changed underneath a screen that is already inflated. Setting every property the style
     * owns on every call is what makes "minimal then arc" restore the card fill instead of leaving
     * it transparent forever.
     */
    private fun applyLayoutStyle() {
        val style = settings.layoutStyle
        // The card drawable lives behind a theme attribute, so it has to be resolved rather than
        // named: a literal R.drawable.bg_card would ignore whichever skin is active.
        val cardRes = TypedValue()
        theme.resolveAttribute(R.attr.azCard, cardRes, true)
        binding.cardNext.setBackgroundResource(
            if (Layouts.isMinimal(style)) android.R.color.transparent else cardRes.resourceId
        )
        binding.headerBand.setBackgroundResource(
            if (Layouts.isCelestial(style)) R.drawable.bg_hero_sky_stars else 0
        )
        binding.arcGauge.visibility = if (Layouts.isArc(style)) View.VISIBLE else View.GONE
        binding.progressNext.visibility =
            if (Layouts.isCelestial(style)) View.VISIBLE else View.GONE
    }

    private fun renderCountdown() {
        val now = LocalDateTime.now(schedule.zone())
        val next = runCatching { schedule.countdown(now) }.getOrNull()
        if (next == null) {
            binding.textCountdown.setText(R.string.all_prayers_disabled)
            binding.textNextPrayer.setText(R.string.none)
            binding.textNextDay.visibility = View.GONE
            if (Layouts.isArc(settings.layoutStyle)) {
                binding.arcGauge.setProgress(0f)
            }
            return
        }
        binding.textNextPrayer.setText(labelOf(next.prayer))
        binding.textCountdown.text = TimeFormat.countdown(next.duration, resources.configuration.locales[0])
        binding.textNextAt.text = TimeFormat.civil(next.at, !settings.display24Hour, resources.configuration.locales[0])
        // A clock time alone reads as "already passed" when the next prayer is tomorrow's Fajr.
        binding.textNextDay.visibility =
            if (next.at.toLocalDate() != now.toLocalDate()) View.VISIBLE else View.GONE
        val progress = progressOf(now, next)
        if (Layouts.isArc(settings.layoutStyle)) {
            // The gauge draws only the arc. The countdown number stays in text_countdown above it:
            // canvas text is invisible to a screen reader, and printing the same number twice on
            // one card reads as a rendering bug.
            binding.arcGauge.setProgress(progress / 1000f)
        } else {
            binding.progressNext.progress = progress
        }
        highlightCurrent(next.prayer)
        if (renderedDay != now.toLocalDate()) renderAll(force = true)
    }

    /**
     * The bar measures how far this prayer window has run, so its speed matches the number beside
     * it. Without a previous prayer to anchor on it falls back to a 90-minute window.
     */
    private fun progressOf(now: LocalDateTime, next: ScheduleRepository.NextPrayer): Int {
        val anchor = runCatching { schedule.timesFor(now.toLocalDate()).previousBefore(now) }
            .getOrNull() ?: next.at.minusMinutes(90)
        val total = Duration.between(anchor, next.at).seconds
        if (total <= 0L) return 0
        return ((total - next.duration.seconds).toDouble() / total * 1000).toInt().coerceIn(0, 1000)
    }

    private fun highlightCurrent(next: Prayer) {
        for ((prayer, row) in rows) {
            row.isSelected = prayer == next
            row.findViewById<View>(R.id.prayer_indicator).visibility =
                if (prayer == next) View.VISIBLE else View.INVISIBLE
        }
    }

    private fun renderHealth() {
        val reason = when {
            !Notifier.canPostNotifications(this) -> R.string.health_notifications_off
            !OverlayAccess.canScheduleExactAlarms(this) -> R.string.health_exact_alarms_off
            settings.locationMode == SettingsStore.MODE_GPS &&
                !LocationController.hasPermission(this) -> R.string.health_location_off
            !OverlayAccess.isIgnoringBatteryOptimizations(this) -> R.string.health_battery_optimised
            else -> 0
        }
        if (reason == 0) {
            binding.groupHealth.visibility = View.GONE
        } else {
            binding.groupHealth.visibility = View.VISIBLE
            binding.textHealth.setText(reason)
        }
    }

    private fun refreshLocation() {
        binding.textCity.setText(R.string.locating)
        LocationController.updatePosition(this, force = false) { position ->
            runOnUiThread {
                AlarmScheduler.rescheduleAll(this, "location")
                renderAll(force = true)
                renderHealth()
                if (position == null) binding.textCity.text = schedule.positionLabel(this)
            }
        }
    }

    private fun labelOf(prayer: Prayer): Int = when (prayer) {
        Prayer.FAJR -> R.string.fajr
        Prayer.SUNRISE -> R.string.sunrise
        Prayer.DHUHR -> R.string.dhuhr
        Prayer.ASR -> R.string.asr
        Prayer.MAGHRIB -> R.string.maghrib
        Prayer.ISHA -> R.string.isha
    }

    private companion object {
        val LOCATION_PERMISSIONS = arrayOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )

        /**
         * `R.string.hijri_month_1` ... `hijri_month_12`, in Hijri month order.
         *
         * Month names are resource ids rather than a Kotlin array so a locale can spell them in its
         * own script; the index is the arithmetic's business and stays here.
         */
        val HIJRI_MONTH_RES = intArrayOf(
            R.string.hijri_month_1, R.string.hijri_month_2, R.string.hijri_month_3,
            R.string.hijri_month_4, R.string.hijri_month_5, R.string.hijri_month_6,
            R.string.hijri_month_7, R.string.hijri_month_8, R.string.hijri_month_9,
            R.string.hijri_month_10, R.string.hijri_month_11, R.string.hijri_month_12
        )
    }
}
