package com.azangoo.adhan.ui

import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.azangoo.adhan.App
import com.azangoo.adhan.R
import com.azangoo.adhan.core.CalculationMethod
import com.azangoo.adhan.core.HijriCalendar
import com.azangoo.adhan.core.HijriDate
import com.azangoo.adhan.core.HijriText
import com.azangoo.adhan.core.JalaliDate
import com.azangoo.adhan.core.PersianCalendarText
import com.azangoo.adhan.data.CalendarEvents
import com.azangoo.adhan.data.HijriCalendarStore
import com.azangoo.adhan.data.OccasionStore
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.IncludeHeaderBandBinding
import com.azangoo.adhan.util.TimeFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** One copy of every header field. All six boxes are written from the same instance. */
data class HeaderLines(
    val clock: String,
    val jalali: String,
    val hijri: String,
    val showHijri: Boolean,
    val gregorian: String,
    val occasion: String?,
    val location: String,
    val method: String
)

/**
 * Writes the header band's six compositions from one set of live values.
 *
 * The band lives in `include_header_band.xml` and is inflated both by the times screen and by the
 * appearance picker's preview, so the date, Hijri and occasion rules must not be copied into two
 * places: a change to the measured-table fallback in one of them would otherwise leave the preview
 * showing a different date from the screen it is previewing.
 */
object HeaderTextBuilder {

    /** The live values for today, computed exactly as the times screen has always computed them. */
    fun lines(activity: AppCompatActivity): HeaderLines {
        val settings = SettingsStore.get(activity)
        val schedule = ScheduleRepository.get(activity)
        val today = LocalDate.now(schedule.zone())
        // ofLocalizedDate emits ASCII digits even for an Arabic-script locale, so the header date
        // needs the same rewrite the clock times get. Idempotent: an already-mapped digit is left alone.
        val gregorianText = TimeFormat.toArabicIndicDigits(
            today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(App.locale())),
            App.locale()
        )
        // One Hijri date per screen. The measured table wins when it covers today, because it is
        // the official month starts; the arithmetic calendar is only the fallback for a date
        // outside the table's range, where the header still needs something to show.
        val calendar = HijriCalendarStore.get(activity)
        val measured = calendar?.hijriOf(today)
        val showHijri = settings.showHijri
        val hijriText =
            if (showHijri) hijriLine(activity, measured ?: HijriDate.of(today, settings.hijriOffsetDays)) else ""
        val jalaliText = jalaliLine(activity, JalaliDate.of(today))
        val occasionText = occasionLine(activity, today, calendar)
        val methodText = activity.getString(
            R.string.calculation_method_label,
            activity.getString(CalculationMethod.labelRes(settings.methodId))
        )
        val locationText = activity.getString(
            R.string.prayer_horizon,
            schedule.positionLabel(activity)
        )
        return HeaderLines(
            // The live tick in the times screen fills the clock every second, so there is nothing to
            // compute here; an empty string is what renderHeader has always left it at.
            clock = "",
            jalali = jalaliText,
            hijri = hijriText,
            showHijri = showHijri,
            gregorian = gregorianText,
            occasion = occasionText,
            location = locationText,
            method = methodText
        )
    }

    /** Writes [lines] into all six boxes; only the visible one is read, but all six stay in step. */
    fun fill(binding: IncludeHeaderBandBinding, lines: HeaderLines) {
        val hijriVisibility = if (lines.showHijri) View.VISIBLE else View.GONE
        val occasionVisibility = if (lines.occasion != null) View.VISIBLE else View.GONE
        val occasionText = lines.occasion ?: ""
        for (t in texts(binding)) {
            t.location.text = lines.location
            t.clock.text = lines.clock
            t.jalali.text = lines.jalali
            t.hijri.text = lines.hijri
            t.hijri.visibility = hijriVisibility
            t.occasion.visibility = occasionVisibility
            t.occasion.text = occasionText
            t.gregorian.text = lines.gregorian
            t.method.text = lines.method
        }
    }

    /** Shows exactly one box; anything unrecognised falls back to the centered clock. */
    fun show(binding: IncludeHeaderBandBinding, headerStyle: String) {
        binding.headerCenter.visibility = visibleIf(headerStyle == SettingsStore.HERO_CENTER)
        binding.headerSpread.visibility = visibleIf(headerStyle == SettingsStore.HERO_SPREAD)
        binding.headerChips.visibility = visibleIf(headerStyle == SettingsStore.HERO_CHIPS)
        binding.headerColumns.visibility = visibleIf(headerStyle == SettingsStore.HERO_COLUMNS)
        binding.headerTrio.visibility = visibleIf(headerStyle == SettingsStore.HERO_TRIO)
        binding.headerGlass.visibility = visibleIf(headerStyle == SettingsStore.HERO_GLASS)
    }

    private fun visibleIf(matches: Boolean): Int = if (matches) View.VISIBLE else View.GONE

    /** The seven writable fields of one box. */
    private class Fields(
        val location: TextView,
        val clock: TextView,
        val jalali: TextView,
        val hijri: TextView,
        val gregorian: TextView,
        val occasion: TextView,
        val method: TextView
    )

    private fun texts(binding: IncludeHeaderBandBinding): List<Fields> = listOf(
        Fields(binding.textLocationCenter, binding.textClockCenter, binding.textJalaliCenter,
            binding.textHijriCenter, binding.textGregorianCenter, binding.textOccasionCenter, binding.textMethodCenter),
        Fields(binding.textLocationSpread, binding.textClockSpread, binding.textJalaliSpread,
            binding.textHijriSpread, binding.textGregorianSpread, binding.textOccasionSpread, binding.textMethodSpread),
        Fields(binding.textLocationChips, binding.textClockChips, binding.textJalaliChips,
            binding.textHijriChips, binding.textGregorianChips, binding.textOccasionChips, binding.textMethodChips),
        Fields(binding.textLocationColumns, binding.textClockColumns, binding.textJalaliColumns,
            binding.textHijriColumns, binding.textGregorianColumns, binding.textOccasionColumns, binding.textMethodColumns),
        Fields(binding.textLocationTrio, binding.textClockTrio, binding.textJalaliTrio,
            binding.textHijriTrio, binding.textGregorianTrio, binding.textOccasionTrio, binding.textMethodTrio),
        Fields(binding.textLocationGlass, binding.textClockGlass, binding.textJalaliGlass,
            binding.textHijriGlass, binding.textGregorianGlass, binding.textOccasionGlass, binding.textMethodGlass)
    )

    /**
     * The decade day when there is one, otherwise the countdown to the next event, otherwise null.
     * Read from the measured table only: without it there is no Hijri day to measure against.
     */
    private fun occasionLine(
        activity: AppCompatActivity,
        today: LocalDate,
        hijri: HijriCalendar?
    ): String? {
        if (hijri == null) return null
        val occasions = OccasionStore.get(activity)
        val decadeDay = CalendarEvents.decadeDay(today, hijri, 1)
        if (decadeDay != null) {
            return activity.getString(
                R.string.event_decade_day,
                TimeFormat.number(decadeDay, activity.resources.configuration.locales[0]),
                activity.getString(R.string.hijri_month_1)
            )
        }
        val next = CalendarEvents.next(today, hijri, occasions) ?: return null
        val titleRes = CalendarText.titleRes(next.first.key)
        if (titleRes == 0) return null
        return activity.getString(
            R.string.event_days_until,
            TimeFormat.number(next.second, activity.resources.configuration.locales[0]),
            activity.getString(titleRes)
        )
    }

    /**
     * The Hijri date in the locale's own month names.
     *
     * The Application context, not the Activity's: an Activity's base context already carries the
     * text-size step, so scaling it again would square the multiplier. Only strings are read from
     * the result, and a string lookup ignores fontScale, but a second scaling is a trap for whoever
     * later reads a dimension through this context.
     */
    private fun hijriLine(activity: AppCompatActivity, date: HijriDate): String {
        val locale = App.locale()
        val context = (activity.application as App).localized()
        return HijriText.format(
            date = date,
            monthNames = HIJRI_MONTH_RES.map { context.getString(it) },
            pattern = context.getString(R.string.hijri_with_year),
            dayText = TimeFormat.number(date.day, locale),
            yearText = TimeFormat.number(date.year, locale)
        )
    }

    /** The Jalali date in the locale's own month names; see [hijriLine] for the context choice. */
    private fun jalaliLine(activity: AppCompatActivity, date: JalaliDate): String {
        val locale = App.locale()
        val context = (activity.application as App).localized()
        return PersianCalendarText.line(
            date = date,
            monthNames = JALALI_MONTH_RES.map { context.getString(it) },
            pattern = context.getString(R.string.jalali_with_year),
            dayText = TimeFormat.number(date.day, locale),
            yearText = TimeFormat.number(date.year, locale)
        )
    }

    /**
     * `R.string.hijri_month_1` ... `hijri_month_12`, in Hijri month order.
     *
     * Month names are resource ids rather than a Kotlin array so a locale can spell them in its
     * own script; the index is the arithmetic's business and stays here.
     */
    private val HIJRI_MONTH_RES = intArrayOf(
        R.string.hijri_month_1, R.string.hijri_month_2, R.string.hijri_month_3,
        R.string.hijri_month_4, R.string.hijri_month_5, R.string.hijri_month_6,
        R.string.hijri_month_7, R.string.hijri_month_8, R.string.hijri_month_9,
        R.string.hijri_month_10, R.string.hijri_month_11, R.string.hijri_month_12
    )
    private val JALALI_MONTH_RES = intArrayOf(
        R.string.jalali_month_1, R.string.jalali_month_2, R.string.jalali_month_3,
        R.string.jalali_month_4, R.string.jalali_month_5, R.string.jalali_month_6,
        R.string.jalali_month_7, R.string.jalali_month_8, R.string.jalali_month_9,
        R.string.jalali_month_10, R.string.jalali_month_11, R.string.jalali_month_12
    )
}
