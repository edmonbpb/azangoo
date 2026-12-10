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
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.util.TimeFormat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Draws a home-screen widget into a [RemoteViews], applying live user customizations (font scale,
 * text/accent colors, section toggles, and selectable Zikr counter UX models).
 *
 * There is one shell per size, not one per style: the twelve styles differ only in their
 * [WidgetSkin], so this file writes two layouts' worth of ids and nothing else. Anything a shell
 * does not declare cannot be touched here - a RemoteViews write to a missing id is a crash at
 * apply time, not a compile error.
 */
object WidgetRenderer {

    private const val TAG = "WidgetRenderer"

    private const val RC_MAIN = 0x53
    private const val RC_ZIKR_INC = 0x71

    fun layoutFor(provider: WidgetProvider): Int = when (provider) {
        WidgetProvider.SLIM -> R.layout.widget_shell_slim
        WidgetProvider.SQUARE -> R.layout.widget_shell_square
    }

    fun render(context: Context, style: WidgetStyle, provider: WidgetProvider): RemoteViews {
        val appContext = context.applicationContext
        return runCatching {
            val ui = App.effectiveContext(appContext)
            val settings = SettingsStore.get(appContext)
            val schedule = ScheduleRepository.get(appContext)
            val snapshot = data(appContext, ui, settings, schedule)
            val skin = WidgetSkins.forStyle(style)
            RemoteViews(appContext.packageName, layoutFor(provider)).also { views ->
                fill(appContext, ui, views, snapshot, skin, provider)
                setClick(appContext, views, R.id.widget_root, RC_MAIN, Intents.main(ui))
            }
        }.getOrElse {
            Log.w(TAG, "could not render widget style ${style.key} as ${provider.prefKey}; showing the fallback card", it)
            fallback(appContext)
        }
    }

    /**
     * The card that is always drawable: the slim shell in the first skin's colours, the app name
     * where the date goes, and every live line removed. Used when a full render throws, so it must
     * not itself depend on settings or on the schedule.
     */
    fun fallback(context: Context): RemoteViews {
        val appContext = context.applicationContext
        val skin = WidgetSkins.forStyle(WidgetStyle.DEMO_1)
        val ink = appContext.getColor(skin.ink)
        return RemoteViews(appContext.packageName, layoutFor(WidgetProvider.SLIM)).apply {
            setInt(R.id.widget_root, "setBackgroundResource", skin.background)
            setInt(R.id.widget_ribbon, "setBackgroundColor", appContext.getColor(skin.accent))
            setTextViewText(R.id.widget_date, appContext.getString(R.string.app_name))
            setTextColor(R.id.widget_date, ink)
            setViewVisibility(R.id.widget_clock, View.GONE)
            setTextViewText(R.id.widget_caption, "")
            setViewVisibility(R.id.widget_caption, View.GONE)
            setTextViewText(R.id.widget_prayer, "")
            setTextViewText(R.id.widget_time, "")
            setViewVisibility(R.id.widget_prayer_box, View.GONE)
            setViewVisibility(R.id.button_zikr_count, View.GONE)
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
        val taqibCount: Int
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
        val zikrDayLabel: String,
        val zikrText: String,
        val ayahText: String,
        val moonText: String,
        val taqibMeta: String,
        val taqibArabic: String,
        val taqibFa: String,
        val taqibTarget: Int,
        val taqibPrayerLabel: String,
        val prefs: WidgetPrefsSnapshot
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
            taqibCount = WidgetPrefs.taqibCount(appContext)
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
            strip5 = buildEntries(WidgetMath.DAILY_FIVE, cells5ByPrayer),
            strip6 = buildEntries(WidgetMath.FULL_SIX, cells6ByPrayer),
            progress = progress,
            nextMuted = nextMuted,
            nextEventId = next?.let { it.prayer.name.hashCode() } ?: 0,
            nextMuteAt = next?.at?.atZone(zone)?.toInstant()?.toEpochMilli() ?: 0L,
            weekSlots = ReligiousCalendar.shamsiWeek(today, hijriResolver),
            occasionsLine = occasionsLine,
            nearestLine = nearestLine,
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

    /**
     * Hours and minutes left, in the locale's digits. Goes through [TimeFormat.civil] on a midnight
     * anchor so the square's countdown cannot disagree with the clock above it about digit shapes.
     */
    private fun remainingText(duration: Duration, locale: Locale): String {
        val seconds = duration.seconds.coerceIn(0L, 86_399L)
        return TimeFormat.civil(LocalTime.MIDNIGHT.plusSeconds(seconds), false, locale)
    }

    /** Skin first, user override second: a stored 0 means "use the skin", never "black". */
    private fun fill(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData,
        skin: WidgetSkin,
        provider: WidgetProvider
    ) {
        val ink = data.prefs.customTextColor.takeIf { it != 0 } ?: ui.getColor(skin.ink)
        val soft = data.prefs.customTextColor.takeIf { it != 0 } ?: ui.getColor(skin.softInk)
        val accent = data.prefs.customAccentColor.takeIf { it != 0 } ?: ui.getColor(skin.accent)

        views.setInt(R.id.widget_root, "setBackgroundResource", skin.background)
        views.setInt(R.id.widget_ribbon, "setBackgroundColor", accent)
        views.setViewVisibility(R.id.widget_clock, if (data.prefs.showClock) View.VISIBLE else View.GONE)

        when (provider) {
            WidgetProvider.SLIM -> fillSlim(ui, views, data, skin, ink, soft, accent)
            WidgetProvider.SQUARE -> fillSquare(ui, views, data, skin, ink, soft, accent)
        }

        fillZikrPill(appContext, ui, views, data, skin, ink)
    }

    private fun fillSlim(
        ui: Context,
        views: RemoteViews,
        data: WidgetData,
        skin: WidgetSkin,
        ink: Int,
        soft: Int,
        accent: Int
    ) {
        applyScaledText(views, R.id.widget_clock, 16f, data, accent)
        views.setTextViewText(R.id.widget_date, data.dateShort)
        applyScaledText(views, R.id.widget_date, 10.5f, data, ink)

        // The date line is the primary calendar line; the Hijri/Gregorian pair is the optional
        // second one, which is why the sub-date toggle gates the caption and not widget_date.
        val caption = captionText(ui, data, skin)
        views.setTextViewText(R.id.widget_caption, caption)
        views.setViewVisibility(R.id.widget_caption, if (caption.isEmpty()) View.GONE else View.VISIBLE)
        applyScaledText(views, R.id.widget_caption, 9.5f, data, soft)

        views.setViewVisibility(R.id.widget_prayer_box, if (data.prefs.showNextPrayer) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        applyScaledText(views, R.id.widget_prayer, 10f, data, ink)
        applyScaledText(views, R.id.widget_time, 12f, data, accent)
    }

    private fun fillSquare(
        ui: Context,
        views: RemoteViews,
        data: WidgetData,
        skin: WidgetSkin,
        ink: Int,
        soft: Int,
        accent: Int
    ) {
        applyScaledText(views, R.id.widget_clock, 18f, data, accent)
        views.setTextViewText(R.id.widget_date, data.dateShort)
        applyScaledText(views, R.id.widget_date, 10f, data, ink)

        // One secondary slot only, so the countdown wins it and the caption is the fallback.
        val countdown = countdownText(ui, data)
        val line = countdown.ifEmpty { captionText(ui, data, skin).ifEmpty { nearestText(data) } }
        views.setTextViewText(R.id.widget_nearest, line)
        views.setViewVisibility(R.id.widget_nearest, if (line.isEmpty()) View.GONE else View.VISIBLE)
        applyScaledText(views, R.id.widget_nearest, 9f, data, if (countdown.isEmpty()) soft else accent)

        views.setViewVisibility(R.id.widget_prayer_box, if (data.prefs.showNextPrayer) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_prayer, data.nextLabel)
        views.setTextViewText(R.id.widget_time, data.nextTime)
        applyScaledText(views, R.id.widget_prayer, 11f, data, ink)
        applyScaledText(views, R.id.widget_time, 12f, data, accent)
    }

    /** What the skin's second line says, always as resource text or an already-formatted value. */
    private fun captionText(ui: Context, data: WidgetData, skin: WidgetSkin): String = when (skin.captionMode) {
        CaptionMode.SUB_DATES -> if (data.prefs.showSubDates) data.subDates else ""
        CaptionMode.OCCASIONS -> if (data.prefs.showOccasions) data.occasionsLine else ""
        CaptionMode.CITY -> data.city.ifBlank { captionLine(ui, data) }
        CaptionMode.TIMES -> {
            // Fajr and Maghrib are the two ends of the fasting day; strip5 is in daily order.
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

    private fun fillZikrPill(
        appContext: Context,
        ui: Context,
        views: RemoteViews,
        data: WidgetData,
        skin: WidgetSkin,
        ink: Int
    ) {
        // Some skins exist to show the counter, so they keep it even while the toggle is off.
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
        // The circle and the explicit bar are drawn on light fills in every skin, so their ink is
        // fixed; the thumb pad is light too; only the smart pill sits on the skin's own surface.
        val color = when (counter) {
            ZikrCounterStyle.CIRCLE, ZikrCounterStyle.EXPLICIT_BAR -> ui.getColor(R.color.widget_paper_ink)
            ZikrCounterStyle.THUMB_PAD -> ui.getColor(R.color.widget_bg_bottom)
            ZikrCounterStyle.SMART_PILL -> ink
        }

        views.setTextViewText(R.id.button_zikr_count, label)
        views.setInt(R.id.button_zikr_count, "setBackgroundResource", background)
        applyScaledText(views, R.id.button_zikr_count, 9.5f, data, color)
        setAction(appContext, views, R.id.button_zikr_count, RC_ZIKR_INC, Intents.ACTION_WIDGET_ZIKR_INC, 0)
    }

    private fun applyScaledText(views: RemoteViews, id: Int, baseSp: Float, data: WidgetData, colorOverride: Int = 0) {
        views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, baseSp * data.prefs.fontScale)
        if (colorOverride != 0) views.setTextColor(id, colorOverride)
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
