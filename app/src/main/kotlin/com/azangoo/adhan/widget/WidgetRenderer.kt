package com.azangoo.adhan.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.core.HijriDate
import com.azangoo.adhan.core.HijriText
import com.azangoo.adhan.core.JalaliDate
import com.azangoo.adhan.core.PersianCalendarText
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.core.PrayerTimes
import com.azangoo.adhan.data.HijriCalendarStore
import com.azangoo.adhan.data.OccasionStore
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.ui.CalendarText
import com.azangoo.adhan.util.TimeFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Draws each home-screen widget style into a [RemoteViews], applying live user customizations
 * (font scale, text/accent colors, section toggles, and selectable Zikr counter UX models).
 */
object WidgetRenderer {

    private const val TAG = "WidgetRenderer"

    private const val RC_QIBLA = 0x51
    private const val RC_MAIN = 0x53
    private const val RC_MUTE = 0x61
    private const val RC_ZIKR_INC = 0x71
    private const val RC_ZIKR_RESET = 0x72
    private const val RC_TAQIB_INC = 0x73
    private const val RC_TAQIB_RESET = 0x74
    private const val RC_TAQIB_NEXT = 0x75
    private const val RC_TAQIB_SELECT = 0x76
    private const val RC_D12_TAB = 0x79

    private val STRIP5_PRAYERS = WidgetMath.DAILY_FIVE
    private val STRIP5_BOX_IDS = intArrayOf(
        R.id.cell_fajr_box, R.id.cell_dhuhr_box, R.id.cell_asr_box,
        R.id.cell_maghrib_box, R.id.cell_isha_box
    )
    private val STRIP5_CELL_IDS = intArrayOf(
        R.id.cell_fajr, R.id.cell_dhuhr, R.id.cell_asr,
        R.id.cell_maghrib, R.id.cell_isha
    )
    private val STRIP5_LABEL_IDS = intArrayOf(
        R.id.cell_fajr_label, R.id.cell_dhuhr_label, R.id.cell_asr_label,
        R.id.cell_maghrib_label, R.id.cell_isha_label
    )

    private val STRIP6_PRAYERS = WidgetMath.FULL_SIX
    private val STRIP6_BOX_IDS = intArrayOf(
        R.id.cell_fajr_box, R.id.cell_sunrise_box, R.id.cell_dhuhr_box,
        R.id.cell_asr_box, R.id.cell_maghrib_box, R.id.cell_isha_box
    )
    private val STRIP6_CELL_IDS = intArrayOf(
        R.id.cell_fajr, R.id.cell_sunrise, R.id.cell_dhuhr,
        R.id.cell_asr, R.id.cell_maghrib, R.id.cell_isha
    )
    private val STRIP6_LABEL_IDS = intArrayOf(
        R.id.cell_fajr_label, R.id.cell_sunrise_label, R.id.cell_dhuhr_label,
        R.id.cell_asr_label, R.id.cell_maghrib_label, R.id.cell_isha_label
    )

    private val WEEK_BOX_IDS = intArrayOf(
        R.id.week_day_0_box, R.id.week_day_1_box, R.id.week_day_2_box,
        R.id.week_day_3_box, R.id.week_day_4_box, R.id.week_day_5_box, R.id.week_day_6_box
    )
    private val WEEK_LABEL_IDS = intArrayOf(
        R.id.week_day_0_label, R.id.week_day_1_label, R.id.week_day_2_label,
        R.id.week_day_3_label, R.id.week_day_4_label, R.id.week_day_5_label, R.id.week_day_6_label
    )
    private val WEEK_NUM_IDS = intArrayOf(
        R.id.week_day_0_num, R.id.week_day_1_num, R.id.week_day_2_num,
        R.id.week_day_3_num, R.id.week_day_4_num, R.id.week_day_5_num, R.id.week_day_6_num
    )

    fun layoutForStyle(style: WidgetStyle): Int = when (style) {
        WidgetStyle.DEMO_1 -> R.layout.widget_d01_calm
        WidgetStyle.DEMO_2 -> R.layout.widget_d02_strip
        WidgetStyle.DEMO_3 -> R.layout.widget_d03_slim
        WidgetStyle.DEMO_4 -> R.layout.widget_d04_square
        WidgetStyle.DEMO_5 -> R.layout.widget_d05_contrast
        WidgetStyle.DEMO_6 -> R.layout.widget_d06_glass
        WidgetStyle.DEMO_7 -> R.layout.widget_d07_calendar
        WidgetStyle.DEMO_8 -> R.layout.widget_d08_timeline
        WidgetStyle.DEMO_9 -> R.layout.widget_d09_controls
        WidgetStyle.DEMO_10 -> R.layout.widget_d10_paper
        WidgetStyle.DEMO_11 -> R.layout.widget_d11_dual
        WidgetStyle.DEMO_12 -> R.layout.widget_d12_full
    }

    /** Backwards-compatible name for [layoutForStyle]. */
    fun styleLayout(style: WidgetStyle): Int = layoutForStyle(style)

    fun layoutFor(provider: WidgetProvider): Int = when (provider) {
        WidgetProvider.STANDARD -> R.layout.widget_d01_calm
        WidgetProvider.SLIM -> R.layout.widget_d03_slim
        WidgetProvider.SQUARE -> R.layout.widget_d04_square
        WidgetProvider.FULL -> R.layout.widget_d12_full
    }

    private fun styleForLayout(layoutId: Int): WidgetStyle = when (layoutId) {
        R.layout.widget_d01_calm -> WidgetStyle.DEMO_1
        R.layout.widget_d02_strip -> WidgetStyle.DEMO_2
        R.layout.widget_d03_slim -> WidgetStyle.DEMO_3
        R.layout.widget_d04_square -> WidgetStyle.DEMO_4
        R.layout.widget_d05_contrast -> WidgetStyle.DEMO_5
        R.layout.widget_d06_glass -> WidgetStyle.DEMO_6
        R.layout.widget_d07_calendar -> WidgetStyle.DEMO_7
        R.layout.widget_d08_timeline -> WidgetStyle.DEMO_8
        R.layout.widget_d09_controls -> WidgetStyle.DEMO_9
        R.layout.widget_d10_paper -> WidgetStyle.DEMO_10
        R.layout.widget_d11_dual -> WidgetStyle.DEMO_11
        else -> WidgetStyle.DEMO_12
    }

    fun render(context: Context, style: WidgetStyle): RemoteViews =
        renderWithLayout(context, style, layoutForStyle(style), widthDp = null, heightDp = null)

    /** Compatibility overload for callers still passing a provider; the style picks the layout. */
    fun render(context: Context, style: WidgetStyle, provider: WidgetProvider): RemoteViews =
        render(context, style)

    fun renderPreview(context: Context, style: WidgetStyle): RemoteViews = render(context, style)

    /**
     * Size-aware render: the bucket picks a layout that fits the placed size, but the skin
     * (background/accent) always comes from the user's chosen [style], never the substitute's.
     */
    fun renderForDimensions(context: Context, style: WidgetStyle, widthDp: Int, heightDp: Int): RemoteViews {
        val layoutId = when (WidgetSizeBucket.bucketFor(widthDp, heightDp)) {
            WidgetSizeBucket.SLIM -> R.layout.widget_d03_slim
            WidgetSizeBucket.SQUARE -> R.layout.widget_d04_square
            WidgetSizeBucket.STANDARD ->
                if (style == WidgetStyle.DEMO_3 || style == WidgetStyle.DEMO_4) R.layout.widget_d01_calm
                else layoutForStyle(style)
            WidgetSizeBucket.EXPANDED ->
                if (style == WidgetStyle.DEMO_12) R.layout.widget_d12_full
                else layoutForStyle(style)
        }
        return renderWithLayout(context, style, layoutId, widthDp, heightDp)
    }

    private fun effectiveFontScale(userScale: Float, widthDp: Int?, heightDp: Int?): Float {
        if (widthDp == null || heightDp == null) {
            return userScale.coerceAtMost(1.18f)
        }
        val heightCeiling = when {
            heightDp >= 320 -> 1.40f
            heightDp >= 240 -> 1.28f
            heightDp >= 165 -> 1.20f
            else -> 1.15f
        }
        return (userScale * 1.05f).coerceAtMost(heightCeiling)
    }

    private fun renderWithLayout(
        context: Context,
        style: WidgetStyle,
        layoutId: Int,
        widthDp: Int?,
        heightDp: Int?
    ): RemoteViews {
        val appContext = context.applicationContext
        return runCatching {
            val ui = App.effectiveContext(appContext)
            val settings = SettingsStore.get(appContext)
            val schedule = ScheduleRepository.get(appContext)
            val snapshot = data(appContext, ui, settings, schedule)
            snapshot.effectiveScale = effectiveFontScale(snapshot.prefs.fontScale, widthDp, heightDp)
            val skin = WidgetSkins.forStyle(style)
            val views = RemoteViews(appContext.packageName, layoutId)
            // Skin first: the chosen style's background wins over a substitute layout's own.
            runCatching { views.setInt(R.id.widget_root, "setBackgroundResource", skin.background) }
            when (styleForLayout(layoutId)) {
                WidgetStyle.DEMO_1 -> fillD01(appContext, ui, views, snapshot, skin)
                WidgetStyle.DEMO_2 -> fillD02(ui, views, snapshot, skin)
                WidgetStyle.DEMO_3 -> fillD03(appContext, ui, views, snapshot, skin)
                WidgetStyle.DEMO_4 -> fillD04(appContext, ui, views, snapshot, skin)
                WidgetStyle.DEMO_5 -> fillD05(appContext, ui, views, snapshot, skin)
                WidgetStyle.DEMO_6 -> fillD06(appContext, ui, views, snapshot, skin)
                WidgetStyle.DEMO_7 -> fillD07(appContext, ui, views, snapshot, skin)
                WidgetStyle.DEMO_8 -> fillD08(ui, views, snapshot, skin)
                WidgetStyle.DEMO_9 -> fillD09(appContext, ui, views, snapshot, skin)
                WidgetStyle.DEMO_10 -> fillD10(appContext, ui, views, snapshot, skin)
                WidgetStyle.DEMO_11 -> fillD11(appContext, ui, views, snapshot, skin)
                WidgetStyle.DEMO_12 -> fillD12(appContext, ui, views, snapshot, skin)
            }
            fillCaptions(ui, views, styleForLayout(layoutId))
            if (heightDp != null && heightDp < 160 && (heightDp in 95..118 || snapshot.effectiveScale > 1.35f)) {
                runCatching { views.setViewVisibility(R.id.widget_subdates, View.GONE) }
                runCatching { views.setViewVisibility(R.id.widget_ayah_box, View.GONE) }
                runCatching { views.setViewVisibility(R.id.widget_taqib_fa, View.GONE) }
            }
            setClick(appContext, views, R.id.widget_root, RC_MAIN, Intents.main(ui))
            views
        }.getOrElse {
            Log.w(TAG, "could not render widget style ${style.key}; showing the fallback card", it)
            fallback(appContext)
        }
    }

    /**
     * The card that is always drawable: the slim d03 layout in DEMO_1's skin, the app name where
     * the date goes, every live line removed. Every id is guarded.
     */
    fun fallback(context: Context): RemoteViews {
        val appContext = context.applicationContext
        val skin = WidgetSkins.forStyle(WidgetStyle.DEMO_1)
        return RemoteViews(appContext.packageName, R.layout.widget_d03_slim).apply {
            runCatching { setInt(R.id.widget_root, "setBackgroundResource", skin.background) }
            runCatching { setTextViewText(R.id.widget_date, appContext.getString(R.string.app_name)) }
            runCatching { setTextColor(R.id.widget_date, appContext.getColor(skin.ink)) }
            runCatching { setViewVisibility(R.id.widget_clock, View.GONE) }
            runCatching { setTextViewText(R.id.widget_caption, "") }
            runCatching { setViewVisibility(R.id.widget_caption, View.GONE) }
            runCatching { setTextViewText(R.id.widget_prayer, "") }
            runCatching { setTextViewText(R.id.widget_time, "") }
            runCatching { setViewVisibility(R.id.widget_prayer_box, View.GONE) }
            runCatching { setViewVisibility(R.id.button_zikr_count, View.GONE) }
        }
    }

    private class StripEntry(
        val label: String,
        val time: String,
        val compactTime: String,
        val state: SlotState
    )

    private class WidgetPrefsSnapshot(
        val fontScale: Float,
        val customTextColor: Int,
        val customAccentColor: Int,
        val counterStyle: ZikrCounterStyle,
        val showClock: Boolean,
        val showSubDates: Boolean,
        val showOccasions: Boolean,
        val showNearest: Boolean,
        val showZikr: Boolean,
        val showAyah: Boolean,
        val showNextPrayer: Boolean,
        val zikrCount: Int,
        val taqibPrayer: Prayer,
        val taqibCount: Int,
        val d12Tab: Int
    )

    private class WidgetData(
        val locale: Locale,
        val persian: Boolean,
        val dateShort: String,
        val subDates: String,
        val city: String,
        val configured: Boolean,
        val allDisabled: Boolean,
        val nextLabel: String,
        val nextTime: String,
        val nextRemaining: String,
        val nextTomorrow: Boolean,
        val prevLabel: String?,
        val prevTime: String?,
        val strip5: List<StripEntry>,
        val strip6: List<StripEntry>,
        val progress: Int,
        val nextMuted: Boolean,
        val nextEventId: Int,
        val nextMuteAt: Long,
        val weekSlots: List<ReligiousCalendar.WeekDaySlot>,
        val occasionsLine: String,
        val nearestLine: String,
        val d12OccasionLine: String,
        val d12NearestLine: String,
        val zikrDayLabel: String,
        val zikrText: String,
        val ayahText: String,
        val moonText: String,
        val taqibMeta: String,
        val taqibArabic: String,
        val taqibFa: String,
        val taqibTarget: Int,
        val taqibPrayerLabel: String,
        val prefs: WidgetPrefsSnapshot,
        var effectiveScale: Float = prefs.fontScale
    )

    private fun data(
        appContext: Context,
        ui: Context,
        settings: SettingsStore,
        schedule: ScheduleRepository
    ): WidgetData {
        val locale = App.locale()
        val persian = locale.language == "fa"
        val zone = schedule.zone()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val hour12 = !settings.display24Hour
        // MainActivity and ScheduleRepository compute prayer times as soon as coordinates exist
        // (for instance after a legacy upgrade via OnboardingGate or a background GPS fix), so the
        // widget must match hasCoordinates instead of gating on onboardingDone.
        val configured = settings.hasCoordinates

        val jalali = JalaliDate.of(today)
        val monthNames = JALALI_MONTH_RES.map { ui.getString(it) }
        val dayText = TimeFormat.number(jalali.day, locale)
        val yearText = TimeFormat.number(jalali.year, locale)
        val jalaliLine = PersianCalendarText.line(
            date = jalali,
            monthNames = monthNames,
            pattern = ui.getString(R.string.jalali_with_year),
            dayText = dayText,
            yearText = yearText
        )
        val weekdayIdx = PersianCalendarText.weekdayIndex(today.dayOfWeek)
        val weekday = ui.getString(WEEKDAY_RES[weekdayIdx])
        val dateShort = "$weekday · $jalaliLine"

        val hijriResolver: (LocalDate) -> HijriDate = { d ->
            HijriCalendarStore.get(ui)?.hijriOf(d) ?: HijriDate.of(d, settings.hijriOffsetDays)
        }
        val todayHijri = hijriResolver(today)
        val hijriStr = hijriLine(ui, todayHijri, locale)
        val gregStr = today.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
        val subDates = "$hijriStr • $gregStr"

        val enabled = settings.enabledPrayers
        val timesByDay = HashMap<LocalDate, PrayerTimes>()
        fun timesOf(date: LocalDate): PrayerTimes =
            timesByDay.getOrPut(date) { schedule.timesFor(date) }

        val dayTimes = if (configured) timesOf(today) else null
        val next = if (configured) schedule.countdown(now) else null
        val prev = if (configured) {
            dayTimes?.let { prevIn(it, now) } ?: prevIn(timesOf(today.minusDays(1)), now)
        } else null

        val stripDay = next?.at?.toLocalDate() ?: today
        val stripTimes = if (configured) timesOf(stripDay) else null
        val cells5ByPrayer = stripTimes?.let { WidgetMath.strip(it, enabled, next?.prayer, now) }.orEmpty().associateBy { it.prayer }
        val cells6ByPrayer = stripTimes?.let { WidgetMath.fullStrip(it, enabled, next?.prayer, now) }.orEmpty().associateBy { it.prayer }

        fun buildEntries(order: List<Prayer>, map: Map<Prayer, StripCell>): List<StripEntry> =
            order.map { prayer ->
                val cell = map[prayer]
                val full = cell?.at?.let { TimeFormat.civil(it, hour12, locale) } ?: ""
                val compact = if (hour12 && full.contains(' ')) full.substringBefore(' ') else full
                StripEntry(
                    label = ui.getString(labelRes(prayer)),
                    time = full,
                    compactTime = compact,
                    state = cell?.state ?: SlotState.UPCOMING
                )
            }

        val progress = WidgetMath.percent(prev?.second, next?.at, now)
        val mutedAt = settings.mutedPrayerEpochMillis
        val nextMuted = next != null && mutedAt != 0L && mutedAt == next.at.atZone(zone).toInstant().toEpochMilli()

        val nextLabel = when {
            !configured -> ui.getString(R.string.none)
            next != null -> ui.getString(labelRes(next.prayer))
            else -> ui.getString(R.string.all_prayers_disabled)
        }

        val sOcc = ReligiousCalendar.shamsiOccasion(jalali)
        val hOcc = ReligiousCalendar.hijriOccasion(todayHijri)
        val occParts = listOfNotNull(
            sOcc?.let { if (persian) "شمسی: ${it.titleFa}" else "Shamsi: ${it.titleEn}" },
            hOcc?.let { if (persian) "قمری: ${it.titleFa}" else "Hijri: ${it.titleEn}" }
        )
        val occasionsLine = if (occParts.isNotEmpty()) {
            occParts.joinToString(" | ")
        } else {
            ui.getString(R.string.widget_no_occasion)
        }

        val nearest = ReligiousCalendar.nearestReligiousOccasion(today, hijriResolver)
        val nearestLine = if (nearest != null) {
            val title = if (persian) nearest.titleFa else nearest.titleEn
            when (nearest.daysLeft) {
                0 -> ui.getString(R.string.widget_nearest_today, title)
                1 -> ui.getString(R.string.widget_nearest_tomorrow, title)
                else -> ui.getString(R.string.widget_nearest_days, title, TimeFormat.number(nearest.daysLeft, locale))
            }
        } else ""

        // In d12 ("Comprehensive Spiritual"), Tab 2 does not split Shamsi/Hijri lines:
        // show only a concise "Today DD Month Title" when today has a non-religious Jalali event,
        // and show only days remaining to the nearest religious occasion ("20 روز مانده به محرم").
        val d12NonReligiousTitle = resolveTodayNonReligiousTitle(appContext, ui, today, jalali, persian)
        val d12OccasionLine = if (!d12NonReligiousTitle.isNullOrBlank()) {
            ui.getString(
                R.string.widget_d12_occasion_today_fmt,
                dayText,
                monthNames[jalali.month - 1],
                d12NonReligiousTitle
            )
        } else ""
        val d12NearestLine = if (nearest != null) {
            val title = if (persian) nearest.titleFa else nearest.titleEn
            when (nearest.daysLeft) {
                0 -> ui.getString(R.string.widget_d12_nearest_today, title)
                1 -> ui.getString(R.string.widget_d12_nearest_tomorrow, title)
                else -> ui.getString(R.string.widget_d12_nearest_days, title, TimeFormat.number(nearest.daysLeft, locale))
            }
        } else ""

        val defaultTaqibPrayer = if (next?.prayer != null && next.prayer in WidgetMath.DAILY_FIVE) next.prayer else Prayer.FAJR
        val taqibPrayer = WidgetPrefs.selectedTaqibPrayer(appContext, defaultTaqibPrayer)
        val taqib = ReligiousCalendar.taqibForPrayer(taqibPrayer)

        val prefsSnap = WidgetPrefsSnapshot(
            fontScale = WidgetPrefs.fontScale(appContext),
            customTextColor = WidgetPrefs.textColor(appContext),
            customAccentColor = WidgetPrefs.accentColor(appContext),
            counterStyle = WidgetPrefs.counterStyle(appContext),
            showClock = WidgetPrefs.showClock(appContext),
            showSubDates = WidgetPrefs.showSubDates(appContext),
            showOccasions = WidgetPrefs.showOccasions(appContext),
            showNearest = WidgetPrefs.showNearest(appContext),
            showZikr = WidgetPrefs.showZikr(appContext),
            showAyah = WidgetPrefs.showAyah(appContext),
            showNextPrayer = WidgetPrefs.showNextPrayer(appContext),
            zikrCount = WidgetPrefs.zikrCount(appContext, today.toEpochDay()),
            taqibPrayer = taqibPrayer,
            taqibCount = WidgetPrefs.taqibCount(appContext),
            d12Tab = WidgetPrefs.d12Tab(appContext)
        )

        val taqibPrayerLabel = ui.getString(labelRes(taqibPrayer))
        val taqibMeta = ui.getString(
            R.string.widget_taqib_meta_fmt,
            taqibPrayerLabel,
            TimeFormat.number(taqib.targetCount, locale)
        )

        return WidgetData(
            locale = locale,
            persian = persian,
            dateShort = dateShort,
            subDates = subDates,
            city = schedule.positionLabel(ui),
            configured = configured,
            allDisabled = configured && next == null,
            nextLabel = nextLabel,
            nextTime = next?.let { TimeFormat.civil(it.at, hour12, locale) } ?: "",
            nextRemaining = next?.let { remainingText(it.duration, locale) } ?: "",
            nextTomorrow = WidgetMath.isTomorrow(next?.at, today),
            prevLabel = prev?.let { ui.getString(labelRes(it.first)) },
            prevTime = prev?.let { TimeFormat.civil(it.second, hour12, locale) },
            strip5 = buildEntries(STRIP5_PRAYERS, cells5ByPrayer),
            strip6 = buildEntries(STRIP6_PRAYERS, cells6ByPrayer),
            progress = progress,
            nextMuted = nextMuted,
            nextEventId = next?.let { it.prayer.name.hashCode() } ?: 0,
            nextMuteAt = next?.at?.atZone(zone)?.toInstant()?.toEpochMilli() ?: 0L,
            weekSlots = ReligiousCalendar.shamsiWeek(today, hijriResolver),
            occasionsLine = occasionsLine,
            nearestLine = nearestLine,
            d12OccasionLine = d12OccasionLine,
            d12NearestLine = d12NearestLine,
            zikrDayLabel = ui.getString(R.string.widget_zikr_day_fmt, weekday),
            zikrText = ReligiousCalendar.dailyZikr(weekdayIdx),
            ayahText = ReligiousCalendar.dailyAyah(weekdayIdx, persian),
            moonText = ReligiousCalendar.moonBadge(todayHijri, weekdayIdx, persian),
            taqibMeta = taqibMeta,
            taqibArabic = taqib.arabic,
            taqibFa = if (persian) taqib.translationFa else taqib.translationEn,
            taqibTarget = taqib.targetCount,
            taqibPrayerLabel = taqibPrayerLabel,
            prefs = prefsSnap
        )
    }

    private fun remainingText(duration: java.time.Duration, locale: Locale): String {
        val seconds = duration.seconds.coerceIn(0L, 86_399L)
        return TimeFormat.civil(java.time.LocalTime.MIDNIGHT.plusSeconds(seconds), false, locale)
    }

    private fun resolveTodayNonReligiousTitle(
        appContext: Context,
        ui: Context,
        today: LocalDate,
        jalali: JalaliDate,
        persian: Boolean
    ): String? {
        val cal = HijriCalendarStore.get(appContext)
        if (cal != null) {
            val jalaliEvents = com.azangoo.adhan.data.CalendarEvents.on(today, cal, OccasionStore.get(appContext))
                .filter { it.kind == "jalali" }
            for (occ in jalaliEvents) {
                val res = CalendarText.titleRes(occ.key)
                if (res != 0) {
                    val cleaned = ReligiousCalendar.stripDateSuffix(ui.getString(res))
                    if (cleaned.isNotEmpty()) return cleaned
                }
            }
        }
        val fallback = ReligiousCalendar.shamsiOccasion(jalali)?.takeIf { !it.isReligious } ?: return null
        return if (persian) fallback.titleFa else fallback.titleEn
    }

    private fun prevIn(times: PrayerTimes, now: LocalDateTime): Pair<Prayer, LocalDateTime>? =
        Prayer.entries
            .mapNotNull { prayer -> times.timeOf(prayer)?.takeIf { !it.isAfter(now) }?.let { prayer to it } }
            .maxByOrNull { it.second }

    private fun hijriLine(ui: Context, hijriDate: HijriDate, locale: Locale): String =
        HijriText.format(
            date = hijriDate,
            monthNames = HIJRI_MONTH_RES.map { ui.getString(it) },
            pattern = ui.getString(R.string.hijri_with_year),
            dayText = TimeFormat.number(hijriDate.day, locale),
            yearText = TimeFormat.number(hijriDate.year, locale)
        )

    private fun captionLine(ui: Context, data: WidgetData): String = when {
        !data.configured -> ui.getString(R.string.not_set)
        data.allDisabled -> ui.getString(R.string.all_prayers_disabled)
        else -> data.city
    }

    /** What the skin's second line says (master slim/square behaviour, kept for d03/d04). */
    private fun captionText(ui: Context, data: WidgetData, skin: WidgetSkin): String = when (skin.captionMode) {
        CaptionMode.SUB_DATES -> if (data.prefs.showSubDates) data.subDates else ""
        CaptionMode.OCCASIONS -> if (data.prefs.showOccasions) data.occasionsLine else ""
        CaptionMode.CITY -> data.city.ifBlank { captionLine(ui, data) }
        CaptionMode.TIMES -> {
            val fajr = data.strip5.getOrNull(0)?.compactTime.orEmpty()
            val maghrib = data.strip5.getOrNull(3)?.compactTime.orEmpty()
            if (fajr.isNotBlank() && maghrib.isNotBlank()) "$fajr · $maghrib" else data.city
        }
        CaptionMode.NONE -> ""
    }

    private fun countdownText(ui: Context, data: WidgetData): String =
        if (data.prefs.showNextPrayer && data.nextTime.isNotEmpty() && data.nextRemaining.isNotEmpty()) {
            ui.getString(R.string.widget_until_fmt, data.nextRemaining)
        } else ""

    private fun nearestText(data: WidgetData): String =
        if (data.prefs.showNearest) data.nearestLine else ""

    /** Master live counter pill: honours the four ZikrCounterStyle models on layouts that have the button. */
    private fun fillZikrPill(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData,
        skin: WidgetSkin
    ) {
        if (!data.prefs.showZikr && !skin.zikrAlwaysVisible) {
            views.setViewVisibility(R.id.button_zikr_count, View.GONE)
            return
        }
        views.setViewVisibility(R.id.button_zikr_count, View.VISIBLE)
        val count = TimeFormat.number(data.prefs.zikrCount, data.locale)
        val target = TimeFormat.number(100, data.locale)
        val counter = data.prefs.counterStyle
        val label = when (counter) {
            ZikrCounterStyle.CIRCLE -> "(+${TimeFormat.number(1, data.locale)}) $count/$target"
            ZikrCounterStyle.SMART_PILL ->
                if (data.prefs.zikrCount == 0) ui.getString(R.string.widget_zikr_hint_start) else "+ | $count/$target"
            ZikrCounterStyle.THUMB_PAD -> "${ui.getString(R.string.widget_zikr_tap)} · $count/$target"
            ZikrCounterStyle.EXPLICIT_BAR -> "${ui.getString(R.string.widget_zikr_plus)} · $count/$target"
        }
        val background = when (counter) {
            ZikrCounterStyle.CIRCLE -> R.drawable.widget_counter_circle
            ZikrCounterStyle.SMART_PILL -> R.drawable.widget_counter_pill
            ZikrCounterStyle.THUMB_PAD -> R.drawable.widget_counter_thumb
            ZikrCounterStyle.EXPLICIT_BAR -> R.drawable.widget_counter_explicit
        }
        val ink = data.prefs.customTextColor.takeIf { it != 0 } ?: ui.getColor(skin.ink)
        val color = when (counter) {
            ZikrCounterStyle.CIRCLE, ZikrCounterStyle.EXPLICIT_BAR -> ui.getColor(R.color.widget_paper_ink)
            ZikrCounterStyle.THUMB_PAD -> ui.getColor(R.color.widget_bg_bottom)
            ZikrCounterStyle.SMART_PILL -> ink
        }
        views.setTextViewText(R.id.button_zikr_count, label)
        views.setInt(R.id.button_zikr_count, "setBackgroundResource", background)
        applyScaledText(views, R.id.button_zikr_count, 11.5f, data, color)
        setAction(appContext, views, R.id.button_zikr_count, RC_ZIKR_INC, Intents.ACTION_WIDGET_ZIKR_INC, 0)
    }

    private fun applyScaledText(views: RemoteViews, id: Int, baseSp: Float, data: WidgetData, colorOverride: Int = 0) {
        views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, baseSp * data.effectiveScale)
        if (colorOverride != 0) views.setTextColor(id, colorOverride)
    }

    private fun fillWeekStrip(
        ui: Context,
        views: RemoteViews,
        data: WidgetData,
        paper: Boolean = false,
        labelSp: Float = 10.5f,
        numSp: Float = 12.5f
    ) {
        val shortWeekdays = ui.resources.getStringArray(R.array.widget_weekdays_short)
        val todayInk = ui.getColor(R.color.widget_paper_ink)
        val normalBg = if (paper) R.drawable.widget_pill_paper else R.drawable.widget_cell
        val normalLabelColor = data.prefs.customTextColor.takeIf { it != 0 }
            ?: ui.getColor(if (paper) R.color.widget_paper_soft else R.color.widget_ink_soft)
        val normalNumColor = data.prefs.customTextColor.takeIf { it != 0 }
            ?: ui.getColor(if (paper) R.color.widget_paper_ink else R.color.widget_ink)

        data.weekSlots.forEachIndexed { idx, slot ->
            if (idx >= WEEK_BOX_IDS.size) return@forEachIndexed
            val lbl = shortWeekdays.getOrNull(slot.weekdayIndex) ?: ""
            views.setTextViewText(WEEK_LABEL_IDS[idx], lbl)
            views.setTextViewText(WEEK_NUM_IDS[idx], TimeFormat.number(slot.jalali.day, data.locale))
            applyScaledText(views, WEEK_LABEL_IDS[idx], labelSp, data)
            applyScaledText(views, WEEK_NUM_IDS[idx], numSp, data)
            if (slot.isToday) {
                views.setInt(WEEK_BOX_IDS[idx], "setBackgroundResource", R.drawable.widget_day_today)
                views.setTextColor(WEEK_LABEL_IDS[idx], todayInk)
                views.setTextColor(WEEK_NUM_IDS[idx], todayInk)
            } else {
                views.setInt(WEEK_BOX_IDS[idx], "setBackgroundResource", normalBg)
                views.setTextColor(WEEK_LABEL_IDS[idx], normalLabelColor)
                views.setTextColor(WEEK_NUM_IDS[idx], normalNumColor)
            }
        }
    }

    private fun fillZikrSection(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData,
        paper: Boolean = false
    ) {
        if (!data.prefs.showZikr) {
            views.setViewVisibility(R.id.widget_zikr_box, View.GONE)
            return
        }
        views.setViewVisibility(R.id.widget_zikr_box, View.VISIBLE)
        views.setTextViewText(R.id.widget_zikr_day, data.zikrDayLabel)
        views.setTextViewText(R.id.widget_zikr_text, data.zikrText)
        applyScaledText(views, R.id.widget_zikr_day, 10.5f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.widget_zikr_text, 13f, data, data.prefs.customTextColor)

        val count = data.prefs.zikrCount
        val countNum = TimeFormat.number(count, data.locale)
        val targetNum = TimeFormat.number(100, data.locale)
        val btnText = when (data.prefs.counterStyle) {
            ZikrCounterStyle.CIRCLE -> "(+۱) $countNum/$targetNum"
            ZikrCounterStyle.SMART_PILL -> if (count == 0) ui.getString(R.string.widget_zikr_hint_start) else "+ | $countNum/$targetNum"
            ZikrCounterStyle.THUMB_PAD -> "${ui.getString(R.string.widget_zikr_tap)} · $countNum/$targetNum"
            ZikrCounterStyle.EXPLICIT_BAR -> "${ui.getString(R.string.widget_zikr_plus)} · $countNum/$targetNum"
        }
        val bgRes = when (data.prefs.counterStyle) {
            ZikrCounterStyle.CIRCLE -> R.drawable.widget_counter_circle
            ZikrCounterStyle.SMART_PILL -> R.drawable.widget_counter_pill
            ZikrCounterStyle.THUMB_PAD -> R.drawable.widget_counter_thumb
            ZikrCounterStyle.EXPLICIT_BAR -> R.drawable.widget_counter_explicit
        }
        val btnTextColor = when (data.prefs.counterStyle) {
            ZikrCounterStyle.CIRCLE, ZikrCounterStyle.EXPLICIT_BAR -> ui.getColor(R.color.widget_paper_ink)
            ZikrCounterStyle.THUMB_PAD -> ui.getColor(if (paper) R.color.widget_paper_ink else R.color.widget_bg_bottom)
            ZikrCounterStyle.SMART_PILL -> data.prefs.customTextColor.takeIf { it != 0 }
                ?: ui.getColor(if (paper) R.color.widget_paper_ink else R.color.widget_ink)
        }
        views.setTextViewText(R.id.button_zikr_count, btnText)
        views.setInt(R.id.button_zikr_count, "setBackgroundResource", bgRes)
        applyScaledText(views, R.id.button_zikr_count, 12f, data, btnTextColor)

        val showBar = data.prefs.counterStyle == ZikrCounterStyle.EXPLICIT_BAR ||
            (data.prefs.counterStyle == ZikrCounterStyle.SMART_PILL && count > 0)
        views.setViewVisibility(R.id.zikr_progress, if (showBar) View.VISIBLE else View.GONE)
        views.setProgressBar(R.id.zikr_progress, 100, count, false)

        val showReset = count > 0 || data.prefs.counterStyle == ZikrCounterStyle.EXPLICIT_BAR
        views.setViewVisibility(R.id.button_zikr_reset, if (showReset) View.VISIBLE else View.GONE)
        applyScaledText(views, R.id.button_zikr_reset, 12f, data, data.prefs.customTextColor)

        setAction(appContext, views, R.id.button_zikr_count, RC_ZIKR_INC, Intents.ACTION_WIDGET_ZIKR_INC, 0)
        setAction(appContext, views, R.id.button_zikr_reset, RC_ZIKR_RESET, Intents.ACTION_WIDGET_ZIKR_RESET, 0)
    }

    private fun fillClockAndDates(views: RemoteViews, data: WidgetData, accentDefault: Int) {
        views.setViewVisibility(R.id.widget_clock, if (data.prefs.showClock) View.VISIBLE else View.GONE)
        applyScaledText(views, R.id.widget_clock, 24f, data, data.prefs.customAccentColor.takeIf { it != 0 } ?: accentDefault)
        views.setTextViewText(R.id.widget_date, data.dateShort)
        applyScaledText(views, R.id.widget_date, 13.5f, data, data.prefs.customTextColor)
        views.setViewVisibility(R.id.widget_subdates, if (data.prefs.showSubDates) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_subdates, data.subDates)
        applyScaledText(views, R.id.widget_subdates, 11f, data, data.prefs.customTextColor)
    }

    private fun fillNearestAndNextPrayer(views: RemoteViews, data: WidgetData, accentDefault: Int) {
        views.setViewVisibility(R.id.widget_nearest, if (data.prefs.showNearest && data.nearestLine.isNotEmpty()) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_nearest, data.nearestLine)
        applyScaledText(views, R.id.widget_nearest, 11.5f, data, data.prefs.customAccentColor.takeIf { it != 0 } ?: accentDefault)

        views.setViewVisibility(R.id.widget_prayer_box, if (data.prefs.showNextPrayer) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        applyScaledText(views, R.id.widget_prayer, 13f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.widget_time, 14.5f, data, data.prefs.customAccentColor.takeIf { it != 0 } ?: accentDefault)
    }

    private fun fillThemedWeekZikr(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData,
        accentColorRes: Int,
        paper: Boolean = false
    ) {
        val accent = ui.getColor(accentColorRes)
        fillClockAndDates(views, data, accent)
        views.setTextViewText(R.id.widget_city, data.city)
        applyScaledText(views, R.id.widget_city, 10.5f, data, data.prefs.customTextColor)
        fillWeekStrip(ui, views, data, paper = paper, labelSp = 10.5f, numSp = 13f)
        fillZikrSection(appContext, ui, views, data, paper = paper)
        applyScaledText(views, R.id.widget_zikr_day, 10.5f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.widget_zikr_text, 13f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.button_zikr_count, 12f, data)
        applyScaledText(views, R.id.button_zikr_reset, 12f, data, data.prefs.customTextColor)
        fillNearestAndNextPrayer(views, data, accent)
    }

    private fun fillMute(ui: Context, views: RemoteViews, data: WidgetData) {
        if (data.nextTime.isEmpty()) {
            views.setViewVisibility(R.id.button_mute, View.GONE)
            return
        }
        views.setViewVisibility(R.id.button_mute, View.VISIBLE)
        views.setTextViewText(
            R.id.button_mute,
            ui.getString(if (data.nextMuted) R.string.widget_unmute_short else R.string.widget_mute_short)
        )
        views.setInt(
            R.id.button_mute,
            "setBackgroundResource",
            if (data.nextMuted) R.drawable.widget_chip_active else R.drawable.widget_chip
        )
        views.setTextColor(
            R.id.button_mute,
            ui.getColor(if (data.nextMuted) R.color.widget_accent else R.color.widget_ink)
        )
    }

    private fun fillStrip5(ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) {
        val ink = data.prefs.customTextColor.takeIf { it != 0 } ?: ui.getColor(R.color.widget_ink)
        val soft = ui.getColor(R.color.widget_ink_soft)
        val accent = data.prefs.customAccentColor.takeIf { it != 0 } ?: ui.getColor(skin.accent)
        data.strip5.forEachIndexed { index, entry ->
            if (index >= STRIP5_CELL_IDS.size) return@forEachIndexed
            views.setTextViewText(STRIP5_LABEL_IDS[index], entry.label)
            views.setTextViewText(STRIP5_CELL_IDS[index], entry.compactTime)
            applyScaledText(views, STRIP5_LABEL_IDS[index], 10.5f, data)
            applyScaledText(views, STRIP5_CELL_IDS[index], 13f, data)
            when (entry.state) {
                SlotState.NEXT -> {
                    views.setInt(STRIP5_BOX_IDS[index], "setBackgroundResource", R.drawable.widget_cell_next)
                    views.setTextColor(STRIP5_LABEL_IDS[index], ink)
                    views.setTextColor(STRIP5_CELL_IDS[index], accent)
                }
                SlotState.PAST -> {
                    views.setInt(STRIP5_BOX_IDS[index], "setBackgroundResource", R.drawable.widget_cell)
                    views.setTextColor(STRIP5_LABEL_IDS[index], soft)
                    views.setTextColor(STRIP5_CELL_IDS[index], soft)
                }
                SlotState.UPCOMING -> {
                    views.setInt(STRIP5_BOX_IDS[index], "setBackgroundResource", R.drawable.widget_cell)
                    views.setTextColor(STRIP5_LABEL_IDS[index], soft)
                    views.setTextColor(STRIP5_CELL_IDS[index], ink)
                }
            }
        }
    }

    private fun fillStrip6(ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) {
        val ink = data.prefs.customTextColor.takeIf { it != 0 } ?: ui.getColor(R.color.widget_ink)
        val soft = ui.getColor(R.color.widget_ink_soft)
        val accent = data.prefs.customAccentColor.takeIf { it != 0 } ?: ui.getColor(skin.accent)
        data.strip6.forEachIndexed { index, entry ->
            if (index >= STRIP6_CELL_IDS.size) return@forEachIndexed
            views.setTextViewText(STRIP6_LABEL_IDS[index], entry.label)
            views.setTextViewText(STRIP6_CELL_IDS[index], entry.time)
            applyScaledText(views, STRIP6_LABEL_IDS[index], 11.5f, data)
            applyScaledText(views, STRIP6_CELL_IDS[index], 16f, data)
            when (entry.state) {
                SlotState.NEXT -> {
                    views.setInt(STRIP6_BOX_IDS[index], "setBackgroundResource", R.drawable.widget_cell_next)
                    views.setTextColor(STRIP6_LABEL_IDS[index], ink)
                    views.setTextColor(STRIP6_CELL_IDS[index], accent)
                }
                SlotState.PAST -> {
                    views.setInt(STRIP6_BOX_IDS[index], "setBackgroundResource", R.drawable.widget_cell)
                    views.setTextColor(STRIP6_LABEL_IDS[index], soft)
                    views.setTextColor(STRIP6_CELL_IDS[index], soft)
                }
                SlotState.UPCOMING -> {
                    views.setInt(STRIP6_BOX_IDS[index], "setBackgroundResource", R.drawable.widget_cell)
                    views.setTextColor(STRIP6_LABEL_IDS[index], soft)
                    views.setTextColor(STRIP6_CELL_IDS[index], ink)
                }
            }
        }
    }

    private fun fillCaptions(ui: Context, views: RemoteViews, style: WidgetStyle) {
        when (style) {
            WidgetStyle.DEMO_1 -> Unit
            WidgetStyle.DEMO_2 -> Unit
            WidgetStyle.DEMO_3 -> Unit
            WidgetStyle.DEMO_4 -> Unit
            WidgetStyle.DEMO_5 -> Unit
            WidgetStyle.DEMO_6 -> Unit
            WidgetStyle.DEMO_7 -> Unit
            WidgetStyle.DEMO_8 -> Unit
            WidgetStyle.DEMO_9 -> views.setTextViewText(R.id.button_qibla, ui.getString(R.string.widget_qibla))
            WidgetStyle.DEMO_10 -> Unit
            WidgetStyle.DEMO_11 -> Unit
            WidgetStyle.DEMO_12 -> views.setTextViewText(R.id.button_qibla, ui.getString(R.string.widget_qibla))
        }
    }

    // ---- one filler per style, each touching only the ids its own layout declares -----------------

    private fun fillD01(appContext: Context, ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) =
        fillThemedWeekZikr(appContext, ui, views, data, skin.accent)

    private fun fillD02(ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) {
        val accent = ui.getColor(skin.accent)
        fillClockAndDates(views, data, accent)
        fillWeekStrip(ui, views, data, labelSp = 10.5f, numSp = 13f)
        views.setViewVisibility(R.id.widget_occasions, if (data.prefs.showOccasions) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_occasions, data.occasionsLine)
        applyScaledText(views, R.id.widget_occasions, 12.5f, data, data.prefs.customTextColor)
        fillNearestAndNextPrayer(views, data, accent)
    }

    private fun fillD03(appContext: Context, ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) {
        val accent = data.prefs.customAccentColor.takeIf { it != 0 } ?: ui.getColor(skin.accent)
        views.setViewVisibility(R.id.widget_clock, if (data.prefs.showClock) View.VISIBLE else View.GONE)
        applyScaledText(views, R.id.widget_clock, 21f, data, accent)
        views.setTextViewText(R.id.widget_date, data.dateShort)
        applyScaledText(views, R.id.widget_date, 12.5f, data, data.prefs.customTextColor)
        val caption = captionText(ui, data, skin).ifEmpty { nearestText(data) }
        views.setTextViewText(R.id.widget_caption, caption)
        views.setViewVisibility(R.id.widget_caption, if (caption.isEmpty()) View.GONE else View.VISIBLE)
        applyScaledText(views, R.id.widget_caption, 11f, data, data.prefs.customTextColor)
        views.setViewVisibility(R.id.widget_prayer_box, if (data.prefs.showNextPrayer) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        applyScaledText(views, R.id.widget_prayer, 12f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.widget_time, 13.5f, data, accent)

        fillZikrPill(appContext, ui, views, data, skin)
    }

    private fun fillD04(appContext: Context, ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) {
        val accent = data.prefs.customAccentColor.takeIf { it != 0 } ?: ui.getColor(skin.accent)
        views.setViewVisibility(R.id.widget_clock, if (data.prefs.showClock) View.VISIBLE else View.GONE)
        applyScaledText(views, R.id.widget_clock, 26f, data, accent)
        views.setTextViewText(R.id.widget_date, data.dateShort)
        applyScaledText(views, R.id.widget_date, 13f, data, data.prefs.customTextColor)
        fillNearestAndNextPrayer(views, data, accent)
        applyScaledText(views, R.id.widget_prayer, 13.5f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.widget_time, 15f, data, accent)

        // Master square behaviour: the countdown wins the secondary slot, caption/nearest are fallback.
        val countdown = countdownText(ui, data)
        val line = countdown.ifEmpty { captionText(ui, data, skin).ifEmpty { nearestText(data) } }
        views.setTextViewText(R.id.widget_nearest, line)
        views.setViewVisibility(R.id.widget_nearest, if (line.isEmpty()) View.GONE else View.VISIBLE)
        applyScaledText(views, R.id.widget_nearest, 11.5f, data, if (countdown.isEmpty()) data.prefs.customTextColor else accent)
        fillZikrPill(appContext, ui, views, data, skin)
        applyScaledText(views, R.id.button_zikr_count, 12.5f, data)
    }

    private fun fillD05(appContext: Context, ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) =
        fillThemedWeekZikr(appContext, ui, views, data, skin.accent)

    private fun fillD06(appContext: Context, ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) =
        fillThemedWeekZikr(appContext, ui, views, data, skin.accent)

    private fun fillD07(appContext: Context, ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) =
        fillThemedWeekZikr(appContext, ui, views, data, skin.accent)

    private fun fillD08(ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) {
        val accent = data.prefs.customAccentColor.takeIf { it != 0 } ?: ui.getColor(skin.accent)
        views.setViewVisibility(R.id.widget_clock, if (data.prefs.showClock) View.VISIBLE else View.GONE)
        applyScaledText(views, R.id.widget_clock, 22f, data, accent)
        views.setTextViewText(R.id.widget_date, data.dateShort)
        applyScaledText(views, R.id.widget_date, 13.5f, data, data.prefs.customTextColor)
        views.setTextViewText(R.id.widget_city, data.city)
        applyScaledText(views, R.id.widget_city, 11.5f, data, data.prefs.customTextColor)
        views.setViewVisibility(R.id.widget_prayer_box, if (data.prefs.showNextPrayer) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        applyScaledText(views, R.id.widget_prayer, 14.5f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.widget_time, 16f, data, accent)
        views.setProgressBar(R.id.widget_progress, 100, data.progress, false)
        val anchor = if (data.prevLabel != null && data.prevTime != null) {
            ui.getString(R.string.widget_progress_from, data.prevLabel, data.prevTime)
        } else captionLine(ui, data)
        views.setTextViewText(R.id.widget_caption, anchor)
        applyScaledText(views, R.id.widget_caption, 11f, data, data.prefs.customTextColor)
        fillStrip5(ui, views, data, skin)
        views.setViewVisibility(R.id.widget_nearest, if (data.prefs.showNearest && data.nearestLine.isNotEmpty()) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_nearest, data.nearestLine)
        applyScaledText(views, R.id.widget_nearest, 11.5f, data, accent)
    }

    private fun fillD09(appContext: Context, ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) {
        val accent = data.prefs.customAccentColor.takeIf { it != 0 } ?: ui.getColor(skin.accent)
        views.setViewVisibility(R.id.widget_clock, if (data.prefs.showClock) View.VISIBLE else View.GONE)
        applyScaledText(views, R.id.widget_clock, 21f, data, accent)
        views.setTextViewText(R.id.widget_date, data.dateShort)
        applyScaledText(views, R.id.widget_date, 13f, data, data.prefs.customTextColor)
        views.setTextViewText(R.id.button_taqib_next, "${data.taqibPrayerLabel} ⇄")
        applyScaledText(views, R.id.button_taqib_next, 11.5f, data, data.prefs.customTextColor)
        views.setTextViewText(R.id.widget_taqib_meta, data.taqibMeta)
        applyScaledText(views, R.id.widget_taqib_meta, 11f, data, accent)
        views.setTextViewText(R.id.widget_taqib_arabic, data.taqibArabic)
        views.setTextViewText(R.id.widget_taqib_fa, data.taqibFa)
        applyScaledText(views, R.id.widget_taqib_arabic, 13.5f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.widget_taqib_fa, 11.5f, data, data.prefs.customTextColor)

        val count = data.prefs.taqibCount
        val doneSuffix = if (count >= data.taqibTarget) " ✓" else ""
        val cText = "+ ${TimeFormat.number(count, data.locale)} / ${TimeFormat.number(data.taqibTarget, data.locale)}$doneSuffix"
        views.setTextViewText(R.id.button_taqib_count, cText)
        applyScaledText(views, R.id.button_taqib_count, 12.5f, data, data.prefs.customTextColor)

        val activeInk = ui.getColor(R.color.widget_paper_ink)
        val defaultTabInk = data.prefs.customTextColor.takeIf { it != 0 } ?: ui.getColor(skin.ink)
        val tabIds = intArrayOf(
            R.id.button_taqib_tab0, R.id.button_taqib_tab1, R.id.button_taqib_tab2,
            R.id.button_taqib_tab3, R.id.button_taqib_tab4
        )
        WidgetMath.DAILY_FIVE.forEachIndexed { index, prayer ->
            val tabId = tabIds[index]
            val selected = prayer == data.prefs.taqibPrayer
            views.setTextViewText(tabId, ui.getString(labelRes(prayer)))
            views.setInt(
                tabId,
                "setBackgroundResource",
                if (selected) R.drawable.widget_day_today else R.drawable.widget_chip
            )
            applyScaledText(views, tabId, 11f, data, if (selected) activeInk else defaultTabInk)
            val selectIntent = Intents.widgetAction(appContext, Intents.ACTION_WIDGET_TAQIB_SELECT, 0).apply {
                putExtra(Intents.EXTRA_PRAYER, prayer.name)
            }
            views.setOnClickPendingIntent(
                tabId,
                PendingIntent.getBroadcast(
                    appContext, RC_TAQIB_SELECT + index, selectIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        }
        applyScaledText(views, R.id.button_taqib_reset, 12.5f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.button_qibla, 12f, data, data.prefs.customTextColor)
        setAction(appContext, views, R.id.button_taqib_count, RC_TAQIB_INC, Intents.ACTION_WIDGET_TAQIB_INC, 0)
        setAction(appContext, views, R.id.button_taqib_reset, RC_TAQIB_RESET, Intents.ACTION_WIDGET_TAQIB_RESET, 0)
        setAction(appContext, views, R.id.button_taqib_next, RC_TAQIB_NEXT, Intents.ACTION_WIDGET_TAQIB_NEXT, 0)
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
    }

    private fun fillD10(appContext: Context, ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) =
        fillThemedWeekZikr(appContext, ui, views, data, skin.accent, paper = true)

    private fun fillD11(appContext: Context, ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) =
        fillThemedWeekZikr(appContext, ui, views, data, skin.accent)

    private fun fillD12(appContext: Context, ui: Context, views: RemoteViews, data: WidgetData, skin: WidgetSkin) {
        val accent = ui.getColor(skin.accent)
        val accentFinal = data.prefs.customAccentColor.takeIf { it != 0 } ?: accent
        views.setViewVisibility(R.id.widget_clock, if (data.prefs.showClock) View.VISIBLE else View.GONE)
        applyScaledText(views, R.id.widget_clock, 32f, data, accentFinal)
        views.setTextViewText(R.id.widget_date, data.dateShort)
        applyScaledText(views, R.id.widget_date, 15.5f, data, data.prefs.customTextColor)
        views.setViewVisibility(R.id.widget_subdates, if (data.prefs.showSubDates) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_subdates, data.subDates)
        applyScaledText(views, R.id.widget_subdates, 12.5f, data, data.prefs.customTextColor)
        views.setTextViewText(R.id.widget_city, data.city)
        applyScaledText(views, R.id.widget_city, 12f, data, data.prefs.customTextColor)

        val tab = data.prefs.d12Tab
        views.setViewVisibility(R.id.d12_panel_prayers, if (tab == 0) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.d12_panel_calendar, if (tab == 1) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.d12_panel_insights, if (tab == 2) View.VISIBLE else View.GONE)

        val activeInk = ui.getColor(R.color.widget_paper_ink)
        val inactiveInk = data.prefs.customTextColor.takeIf { it != 0 } ?: ui.getColor(R.color.widget_ink_soft)
        val tabIds = intArrayOf(R.id.button_d12_tab0, R.id.button_d12_tab1, R.id.button_d12_tab2)
        val tabLabels = intArrayOf(
            R.string.widget_d12_tab_prayers,
            R.string.widget_d12_tab_week,
            R.string.widget_d12_tab_insights
        )
        tabIds.forEachIndexed { idx, tabId ->
            val selected = idx == tab
            views.setTextViewText(tabId, ui.getString(tabLabels[idx]))
            views.setInt(tabId, "setBackgroundResource", if (selected) R.drawable.widget_day_today else R.drawable.widget_chip)
            applyScaledText(views, tabId, 11.5f, data, if (selected) activeInk else inactiveInk)
            val tabIntent = Intents.widgetAction(appContext, Intents.ACTION_WIDGET_D12_TAB, 0).apply {
                putExtra(Intents.EXTRA_TAB, idx)
            }
            views.setOnClickPendingIntent(
                tabId,
                PendingIntent.getBroadcast(
                    appContext, RC_D12_TAB + idx, tabIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        }

        fillWeekStrip(ui, views, data, labelSp = 11.5f, numSp = 15.5f)
        fillZikrSection(appContext, ui, views, data)
        applyScaledText(views, R.id.widget_zikr_day, 12f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.widget_zikr_text, 15f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.button_zikr_count, 13.5f, data)
        applyScaledText(views, R.id.button_zikr_reset, 14f, data, data.prefs.customTextColor)

        views.setViewVisibility(R.id.widget_ayah, if (data.prefs.showAyah) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_ayah, data.ayahText)
        applyScaledText(views, R.id.widget_ayah, 13f, data, data.prefs.customTextColor)

        views.setViewVisibility(
            R.id.widget_occasions_box,
            if (data.prefs.showOccasions && data.d12OccasionLine.isNotEmpty()) View.VISIBLE else View.GONE
        )
        views.setViewVisibility(
            R.id.widget_occasions,
            if (data.prefs.showOccasions && data.d12OccasionLine.isNotEmpty()) View.VISIBLE else View.GONE
        )
        views.setTextViewText(R.id.widget_occasions, data.d12OccasionLine)
        applyScaledText(views, R.id.widget_occasions, 12.5f, data, data.prefs.customTextColor)

        views.setViewVisibility(R.id.widget_nearest, if (data.prefs.showNearest && data.d12NearestLine.isNotEmpty()) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_nearest, data.d12NearestLine)
        applyScaledText(views, R.id.widget_nearest, 12.5f, data, accentFinal)

        views.setTextViewText(R.id.widget_moon, data.moonText)
        applyScaledText(views, R.id.widget_moon, 11.5f, data, data.prefs.customTextColor)

        views.setViewVisibility(R.id.widget_prayer_box, if (data.prefs.showNextPrayer) View.VISIBLE else View.GONE)
        fillStrip6(ui, views, data, skin)
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        applyScaledText(views, R.id.widget_prayer, 14.5f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.widget_time, 16f, data, accentFinal)

        fillMute(ui, views, data)
        applyScaledText(views, R.id.button_qibla, 13f, data, data.prefs.customTextColor)
        applyScaledText(views, R.id.button_mute, 13f, data)
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
        setAction(appContext, views, R.id.button_mute, RC_MUTE, Intents.ACTION_WIDGET_TOGGLE_MUTE, data.nextEventId, data.nextMuteAt)
    }

    private fun setClick(context: Context, views: RemoteViews, id: Int, requestCode: Int, intent: Intent) {
        views.setOnClickPendingIntent(
            id,
            PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
    }

    private fun setAction(
        context: Context,
        views: RemoteViews,
        id: Int,
        requestCode: Int,
        action: String,
        eventId: Int,
        muteAt: Long = 0L
    ) {
        views.setOnClickPendingIntent(
            id,
            PendingIntent.getBroadcast(
                context,
                requestCode,
                Intents.widgetAction(context, action, eventId, muteAt),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
    }

    private fun labelRes(prayer: Prayer): Int = when (prayer) {
        Prayer.FAJR -> R.string.fajr
        Prayer.SUNRISE -> R.string.sunrise
        Prayer.DHUHR -> R.string.dhuhr
        Prayer.ASR -> R.string.asr
        Prayer.MAGHRIB -> R.string.maghrib
        Prayer.ISHA -> R.string.isha
    }

    private val WEEKDAY_RES = intArrayOf(
        R.string.weekday_1, R.string.weekday_2, R.string.weekday_3, R.string.weekday_4,
        R.string.weekday_5, R.string.weekday_6, R.string.weekday_7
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
}
