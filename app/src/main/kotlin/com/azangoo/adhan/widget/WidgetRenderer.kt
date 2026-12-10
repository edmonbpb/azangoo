package com.azangoo.adhan.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AdhanService
import com.azangoo.adhan.core.HijriDate
import com.azangoo.adhan.core.HijriText
import com.azangoo.adhan.core.JalaliDate
import com.azangoo.adhan.core.PersianCalendarText
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.core.PrayerTimes
import com.azangoo.adhan.data.HijriCalendarStore
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.util.TimeFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/**
 * Draws one widget style into a [RemoteViews].
 *
 * Everything here runs inside the launcher's process, so an exception would take the host down
 * with it: [render] is wrapped and a failure ships [fallback] instead. One [WidgetData] snapshot is
 * built per call, and each style fills only the ids its own layout declares - a missing id is a
 * compile-time absence here, not something a catch block hides.
 */
object WidgetRenderer {

    private const val TAG = "WidgetRenderer"

    /** Activity-backed buttons; constant request codes so every repaint reuses one PendingIntent. */
    private const val RC_QIBLA = 0x51
    private const val RC_LOG = 0x52
    private const val RC_MAIN = 0x53

    /** Broadcast buttons, all landing on [WidgetActionReceiver]. */
    private const val RC_MUTE = 0x61
    private const val RC_TEST = 0x62
    private const val RC_REFRESH = 0x63

    /** Five daily prayers shown in d02's single-row strip. */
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

    /** Six daily slots shown in d12's 3x2 grid. */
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

    fun styleLayout(style: WidgetStyle): Int = when (style) {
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

    /** Never throws: a style that fails to draw shows the plain card rather than crashing the launcher. */
    fun render(context: Context, style: WidgetStyle): RemoteViews {
        val appContext = context.applicationContext
        return runCatching {
            val ui = App.effectiveContext(appContext)
            val settings = SettingsStore.get(appContext)
            val schedule = ScheduleRepository.get(appContext)
            val snapshot = data(ui, settings, schedule)
            val views = RemoteViews(appContext.packageName, styleLayout(style))
            when (style) {
                WidgetStyle.DEMO_1 -> fillD01(appContext, ui, views, snapshot)
                WidgetStyle.DEMO_2 -> fillD02(appContext, ui, views, snapshot)
                WidgetStyle.DEMO_3 -> fillD03(appContext, ui, views, snapshot)
                WidgetStyle.DEMO_4 -> fillD04(ui, views, snapshot)
                WidgetStyle.DEMO_5 -> fillD05(appContext, ui, views, snapshot)
                WidgetStyle.DEMO_6 -> fillD06(ui, views, snapshot)
                WidgetStyle.DEMO_7 -> fillD07(ui, views, snapshot)
                WidgetStyle.DEMO_8 -> fillD08(appContext, ui, views, snapshot)
                WidgetStyle.DEMO_9 -> fillD09(appContext, ui, views, snapshot)
                WidgetStyle.DEMO_10 -> fillD10(appContext, ui, views, snapshot)
                WidgetStyle.DEMO_11 -> fillD11(ui, views, snapshot)
                WidgetStyle.DEMO_12 -> fillD12(appContext, ui, views, snapshot)
            }
            fillCaptions(ui, views, style)
            setClick(appContext, views, R.id.widget_root, RC_MAIN, Intents.main(ui))
            views
        }.getOrElse {
            Log.w(TAG, "could not render widget style ${style.key}; showing the fallback card", it)
            fallback(appContext)
        }
    }

    /** The plain card every failure lands on: the app name and nothing that could be wrong. */
    fun fallback(context: Context): RemoteViews {
        val appContext = context.applicationContext
        return RemoteViews(appContext.packageName, R.layout.widget_next_prayer).apply {
            setTextViewText(R.id.widget_date, appContext.getString(R.string.app_name))
            setTextViewText(R.id.widget_prayer, "")
            setTextViewText(R.id.widget_time, "")
            setTextViewText(R.id.widget_caption, "")
        }
    }

    private class StripEntry(
        val label: String,
        val time: String,
        val compactTime: String,
        val state: SlotState
    )

    /** One snapshot per repaint; every field below is read at most once from settings or the maths. */
    private class WidgetData(
        val locale: Locale,
        val dateFull: String,
        val dateShort: String,
        val city: String,
        val hijri: String?,
        val configured: Boolean,
        val allDisabled: Boolean,
        val nextLabel: String,
        val nextTime: String,
        val nextTomorrow: Boolean,
        val prevLabel: String?,
        val prevTime: String?,
        val followingLabel: String?,
        val followingTime: String?,
        val weekday: String,
        val dayNumber: String,
        val monthYear: String,
        val strip5: List<StripEntry>,
        val strip6: List<StripEntry>,
        val progress: Int,
        val nextMuted: Boolean,
        val nextEventId: Int,
        val nextMuteAt: Long
    )

    private fun data(
        ui: Context,
        settings: SettingsStore,
        schedule: ScheduleRepository
    ): WidgetData {
        val locale = App.locale()
        val zone = schedule.zone()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val hour12 = !settings.display24Hour
        val configured = settings.onboardingDone && settings.hasCoordinates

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
        val weekday = ui.getString(WEEKDAY_RES[PersianCalendarText.weekdayIndex(today.dayOfWeek)])
        val dateShort = "$weekday · $jalaliLine"
        val hijri = if (settings.showHijri) hijriLine(ui, today, settings, locale) else null
        val dateFull = if (hijri != null) "$dateShort · $hijri" else dateShort

        val enabled = settings.enabledPrayers
        val timesByDay = HashMap<LocalDate, PrayerTimes>()
        fun timesOf(date: LocalDate): PrayerTimes =
            timesByDay.getOrPut(date) { schedule.timesFor(date) }

        val dayTimes = if (configured) timesOf(today) else null
        val next = if (configured) schedule.countdown(now) else null

        // Look back to yesterday when between midnight and Fajr so progress and previous-prayer
        // anchors use yesterday's Isha instead of showing 0% / empty.
        val prev = if (configured) {
            dayTimes?.let { prevIn(it, now) } ?: prevIn(timesOf(today.minusDays(1)), now)
        } else null

        val following = next?.let { followingAfter(schedule, timesByDay, it.at, enabled) }

        val stripDay = next?.at?.toLocalDate() ?: today
        val stripTimes = if (configured) timesOf(stripDay) else null
        val cells5ByPrayer = stripTimes
            ?.let { WidgetMath.strip(it, enabled, next?.prayer, now) }
            .orEmpty()
            .associateBy { it.prayer }
        val cells6ByPrayer = stripTimes
            ?.let { WidgetMath.fullStrip(it, enabled, next?.prayer, now) }
            .orEmpty()
            .associateBy { it.prayer }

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
        val nextMuted = next != null && mutedAt != 0L &&
            mutedAt == next.at.atZone(zone).toInstant().toEpochMilli()

        val nextLabel = when {
            !configured -> ui.getString(R.string.none)
            next != null -> ui.getString(labelRes(next.prayer))
            else -> ui.getString(R.string.all_prayers_disabled)
        }

        return WidgetData(
            locale = locale,
            dateFull = dateFull,
            dateShort = dateShort,
            city = schedule.positionLabel(ui),
            hijri = hijri,
            configured = configured,
            allDisabled = configured && next == null,
            nextLabel = nextLabel,
            nextTime = next?.let { TimeFormat.civil(it.at, hour12, locale) } ?: "",
            nextTomorrow = WidgetMath.isTomorrow(next?.at, today),
            prevLabel = prev?.let { ui.getString(labelRes(it.first)) },
            prevTime = prev?.let { TimeFormat.civil(it.second, hour12, locale) },
            followingLabel = following?.let { ui.getString(labelRes(it.first)) },
            followingTime = following?.let { TimeFormat.civil(it.second, hour12, locale) },
            weekday = weekday,
            dayNumber = dayText,
            monthYear = "${PersianCalendarText.monthName(monthNames, jalali.month)} $yearText",
            strip5 = buildEntries(STRIP5_PRAYERS, cells5ByPrayer),
            strip6 = buildEntries(STRIP6_PRAYERS, cells6ByPrayer),
            progress = progress,
            nextMuted = nextMuted,
            nextEventId = next?.let { it.prayer.name.hashCode() } ?: 0,
            nextMuteAt = next?.at?.atZone(zone)?.toInstant()?.toEpochMilli() ?: 0L
        )
    }

    private fun prevIn(times: PrayerTimes, now: LocalDateTime): Pair<Prayer, LocalDateTime>? =
        Prayer.entries
            .mapNotNull { prayer ->
                times.timeOf(prayer)?.takeIf { !it.isAfter(now) }?.let { prayer to it }
            }
            .maxByOrNull { it.second }

    private fun followingAfter(
        schedule: ScheduleRepository,
        cache: MutableMap<LocalDate, PrayerTimes>,
        after: LocalDateTime,
        enabled: Set<Prayer>
    ): Pair<Prayer, LocalDateTime>? {
        for (offset in 0L..1L) {
            val day = after.toLocalDate().plusDays(offset)
            val times = cache.getOrPut(day) { schedule.timesFor(day) }
            for (prayer in Prayer.alarmOrder) {
                if (prayer !in enabled) continue
                val at = times.timeOf(prayer) ?: continue
                if (at.isAfter(after)) return prayer to at
            }
        }
        return null
    }

    private fun hijriLine(
        ui: Context,
        today: LocalDate,
        settings: SettingsStore,
        locale: Locale
    ): String {
        val hijriDate = HijriCalendarStore.get(ui)?.hijriOf(today)
            ?: HijriDate.of(today, settings.hijriOffsetDays)
        return HijriText.format(
            date = hijriDate,
            monthNames = HIJRI_MONTH_RES.map { ui.getString(it) },
            pattern = ui.getString(R.string.hijri_with_year),
            dayText = TimeFormat.number(hijriDate.day, locale),
            yearText = TimeFormat.number(hijriDate.year, locale)
        )
    }

    private fun captionLine(ui: Context, data: WidgetData): String = when {
        !data.configured ->
            "${ui.getString(R.string.not_set)} · ${ui.getString(R.string.widget_pin_hint)}"
        data.allDisabled -> ui.getString(R.string.all_prayers_disabled)
        data.nextTomorrow -> "${data.city} · ${ui.getString(R.string.next_day_tomorrow)}"
        else -> data.city
    }

    /**
     * Fills the mute toggle button using concise action labels (`shortLabel = true`) on cramped
     * chips or full labels on dedicated full-width buttons, and highlights the active muted chip.
     */
    private fun fillMute(
        ui: Context,
        views: RemoteViews,
        data: WidgetData,
        shortLabel: Boolean = true,
        highContrast: Boolean = false
    ) {
        if (data.nextTime.isEmpty()) {
            views.setViewVisibility(R.id.button_mute, View.GONE)
            return
        }
        views.setViewVisibility(R.id.button_mute, View.VISIBLE)
        val label = when {
            data.nextMuted && shortLabel -> ui.getString(R.string.widget_unmute_short)
            !data.nextMuted && shortLabel -> ui.getString(R.string.widget_mute_short)
            data.nextMuted -> ui.getString(R.string.widget_muted_once)
            else -> ui.getString(R.string.widget_mute_once)
        }
        views.setTextViewText(R.id.button_mute, label)
        val bgRes = when {
            highContrast -> R.drawable.widget_chip_contrast
            data.nextMuted -> R.drawable.widget_chip_active
            else -> R.drawable.widget_chip
        }
        views.setInt(R.id.button_mute, "setBackgroundResource", bgRes)
        val textColor = when {
            highContrast && data.nextMuted -> ui.getColor(R.color.widget_hc_accent)
            highContrast -> ui.getColor(R.color.widget_hc_ink)
            data.nextMuted -> ui.getColor(R.color.widget_accent)
            else -> ui.getColor(R.color.widget_ink)
        }
        views.setTextColor(R.id.button_mute, textColor)
    }

    private fun fillTomorrow(ui: Context, views: RemoteViews, data: WidgetData) {
        if (data.nextTomorrow) {
            views.setViewVisibility(R.id.widget_next_day, View.VISIBLE)
            views.setTextViewText(R.id.widget_next_day, ui.getString(R.string.next_day_tomorrow))
        } else {
            views.setViewVisibility(R.id.widget_next_day, View.GONE)
        }
    }

    private fun fillFollowing(ui: Context, views: RemoteViews, data: WidgetData) {
        val label = data.followingLabel
        val time = data.followingTime
        if (label == null || time == null) {
            views.setTextViewText(R.id.widget_following, "")
            views.setViewVisibility(R.id.widget_following, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_following, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_following,
                ui.getString(R.string.widget_following, label, time)
            )
        }
    }

    /** Populates the 5-column strip (d02) with compact 12h times and highlights the NEXT cell. */
    private fun fillStrip5(ui: Context, views: RemoteViews, data: WidgetData) {
        val ink = ui.getColor(R.color.widget_ink)
        val soft = ui.getColor(R.color.widget_ink_soft)
        val accent = ui.getColor(R.color.widget_accent)
        data.strip5.forEachIndexed { index, entry ->
            if (index >= STRIP5_CELL_IDS.size) return@forEachIndexed
            views.setTextViewText(STRIP5_LABEL_IDS[index], entry.label)
            views.setTextViewText(STRIP5_CELL_IDS[index], entry.compactTime)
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

    /** Populates the 6-cell 3x2 grid (d12) with full times and highlights the NEXT cell. */
    private fun fillStrip6(ui: Context, views: RemoteViews, data: WidgetData) {
        val ink = ui.getColor(R.color.widget_ink)
        val soft = ui.getColor(R.color.widget_ink_soft)
        val accent = ui.getColor(R.color.widget_accent)
        data.strip6.forEachIndexed { index, entry ->
            if (index >= STRIP6_CELL_IDS.size) return@forEachIndexed
            views.setTextViewText(STRIP6_LABEL_IDS[index], entry.label)
            views.setTextViewText(STRIP6_CELL_IDS[index], entry.time)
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

    private fun fillProgress(ui: Context, views: RemoteViews, data: WidgetData) {
        views.setProgressBar(R.id.widget_progress, 100, data.progress, false)
        val pctUnit = if (TimeFormat.usesArabicIndicDigits(data.locale)) "٪" else "%"
        val pctText = TimeFormat.number(data.progress, data.locale) + pctUnit
        val target = if (data.nextTime.isEmpty()) ui.getString(R.string.not_set) else data.nextLabel
        views.setTextViewText(
            R.id.widget_progress_text,
            ui.getString(R.string.widget_progress, pctText, target)
        )
    }

    private fun setClick(
        context: Context,
        views: RemoteViews,
        id: Int,
        requestCode: Int,
        intent: Intent
    ) {
        views.setOnClickPendingIntent(
            id,
            PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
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

    // ---- one filler per style, each touching only the ids its own layout declares -----------------

    /** d01: date, city, kicker + tomorrow badge, prayer, sound status, time box, qibla + mute. */
    private fun fillD01(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_date, data.dateShort)
        views.setTextViewText(R.id.widget_city, data.city)
        views.setTextViewText(R.id.widget_kicker, ui.getString(R.string.widget_next))
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        fillTomorrow(ui, views, data)
        when {
            data.nextTime.isEmpty() -> {
                views.setViewVisibility(R.id.widget_status, View.VISIBLE)
                views.setTextViewText(R.id.widget_status, captionLine(ui, data))
                views.setTextColor(R.id.widget_status, ui.getColor(R.color.widget_ink_soft))
            }
            data.nextMuted -> {
                views.setViewVisibility(R.id.widget_status, View.VISIBLE)
                views.setTextViewText(R.id.widget_status, ui.getString(R.string.widget_muted_once))
                views.setTextColor(R.id.widget_status, ui.getColor(R.color.widget_accent))
            }
            else -> {
                views.setViewVisibility(R.id.widget_status, View.VISIBLE)
                views.setTextViewText(R.id.widget_status, ui.getString(R.string.widget_sound_active))
                views.setTextColor(R.id.widget_status, ui.getColor(R.color.widget_ink_soft))
            }
        }
        fillMute(ui, views, data, shortLabel = true)
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
        setAction(
            appContext, views, R.id.button_mute, RC_MUTE,
            Intents.ACTION_WIDGET_TOGGLE_MUTE, data.nextEventId, data.nextMuteAt
        )
    }

    /** d02: header with next prayer, tomorrow pill, qibla chip, then the 5-prayer strip. */
    private fun fillD02(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_date, data.dateShort)
        views.setTextViewText(R.id.widget_city, data.city)
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        fillTomorrow(ui, views, data)
        fillStrip5(ui, views, data)
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
    }

    /** d03: a 4x1 bar - prayer, time, one caption, qibla chip. */
    private fun fillD03(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        views.setTextViewText(R.id.widget_caption, captionLine(ui, data))
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
    }

    /** d04: the 2x2 square - date, kicker, tomorrow pill, prayer, inset time, caption. */
    private fun fillD04(
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_date, data.dateShort)
        views.setTextViewText(R.id.widget_kicker, ui.getString(R.string.widget_next))
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        views.setTextViewText(R.id.widget_caption, data.city)
        fillTomorrow(ui, views, data)
    }

    /** d05: high contrast - prayer + tomorrow pill, time, date, city, high-contrast mute chip. */
    private fun fillD05(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        views.setTextViewText(R.id.widget_date, data.dateFull)
        views.setTextViewText(R.id.widget_city, data.city)
        fillTomorrow(ui, views, data)
        if (data.nextTime.isEmpty()) {
            views.setViewVisibility(R.id.widget_status, View.VISIBLE)
            views.setTextViewText(R.id.widget_status, captionLine(ui, data))
        } else {
            views.setTextViewText(R.id.widget_status, "")
            views.setViewVisibility(R.id.widget_status, View.GONE)
        }
        fillMute(ui, views, data, shortLabel = false, highContrast = true)
        setAction(
            appContext, views, R.id.button_mute, RC_MUTE,
            Intents.ACTION_WIDGET_TOGGLE_MUTE, data.nextEventId, data.nextMuteAt
        )
    }

    /** d06: glass - date, city, prayer + tomorrow pill, time, horizontal progress bar & prev anchor. */
    private fun fillD06(
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_date, data.dateShort)
        views.setTextViewText(R.id.widget_city, data.city)
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        fillTomorrow(ui, views, data)
        fillProgress(ui, views, data)
        val anchor = if (data.prevLabel != null && data.prevTime != null) {
            ui.getString(R.string.widget_progress_from, data.prevLabel, data.prevTime)
        } else {
            captionLine(ui, data)
        }
        views.setTextViewText(R.id.widget_caption, anchor)
    }

    /** d07: calendar badge on start edge, city + hijri + prayer + tomorrow pill + following on end. */
    private fun fillD07(
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_weekday, data.weekday)
        views.setTextViewText(R.id.widget_day_number, data.dayNumber)
        views.setTextViewText(R.id.widget_month_year, data.monthYear)
        views.setTextViewText(
            R.id.widget_city,
            if (data.configured) data.city else captionLine(ui, data)
        )
        if (data.hijri == null) {
            views.setTextViewText(R.id.widget_hijri, "")
            views.setViewVisibility(R.id.widget_hijri, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_hijri, View.VISIBLE)
            views.setTextViewText(R.id.widget_hijri, data.hijri)
        }
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        fillTomorrow(ui, views, data)
        fillFollowing(ui, views, data)
    }

    private fun fillCaptions(ui: Context, views: RemoteViews, style: WidgetStyle) {
        when (style) {
            WidgetStyle.DEMO_1, WidgetStyle.DEMO_2, WidgetStyle.DEMO_3, WidgetStyle.DEMO_10 ->
                views.setTextViewText(R.id.button_qibla, ui.getString(R.string.widget_qibla))
            WidgetStyle.DEMO_8 ->
                views.setTextViewText(R.id.button_refresh, ui.getString(R.string.widget_refresh))
            WidgetStyle.DEMO_9 -> {
                views.setTextViewText(R.id.button_qibla, ui.getString(R.string.widget_qibla))
                views.setTextViewText(R.id.button_log, ui.getString(R.string.widget_prayer_log))
            }
            WidgetStyle.DEMO_12 -> {
                views.setTextViewText(R.id.button_qibla, ui.getString(R.string.widget_qibla))
                views.setTextViewText(R.id.button_log, ui.getString(R.string.widget_prayer_log))
            }
            WidgetStyle.DEMO_4, WidgetStyle.DEMO_5, WidgetStyle.DEMO_6, WidgetStyle.DEMO_7,
            WidgetStyle.DEMO_11 -> Unit
        }
    }

    /** d08: timeline - previous prayer label + time, horizontal countdown bar, next time, refresh. */
    private fun fillD08(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        views.setTextViewText(R.id.widget_caption, "${data.dateShort} · ${captionLine(ui, data)}")
        views.setTextViewText(
            R.id.widget_prev_label,
            data.prevLabel ?: ui.getString(R.string.widget_previous)
        )
        views.setTextViewText(R.id.widget_prev_time, data.prevTime ?: "—")
        fillTomorrow(ui, views, data)
        fillProgress(ui, views, data)
        setAction(
            appContext, views, R.id.button_refresh, RC_REFRESH,
            Intents.ACTION_WIDGET_REFRESH, data.nextEventId
        )
    }

    /** d09: button panel - prayer + tomorrow + city + time over qibla, mute, test/stop, log. */
    private fun fillD09(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_city, data.city)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        fillTomorrow(ui, views, data)
        fillMute(ui, views, data, shortLabel = true)
        val testLabel = if (AdhanService.Playing.active) {
            ui.getString(R.string.widget_stop_test)
        } else {
            ui.getString(R.string.widget_test_adhan)
        }
        views.setTextViewText(R.id.button_test, testLabel)
        views.setInt(
            R.id.button_test,
            "setBackgroundResource",
            if (AdhanService.Playing.active) R.drawable.widget_chip_active else R.drawable.widget_chip
        )
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
        setClick(appContext, views, R.id.button_log, RC_LOG, Intents.prayerLog(ui))
        setAction(
            appContext, views, R.id.button_mute, RC_MUTE,
            Intents.ACTION_WIDGET_TOGGLE_MUTE, data.nextEventId, data.nextMuteAt
        )
        setAction(
            appContext, views, R.id.button_test, RC_TEST,
            Intents.ACTION_WIDGET_TEST_ADHAN, data.nextEventId
        )
    }

    /** d10: paper - date, city, kicker + tomorrow pill, prayer, time, following prayer, paper chip. */
    private fun fillD10(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_date, data.dateShort)
        views.setTextViewText(R.id.widget_city, data.city)
        views.setTextViewText(R.id.widget_kicker, ui.getString(R.string.widget_next))
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        fillTomorrow(ui, views, data)
        fillFollowing(ui, views, data)
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
    }

    /** d11: dual card - earlier prayer name + time vs next prayer's actual name + time. */
    private fun fillD11(
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_date, data.dateShort)
        views.setTextViewText(R.id.widget_city, data.city)
        views.setTextViewText(R.id.widget_prev_kicker, ui.getString(R.string.widget_previous))
        views.setTextViewText(
            R.id.widget_prev_label,
            data.prevLabel ?: ui.getString(R.string.widget_previous)
        )
        views.setTextViewText(R.id.widget_prev_time, data.prevTime ?: "—")
        views.setTextViewText(R.id.widget_kicker, ui.getString(R.string.widget_next))
        fillTomorrow(ui, views, data)
        views.setTextViewText(R.id.widget_next_label, data.nextLabel)
        views.setTextViewText(R.id.widget_next_time, data.nextTime)
    }

    /** d12: full 4x3 - header + 3x2 six-slot grid + balanced qibla, mute and log chips. */
    private fun fillD12(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_date, data.dateShort)
        views.setTextViewText(R.id.widget_city, data.city)
        views.setTextViewText(R.id.widget_kicker, ui.getString(R.string.widget_next))
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        fillTomorrow(ui, views, data)
        fillStrip6(ui, views, data)
        fillMute(ui, views, data, shortLabel = true)
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
        setClick(appContext, views, R.id.button_log, RC_LOG, Intents.prayerLog(ui))
        setAction(
            appContext, views, R.id.button_mute, RC_MUTE,
            Intents.ACTION_WIDGET_TOGGLE_MUTE, data.nextEventId, data.nextMuteAt
        )
    }
}
