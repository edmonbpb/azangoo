package com.azangoo.adhan.ui

import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.azangoo.adhan.R
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.PrayerLog
import com.azangoo.adhan.data.PrayerLogCodec
import com.azangoo.adhan.data.PrayerLogEntry
import com.azangoo.adhan.data.PrayerOutcome
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityPrayerLogBinding
import com.azangoo.adhan.util.TimeFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Why each recent prayer did or did not sound, in the user's own words.
 *
 * The failure mode this screen explains is silence: the phone never rang at Fajr and the user has
 * no way to tell whether the alarm never woke, the sound was silenced, or the notification was all
 * the system allowed. One status line per prayer turns that guess into a fact - which is also what
 * makes a support report worth reading.
 */
class PrayerLogActivity : LocalizedActivity() {

    private lateinit var binding: ActivityPrayerLogBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPrayerLogBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        render()
    }

    private fun render() {
        val container = binding.logList
        container.removeAllViews()

        val schedule = ScheduleRepository.get(this)
        val zone = schedule.zone()
        val today = LocalDate.now(zone)
        val settings = SettingsStore.get(this)
        val hour12 = !settings.display24Hour
        val enabled = settings.enabledPrayers
        val locale = resources.configuration.locales[0]
        val now = LocalDateTime.now(zone)

        // Today always shows, even with nothing logged: a fresh install must not look like a blank
        // screen, and a prayer with no record is the most useful thing this page can say.
        val recent = PrayerLog.recent(this, RECORD_HOURS)
        val logged = PrayerLogCodec.days(recent, MAX_DAYS)
        val days = (logged + today.toString()).distinct().sortedDescending().take(MAX_DAYS)
        // The oldest entry is proof recording was running; without one, the build's own install time.
        val recordedSince = recent.minOfOrNull { it.at } ?: buildInstalledAt()
        for (day in days) {
            container.addView(dayHeader(day, today, locale))
            // A damaged day string must not take the screen down with it.
            val times = runCatching { schedule.timesFor(LocalDate.parse(day)) }.getOrNull()
            val entries = PrayerLogCodec.latestForDay(recent, day)
            for (prayer in Prayer.alarmOrder) {
                container.addView(
                    row(
                        prayer, times?.timeOf(prayer), entries[prayer],
                        enabled, hour12, locale, now, recordedSince, zone
                    )
                )
            }
        }
    }

    private fun dayHeader(day: String, today: LocalDate, locale: Locale): TextView {
        val label = when (day) {
            today.toString() -> getString(R.string.prayer_log_today)
            today.minusDays(1).toString() -> getString(R.string.prayer_log_yesterday)
            else -> runCatching {
                // ofPattern keeps ASCII digits even for a Persian locale; map them to the app's block.
                TimeFormat.toArabicIndicDigits(
                    LocalDate.parse(day).format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale)),
                    locale
                )
            }.getOrDefault(day)
        }
        return TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding(0, dp(12), 0, 0)
            text = label
            setTextColor(themeColor(android.R.attr.textColorPrimary))
            setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.text_title))
        }
    }

    private fun row(
        prayer: Prayer,
        time: LocalDateTime?,
        entry: PrayerLogEntry?,
        enabled: Set<Prayer>,
        hour12: Boolean,
        locale: Locale,
        now: LocalDateTime,
        recordedSince: Long,
        zone: java.time.ZoneId
    ): View {
        val view = LayoutInflater.from(this)
            .inflate(R.layout.item_prayer_log, binding.logList, false)
        view.findViewById<TextView>(R.id.log_prayer).setText(prayerLabel(prayer))
        view.findViewById<TextView>(R.id.log_time).text = time
            ?.let { getString(R.string.prayer_log_time, TimeFormat.civil(it, hour12, locale)) }
            ?: DASH

        val status = view.findViewById<TextView>(R.id.log_status)
        // No scheduled time (high latitude) means there is nothing honest to say about delivery.
        if (time == null) {
            status.visibility = View.GONE
            return view
        }
        // A prayer still ahead of us has not failed anything; saying so would accuse a working alarm.
        if (entry == null && time.isAfter(now)) {
            status.visibility = View.GONE
            return view
        }
        // A prayer the user switched off cannot be blamed on a missed wake-up. Sunrise is never an
        // adhan to switch on, so it gets no status at all rather than a false "switched off".
        if (entry == null && prayer == Prayer.SUNRISE) {
            status.visibility = View.GONE
            return view
        }
        if (entry == null && prayer !in enabled) {
            status.setText(R.string.prayer_log_disabled)
            status.setTextColor(ContextCompat.getColor(this, R.color.ok_green))
            return view
        }
        // A prayer that fell due before recording began cannot be blamed on a missed wake-up.
        if (entry == null &&
            time.atZone(zone).toInstant().toEpochMilli() < recordedSince
        ) {
            status.visibility = View.GONE
            return view
        }
        status.setText(statusLabel(entry?.outcome))
        // Silent and switched-off are the user's own choices, not a fault.
        val deliberate = entry?.outcome == PrayerOutcome.PLAYED ||
            entry?.outcome == PrayerOutcome.SILENT ||
            entry?.outcome == PrayerOutcome.DISABLED
        status.setTextColor(
            ContextCompat.getColor(this, if (deliberate) R.color.ok_green else R.color.warn_red)
        )
        return view
    }

    private fun prayerLabel(prayer: Prayer): Int = when (prayer) {
        Prayer.FAJR -> R.string.fajr
        Prayer.DHUHR -> R.string.dhuhr
        Prayer.ASR -> R.string.asr
        Prayer.MAGHRIB -> R.string.maghrib
        Prayer.ISHA -> R.string.isha
        Prayer.SUNRISE -> R.string.sunrise
    }

    private fun statusLabel(outcome: PrayerOutcome?): Int = when (outcome) {
        null -> R.string.prayer_log_no_record
        PrayerOutcome.PLAYED -> R.string.prayer_log_played
        PrayerOutcome.SILENT -> R.string.prayer_log_silent
        PrayerOutcome.NO_AUDIO -> R.string.prayer_log_no_audio
        PrayerOutcome.SHOWN_ONLY -> R.string.prayer_log_shown_only
        PrayerOutcome.DISMISSED -> R.string.prayer_log_dismissed
        PrayerOutcome.DISABLED -> R.string.prayer_log_disabled
        PrayerOutcome.DUPLICATE_IGNORED -> R.string.prayer_log_duplicate
        PrayerOutcome.NOT_SCHEDULED -> R.string.prayer_log_not_scheduled
    }

    private fun themeColor(attr: Int): Int {
        val value = TypedValue()
        return if (theme.resolveAttribute(attr, value, true)) value.data else Color.BLACK
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    /**
     * The fallback start of recording when no entry exists yet: lastUpdateTime, not firstInstallTime,
     * because an upgrade is when this feature actually arrived on the phone.
     */
    private fun buildInstalledAt(): Long = runCatching {
        packageManager.getPackageInfo(packageName, 0).lastUpdateTime
    }.getOrDefault(0L)

    private companion object {
        const val MAX_DAYS = 2
        const val RECORD_HOURS = 72
        const val DASH = "\u2014"
    }
}
