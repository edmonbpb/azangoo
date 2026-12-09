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

    /** The five strip cells, in [WidgetMath]'s order and in the order both layouts draw them. */
    private val STRIP_PRAYERS = listOf(
        Prayer.FAJR, Prayer.SUNRISE, Prayer.DHUHR, Prayer.MAGHRIB, Prayer.ISHA
    )

    private val STRIP_CELL_IDS = intArrayOf(
        R.id.cell_fajr, R.id.cell_sunrise, R.id.cell_dhuhr, R.id.cell_maghrib, R.id.cell_isha
    )

    private val STRIP_LABEL_IDS = intArrayOf(
        R.id.cell_fajr_label, R.id.cell_sunrise_label, R.id.cell_dhuhr_label,
        R.id.cell_maghrib_label, R.id.cell_isha_label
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

    /** One snapshot per repaint; every field below is read at most once from settings or the maths. */
    private class WidgetData(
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
        /** Five (label, time) pairs in [WidgetMath] order; a prayer with no time for the day keeps its label and an empty time. */
        val strip: List<Pair<String, String>>,
        val progress: Int,
        val nextMuted: Boolean,
        /** The next prayer's name hash, or 0 when there is no next prayer; the broadcast buttons carry it. */
        val nextEventId: Int,
        /** The next prayer's own instant, so the mute button silences the one the card is showing. */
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
        // Short line for the cramped headers, full line - with the Hijri date when it is switched on -
        // for the roomier card. Both name the same day, so they can never disagree.
        val dateShort = "$weekday · $jalaliLine"
        val hijri = if (settings.showHijri) hijriLine(ui, today, settings, locale) else null
        val dateFull = if (hijri != null) "$dateShort · $hijri" else dateShort

        // Nothing is calculated against coordinates the user has not given yet: at 0,0 the answer
        // would be a real-looking time for the Gulf of Guinea.
        val enabled = settings.enabledPrayers
        // A repaint asks for today and possibly tomorrow (the rolled-over strip, the following
        // prayer); on a Go device each of those is a full solar solve, so each day is kept once.
        val timesByDay = HashMap<LocalDate, PrayerTimes>()
        fun timesOf(date: LocalDate): PrayerTimes =
            timesByDay.getOrPut(date) { schedule.timesFor(date) }

        val dayTimes = if (configured) timesOf(today) else null
        val next = if (configured) schedule.countdown(now) else null

        val prev = dayTimes?.let { times ->
            Prayer.entries
                .mapNotNull { prayer ->
                    times.timeOf(prayer)?.takeIf { !it.isAfter(now) }?.let { prayer to it }
                }
                .maxByOrNull { it.second }
        }
        val following = next?.let { followingAfter(schedule, timesByDay, it.at, enabled) }

        // After the last prayer the strip rolls to the day the next prayer belongs to, so the card
        // shows tomorrow's times rather than five cells that are all in the past.
        val stripDay = next?.at?.toLocalDate() ?: today
        val stripTimes = if (configured) timesOf(stripDay) else null
        val cells = stripTimes
            ?.let { WidgetMath.strip(it, enabled, next?.prayer, now) }
            .orEmpty()
        val cellByPrayer = cells.associateBy { it.prayer }
        val strip = STRIP_PRAYERS.map { prayer ->
            val at = cellByPrayer[prayer]?.at
            ui.getString(labelRes(prayer)) to
                (at?.let { TimeFormat.civil(it, hour12, locale) } ?: "")
        }

        val progress = WidgetMath.percent(prev?.second, next?.at, now)
        val mutedAt = settings.mutedPrayerEpochMillis
        val nextMuted = next != null && mutedAt != 0L &&
            mutedAt == next.at.atZone(zone).toInstant().toEpochMilli()

        val nextLabel = when {
            !configured -> ui.getString(R.string.none)
            next != null -> ui.getString(labelRes(next.prayer))
            // Every prayer switched off leaves no next event at all, which is not an empty slot.
            else -> ui.getString(R.string.all_prayers_disabled)
        }

        return WidgetData(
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
            // Month then year in this one line: the day sits in the big badge above it.
            monthYear = "${PersianCalendarText.monthName(monthNames, jalali.month)} $yearText",
            strip = strip,
            progress = progress,
            nextMuted = nextMuted,
            nextEventId = next?.let { it.prayer.name.hashCode() } ?: 0,
            nextMuteAt = next?.at?.atZone(zone)?.toInstant()?.toEpochMilli() ?: 0L
        )
    }

    /**
     * The next enabled prayer strictly after [after], looking one day ahead; null when there is none.
     *
     * Reads each day through [cache], which is the same map the strip filled, so a day solved for one
     * line is never solved again for the other. Each solve is a full solar calculation, and this runs
     * inside the launcher's repaint path.
     */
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

    /** The Hijri line, from the calibrated table when it is present and the arithmetic otherwise. */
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

    /** The line under the prayer: where the position came from, or why there is no time yet. */
    private fun captionLine(ui: Context, data: WidgetData): String = when {
        !data.configured ->
            "${ui.getString(R.string.not_set)} · ${ui.getString(R.string.widget_pin_hint)}"
        data.allDisabled -> ui.getString(R.string.all_prayers_disabled)
        data.nextTomorrow -> "${data.city} · ${ui.getString(R.string.next_day_tomorrow)}"
        else -> data.city
    }

    private fun muteLabel(ui: Context, data: WidgetData): String =
        if (data.nextMuted) ui.getString(R.string.widget_muted_once)
        else ui.getString(R.string.widget_mute_once)

    /**
     * Hides the mute chip when there is no upcoming adhan to silence, and otherwise writes the
     * current state of that one adhan onto it.
     */
    private fun fillMute(ui: Context, views: RemoteViews, data: WidgetData) {
        // An empty time is the one signal for "there is no next prayer" (unconfigured, or every
        // prayer switched off), and there is nothing for a mute chip to silence then.
        if (data.nextTime.isEmpty()) {
            views.setViewVisibility(R.id.button_mute, View.GONE)
        } else {
            views.setViewVisibility(R.id.button_mute, View.VISIBLE)
            views.setTextViewText(R.id.button_mute, muteLabel(ui, data))
        }
    }

    /** The next-prayer marker under the prayer name; hidden when the prayer is still today. */
    private fun fillTomorrow(ui: Context, views: RemoteViews, data: WidgetData) {
        if (data.nextTomorrow) {
            views.setViewVisibility(R.id.widget_next_day, View.VISIBLE)
            views.setTextViewText(R.id.widget_next_day, ui.getString(R.string.next_day_tomorrow))
        } else {
            views.setViewVisibility(R.id.widget_next_day, View.GONE)
        }
    }

    /** "Next: Fajr · 04:29", or an empty hidden line when no following prayer could be found. */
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

    /** Writes the five strip cells: name above time, in the order both strip layouts declare them. */
    private fun fillStrip(views: RemoteViews, data: WidgetData) {
        data.strip.forEachIndexed { index, (label, time) ->
            if (index >= STRIP_CELL_IDS.size) return@forEachIndexed
            views.setTextViewText(STRIP_LABEL_IDS[index], label)
            views.setTextViewText(STRIP_CELL_IDS[index], time)
        }
    }

    private fun fillProgress(ui: Context, views: RemoteViews, data: WidgetData) {
        views.setProgressBar(R.id.widget_progress, 100, data.progress, false)
        // With no upcoming time there is nothing to count towards, so the line names that instead of
        // trailing off after "until".
        val until = data.nextTime.ifEmpty { ui.getString(R.string.not_set) }
        views.setTextViewText(
            R.id.widget_progress_text,
            ui.getString(R.string.widget_progress, data.progress, until)
        )
    }

    /** The intent to open a screen; constant request code keeps one PendingIntent per button. */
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

    /** A button that must not open a screen: an explicit broadcast to our own receiver. */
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

    /**
     * `R.string.weekday_1` ... `weekday_7`, Saturday first - the order
     * [PersianCalendarText.weekdayIndex] answers in.
     */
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

    /** d01: date, city, "next prayer" kicker, the prayer with its time, a status line, two chips. */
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
        // The status line only ever reports the one thing it can know without asking the network:
        // whether this adhan has been silenced. Otherwise it is empty, and hidden rather than
        // guessed at - an offline flag would need a connectivity check this renderer must not make.
        if (data.nextMuted) {
            views.setViewVisibility(R.id.widget_status, View.VISIBLE)
            views.setTextViewText(R.id.widget_status, ui.getString(R.string.widget_muted_once))
        } else {
            views.setTextViewText(R.id.widget_status, "")
            views.setViewVisibility(R.id.widget_status, View.GONE)
        }
        fillMute(ui, views, data)
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
        setAction(
            appContext, views, R.id.button_mute, RC_MUTE,
            Intents.ACTION_WIDGET_TOGGLE_MUTE, data.nextEventId, data.nextMuteAt
        )
    }

    /** d02: header with the next prayer, tomorrow marker, qibla chip, then the five-cell strip. */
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
        fillStrip(views, data)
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

    /** d04: the 2x2 square - kicker, prayer, time, caption. No buttons, so no context is needed. */
    private fun fillD04(
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_kicker, ui.getString(R.string.widget_next))
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        views.setTextViewText(R.id.widget_caption, captionLine(ui, data))
    }

    /** d05: high contrast - prayer, time, date, mute chip. The date line is full width, so the
     *  Hijri date rides along with the Jalali one instead of being cut to a short header. */
    private fun fillD05(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        views.setTextViewText(R.id.widget_date, data.dateFull)
        fillMute(ui, views, data)
        setAction(
            appContext, views, R.id.button_mute, RC_MUTE,
            Intents.ACTION_WIDGET_TOGGLE_MUTE, data.nextEventId, data.nextMuteAt
        )
    }

    /** d06: glass - prayer, time, caption, the countdown bar and its percentage line. */
    private fun fillD06(
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        views.setTextViewText(R.id.widget_caption, captionLine(ui, data))
        fillProgress(ui, views, data)
    }

    /** d07: calendar badge on the start edge, prayer and the following one on the end edge. */
    private fun fillD07(
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_weekday, data.weekday)
        views.setTextViewText(R.id.widget_day_number, data.dayNumber)
        views.setTextViewText(R.id.widget_month_year, data.monthYear)
        if (data.hijri == null) {
            views.setTextViewText(R.id.widget_hijri, "")
            views.setViewVisibility(R.id.widget_hijri, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_hijri, View.VISIBLE)
            views.setTextViewText(R.id.widget_hijri, data.hijri)
        }
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        fillFollowing(ui, views, data)
    }

    /**
     * The chip captions that never change - Qibla, Prayer log, Refresh, Adhan test.
     *
     * The layout files carry them as `@string/` references, and a widget layout is inflated in the
     * launcher's process, so those references resolve against the launcher's language, not the one
     * picked inside the app. Writing them through [ui] here is what keeps a Persian widget from
     * showing English chips. Only the ids the style actually declares are touched, because a
     * RemoteViews action on an id its layout lacks fails at apply time.
     */
    private fun fillCaptions(ui: Context, views: RemoteViews, style: WidgetStyle) {
        when (style) {
            WidgetStyle.DEMO_1, WidgetStyle.DEMO_2, WidgetStyle.DEMO_3, WidgetStyle.DEMO_10 ->
                views.setTextViewText(R.id.button_qibla, ui.getString(R.string.widget_qibla))
            WidgetStyle.DEMO_8 ->
                views.setTextViewText(R.id.button_refresh, ui.getString(R.string.widget_refresh))
            WidgetStyle.DEMO_9 -> {
                views.setTextViewText(R.id.button_qibla, ui.getString(R.string.widget_qibla))
                views.setTextViewText(R.id.button_test, ui.getString(R.string.widget_test_adhan))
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

    /** d08: timeline - previous time, countdown bar, next time, percentage, refresh chip. */
    private fun fillD08(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        views.setTextViewText(R.id.widget_caption, captionLine(ui, data))
        views.setTextViewText(R.id.widget_prev_time, data.prevTime.orEmpty())
        fillProgress(ui, views, data)
        setAction(
            appContext, views, R.id.button_refresh, RC_REFRESH,
            Intents.ACTION_WIDGET_REFRESH, data.nextEventId
        )
    }

    /** d09: the button panel - prayer and time over qibla, mute, test and log chips. */
    private fun fillD09(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        fillMute(ui, views, data)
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

    /** d10: paper - date, city, kicker, prayer, time, following prayer, qibla chip. */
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
        fillFollowing(ui, views, data)
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
    }

    /** d11: the compact dual card - the earlier prayer on one side, the next one on the other. */
    private fun fillD11(
        ui: Context,
        views: RemoteViews,
        data: WidgetData
    ) {
        views.setTextViewText(R.id.widget_date, data.dateShort)
        views.setTextViewText(R.id.widget_city, data.city)
        // Before there is any earlier prayer (a fresh day, or no coordinates yet) the cell keeps a
        // label but no time, which reads as "nothing earlier" instead of a time from the wrong day.
        views.setTextViewText(
            R.id.widget_prev_label,
            data.prevLabel ?: ui.getString(R.string.widget_previous)
        )
        views.setTextViewText(R.id.widget_prev_time, data.prevTime.orEmpty())
        views.setTextViewText(
            R.id.widget_next_label,
            // No next prayer at all (never set up, or every prayer switched off) has no cell of its
            // own here, so the reason takes the header of the cell that would have held the time.
            if (data.configured && !data.allDisabled) ui.getString(R.string.widget_next)
            else data.nextLabel
        )
        views.setTextViewText(R.id.widget_next_time, data.nextTime)
    }

    /** d12: the full 4x3 - header, the five-cell strip, and qibla, mute and log chips. */
    private fun fillD12(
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
        fillStrip(views, data)
        fillMute(ui, views, data)
        setClick(appContext, views, R.id.button_qibla, RC_QIBLA, Intents.qibla(ui))
        setClick(appContext, views, R.id.button_log, RC_LOG, Intents.prayerLog(ui))
        setAction(
            appContext, views, R.id.button_mute, RC_MUTE,
            Intents.ACTION_WIDGET_TOGGLE_MUTE, data.nextEventId, data.nextMuteAt
        )
    }
}
