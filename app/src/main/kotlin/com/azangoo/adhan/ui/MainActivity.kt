package com.azangoo.adhan.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.R as AppCompatR
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.core.CalculationMethod
import com.azangoo.adhan.core.ClockCheck
import com.azangoo.adhan.core.ClockLabels
import com.azangoo.adhan.core.ClockNotice
import com.azangoo.adhan.core.HijriCalendar
import com.azangoo.adhan.core.HijriDate
import com.azangoo.adhan.core.HijriText
import com.azangoo.adhan.core.JalaliDate
import com.azangoo.adhan.data.CalendarEvents
import com.azangoo.adhan.core.PersianCalendarText
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.core.PrayerTimes
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.HijriCalendarStore
import com.azangoo.adhan.data.Occasion
import com.azangoo.adhan.data.OccasionStore
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityMainBinding
import com.azangoo.adhan.notif.Notifier
import com.azangoo.adhan.overlay.OverlayAccess
import com.azangoo.adhan.util.TimeFormat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.ZoneId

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
    private var shownMonth: JalaliDate? = null
    private var selectedDay = 0
    private var activeTab = TAB_TIMES
    private var qiblaPanel: QiblaPanelController? = null
    private var settingsPanel: SettingsPanelController? = null
    private val askSettingsLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        settingsPanel?.onLocationPermissionResult(grants)
    }
    private val backToTimes = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            selectTab(TAB_TIMES)
        }
    }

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
        applyHeaderStyle()
        buildRows()
        for (t in headerTexts()) t.location.setOnClickListener { startActivity(Intents.cityPicker(this)) }

        activeTab = savedInstanceState?.getInt(STATE_ACTIVE_TAB, TAB_TIMES) ?: TAB_TIMES
        onBackPressedDispatcher.addCallback(this, backToTimes)
        binding.navQibla.setOnClickListener { selectTab(TAB_QIBLA) }
        binding.navSettings.setOnClickListener { selectTab(TAB_SETTINGS) }
        binding.navTimes.setOnClickListener { selectTab(TAB_TIMES) }
        binding.buttonHealth.setOnClickListener { startActivity(Intents.permissionHealth(this)) }
        binding.buttonClockSettings.setOnClickListener { ClockSettings.open(this) }
        binding.buttonPrevMonth.setOnClickListener { shiftShownMonth(-1) }
        binding.buttonNextMonth.setOnClickListener { shiftShownMonth(1) }
        binding.textMonthTitle.setOnClickListener {
            binding.monthGrid.visibility =
                if (binding.monthGrid.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        selectTab(activeTab, initial = true, savedInstanceState = savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(STATE_ACTIVE_TAB, activeTab)
        settingsPanel?.onSaveInstanceState(outState)
        super.onSaveInstanceState(outState)
    }

    private fun selectTab(
        tab: Int,
        initial: Boolean = false,
        savedInstanceState: Bundle? = null
    ) {
        if (!initial && activeTab == tab) return
        activeTab = tab
        val isTimes = tab == TAB_TIMES
        val isQibla = tab == TAB_QIBLA
        val isSettings = tab == TAB_SETTINGS
        backToTimes.isEnabled = !isTimes
        binding.scrollTimes.visibility = if (isTimes) View.VISIBLE else View.GONE
        binding.qiblaTab.visibility = if (isQibla) View.VISIBLE else View.GONE
        binding.settingsTab.visibility = if (isSettings) View.VISIBLE else View.GONE

        val pill = resolveDrawable(R.attr.azNavPill, R.drawable.bg_nav_pill)
        binding.navTimes.setBackgroundResource(if (isTimes) pill else 0)
        binding.navQibla.setBackgroundResource(if (isQibla) pill else 0)
        binding.navSettings.setBackgroundResource(if (isSettings) pill else 0)
        binding.navTimes.alpha = if (isTimes) 1f else 0.55f
        binding.navQibla.alpha = if (isQibla) 1f else 0.55f
        binding.navSettings.alpha = if (isSettings) 1f else 0.55f

        if (isTimes && !initial) {
            renderAll(force = true)
            renderHealth()
            renderClockNotice()
        }

        if (isQibla) {
            val panel = qiblaPanel ?: QiblaPanelController(this, binding.qiblaContent).also {
                qiblaPanel = it
            }
            panel.reload()
            if (!initial) panel.onResume()
        } else {
            qiblaPanel?.onPause()
        }

        if (isSettings) {
            val panel = settingsPanel ?: SettingsPanelController(this, binding.settingsContent) {
                askSettingsLocation.launch(LOCATION_PERMISSIONS)
            }.also { settingsPanel = it }
            panel.initIfNeeded(savedInstanceState)
        } else {
            settingsPanel?.onPause()
        }
    }

    override fun onResume() {
        super.onResume()
        Notifier.createChannels(this)
        LocalBroadcastManager.getInstance(this)
            .registerReceiver(playingReceiver, IntentFilter(Intents.ACTION_PLAYING))
        renderAll(force = true)
        applyLayoutStyle()
        applyHeaderStyle()
        handler.post(tick)
        renderHealth()
        renderClockNotice()
        if (activeTab == TAB_QIBLA) {
            qiblaPanel?.reload()
            qiblaPanel?.onResume()
        }
        settingsPanel?.onResume()
        if (settings.locationMode == SettingsStore.MODE_GPS &&
            LocationController.hasPermission(this) && !settings.hasCoordinates
        ) {
            refreshLocation()
        }
    }

    override fun onPause() {
        qiblaPanel?.onPause()
        settingsPanel?.onPause()
        handler.removeCallbacks(tick)
        runCatching {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(playingReceiver)
        }
        super.onPause()
    }

    override fun onDestroy() {
        settingsPanel?.onDestroy()
        super.onDestroy()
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
            rows[prayer] = row
            container.addView(row)
        }
    }

    /** One copy of every data field for a header block; all copies are written, only one is shown. */
    private data class HeaderTexts(
        val location: TextView, val clock: TextView, val jalali: TextView,
        val hijri: TextView, val gregorian: TextView, val occasion: TextView, val method: TextView
    )

    private fun headerTexts(): List<HeaderTexts> = listOf(
        HeaderTexts(binding.textLocationCenter, binding.textClockCenter, binding.textJalaliCenter,
            binding.textHijriCenter, binding.textGregorianCenter, binding.textOccasionCenter, binding.textMethodCenter),
        HeaderTexts(binding.textLocationSpread, binding.textClockSpread, binding.textJalaliSpread,
            binding.textHijriSpread, binding.textGregorianSpread, binding.textOccasionSpread, binding.textMethodSpread),
        HeaderTexts(binding.textLocationChips, binding.textClockChips, binding.textJalaliChips,
            binding.textHijriChips, binding.textGregorianChips, binding.textOccasionChips, binding.textMethodChips),
        HeaderTexts(binding.textLocationColumns, binding.textClockColumns, binding.textJalaliColumns,
            binding.textHijriColumns, binding.textGregorianColumns, binding.textOccasionColumns, binding.textMethodColumns),
        HeaderTexts(binding.textLocationTrio, binding.textClockTrio, binding.textJalaliTrio,
            binding.textHijriTrio, binding.textGregorianTrio, binding.textOccasionTrio, binding.textMethodTrio),
        HeaderTexts(binding.textLocationGlass, binding.textClockGlass, binding.textJalaliGlass,
            binding.textHijriGlass, binding.textGregorianGlass, binding.textOccasionGlass, binding.textMethodGlass)
    )

    // ---- rendering ------------------------------------------------------------------------------

    private fun renderAll(force: Boolean) {
        val today = LocalDate.now(schedule.zone())
        if (force || renderedDay != today) {
            renderedDay = today
            buildRows()
            renderHeader(today)
            renderCalendar(today)
            renderRows(schedule.timesFor(today))
        }
        renderCountdown()
    }

    private fun renderHeader(today: LocalDate) {
        // ofLocalizedDate emits ASCII digits even for an Arabic-script locale, so the header date
        // needs the same rewrite the clock times get. Idempotent: an already-mapped digit is left alone.
        val gregorianText = TimeFormat.toArabicIndicDigits(
            today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(App.locale())),
            App.locale()
        )
        // One Hijri date per screen. The measured table wins when it covers today, because it is
        // the official month starts; the arithmetic calendar is only the fallback for a date
        // outside the table's range, where the header still needs something to show.
        val calendar = HijriCalendarStore.get(this)
        val measured = calendar?.hijriOf(today)
        val showHijri = settings.showHijri
        val hijriText = if (showHijri) hijriLine(measured ?: HijriDate.of(today, settings.hijriOffsetDays)) else ""
        val jalaliText = jalaliLine(JalaliDate.of(today))
        val hijri = calendar
        val occasions = OccasionStore.get(this)
        val occasionExpanded = if (hijri == null) null else run {
            val decadeDay = CalendarEvents.decadeDay(today, hijri, 1)
            if (decadeDay != null) {
                getString(
                    R.string.event_decade_day,
                    TimeFormat.number(decadeDay, resources.configuration.locales[0]),
                    getString(R.string.hijri_month_1)
                )
            } else {
                val next = CalendarEvents.next(today, hijri, occasions)
                if (next != null) {
                    val titleRes = CalendarText.titleRes(next.first.key)
                    if (titleRes != 0) {
                        getString(
                            R.string.event_days_until,
                            TimeFormat.number(next.second, resources.configuration.locales[0]),
                            getString(titleRes)
                        )
                    } else null
                } else null
            }
        }
        val methodText = getString(
            R.string.calculation_method_label,
            getString(CalculationMethod.labelRes(settings.methodId))
        )
        val locationText = getString(
            R.string.prayer_horizon,
            schedule.positionLabel(this)
        )
        for (t in headerTexts()) {
            t.location.text = locationText
            t.clock.text = ""
            t.jalali.text = jalaliText
            t.hijri.text = hijriText
            t.hijri.visibility = if (showHijri) View.VISIBLE else View.GONE
            val occasionText = occasionExpanded
            t.occasion.visibility = if (occasionText != null) View.VISIBLE else View.GONE
            t.occasion.text = occasionText ?: ""
            t.gregorian.text = gregorianText
            t.method.text = methodText
        }
    }

    private fun renderCalendar(today: LocalDate) {
        val hijri = HijriCalendarStore.get(this)
        val occasions = OccasionStore.get(this)
        val todayJalali = JalaliDate.of(today)
        if (shownMonth == null) {
            shownMonth = todayJalali
            selectedDay = todayJalali.day
        }
        val month = shownMonth!!
        val locale = resources.configuration.locales[0]
        binding.textMonthTitle.text = getString(
            R.string.calendar_month_year,
            getString(JALALI_MONTH_RES[month.month - 1]),
            TimeFormat.number(month.year, locale)
        )
        // The measured table is authoritative: arithmetic Hijri dates are one day behind the official dates.
        val monthLength = JalaliDate.lengthOfMonth(month.year, month.month)
        val firstCol = PersianCalendarText.firstColumn(month.year, month.month)
        val fridays = (1..monthLength).filterTo(HashSet()) { (firstCol + it - 1) % 7 == 6 }
        val holidays = HashSet(fridays).apply { addAll(CalendarEvents.holidaysIn(month, hijri, occasions)) }
        val eventDays = CalendarEvents.daysWithEventsIn(month, hijri, occasions)
        binding.monthGrid.show(
            month,
            todayOfMonth = if (month.year == todayJalali.year && month.month == todayJalali.month) todayJalali.day else 0,
            selectedDay = selectedDay,
            holidayDays = holidays,
            eventDays = eventDays,
            format = { TimeFormat.number(it, locale) }
        )
        binding.monthGrid.onDayClick = { day ->
            selectedDay = day
            renderEvents(hijri, occasions)
        }
        renderEvents(hijri, occasions)
    }

    /**
     * Lists every occasion of the shown month, not just the selected day's, one row per occasion:
     * a dot in the theme's gold accent (or the theme-independent constant red for official
     * holidays), the day number bold in the same gold, then the occasion name - mirroring the
     * approved theme-lab mock. Jalali rows come from their own month/day, Hijri rows are resolved
     * through the measured table exactly like [CalendarEvents.daysIn]. Tapping a day keeps its
     * selection ring and no longer changes this list; the list only moves when the month does.
     */
    private fun renderEvents(hijri: HijriCalendar?, occasions: List<Occasion>) {
        val month = shownMonth ?: return
        val monthLength = JalaliDate.lengthOfMonth(month.year, month.month)
        val locale = resources.configuration.locales[0]
        val gold = resolveColor(AppCompatR.attr.colorAccent, 0xFFC8A24A.toInt())
        val entries = ArrayList<MonthOccasion>()
        occasions.forEach { occasion ->
            when (occasion.kind) {
                // Keep Jalali occasions visible even when the measured Hijri table is unavailable.
                "jalali" -> if (occasion.month == month.month && occasion.day <= monthLength) {
                    entries.add(MonthOccasion(occasion.day, occasion.key, occasion.holiday))
                }
                "hijri" -> if (hijri != null) {
                    for (year in hijri.firstYear..hijri.lastYear) {
                        val gregorian = hijri.gregorianOf(HijriDate(year, occasion.month, occasion.day))
                            ?: continue
                        val converted = JalaliDate.of(gregorian)
                        if (converted.year == month.year && converted.month == month.month) {
                            entries.add(MonthOccasion(converted.day, occasion.key, occasion.holiday))
                        }
                    }
                }
            }
        }
        // The same occasion can theoretically resolve twice through different calibration years.
        val monthOccasions = entries.distinctBy { it.day to it.key }
            .sortedWith(compareBy<MonthOccasion>({ it.day }, { it.key }))
        val container = binding.calendarEvents
        container.removeAllViews()
        val density = resources.displayMetrics.density
        val holidayColor = 0xFFE53935.toInt()
        var added = 0
        monthOccasions.forEach { event ->
            val titleRes = CalendarText.titleRes(event.key).takeIf { it != 0 } ?: return@forEach
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    (13f * density).toInt(), (11f * density).toInt(),
                    (13f * density).toInt(), (11f * density).toInt()
                )
            }
            row.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    (8f * density).toInt(), (8f * density).toInt()
                ).apply { marginEnd = (8f * density).toInt() }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (event.holiday) holidayColor else gold)
                }
            })
            row.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (6f * density).toInt() }
                text = TimeFormat.number(event.day, locale) + " " +
                    getString(JALALI_MONTH_RES[month.month - 1]) + " —"
                setTextColor(gold)
                typeface = Typeface.DEFAULT_BOLD
                setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.text_body))
            })
            row.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setText(titleRes)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.text_body))
                setTextColor(resolveColor(android.R.attr.textColorPrimary, 0xFF202020.toInt()))
            })
            container.addView(row)
            added++
        }
        if (added == 0) {
            container.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setText(R.string.calendar_no_events)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.text_body))
            })
        }
    }

    /** One occasion of the shown month, kept from [Occasion] with its resolved Jalali day. */
    private data class MonthOccasion(val day: Int, val key: String, val holiday: Boolean)

    private fun shiftShownMonth(delta: Int) {
        val current = shownMonth ?: JalaliDate.of(LocalDate.now(schedule.zone()))
        val next = when {
            delta < 0 && current.month == 1 -> JalaliDate(current.year - 1, 12, 1)
            delta < 0 -> JalaliDate(current.year, current.month - 1, 1)
            current.month == 12 -> JalaliDate(current.year + 1, 1, 1)
            else -> JalaliDate(current.year, current.month + 1, 1)
        }
        shownMonth = next
        selectedDay = 1
        renderCalendar(LocalDate.now(schedule.zone()))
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
        // The Application context, not `this`: this Activity's base context already carries the
        // text-size step, so scaling it again here would square the multiplier. Only strings are
        // read from the result, and a string lookup ignores fontScale, but a second scaling is a
        // trap for whoever later reads a dimension through this context.
        val context = (application as App).localized()
        return HijriText.format(
            date = date,
            monthNames = HIJRI_MONTH_RES.map { context.getString(it) },
            pattern = context.getString(R.string.hijri_with_year),
            dayText = TimeFormat.number(date.day, locale),
            yearText = TimeFormat.number(date.year, locale)
        )
    }

    private fun jalaliLine(date: JalaliDate): String {
        val locale = App.locale()
        // See hijriLine: `this` is already scaled, so the Application is the unwrapped source.
        val context = (application as App).localized()
        return PersianCalendarText.line(
            date = date,
            monthNames = JALALI_MONTH_RES.map { context.getString(it) },
            pattern = context.getString(R.string.jalali_with_year),
            dayText = TimeFormat.number(date.day, locale),
            yearText = TimeFormat.number(date.year, locale)
        )
    }

    private fun renderRows(times: PrayerTimes) {
        val hour12 = !settings.display24Hour
        for ((prayer, row) in rows) {
            row.findViewById<TextView>(R.id.prayer_time).text =
                times.timeOf(prayer)?.let { TimeFormat.civil(it, hour12, resources.configuration.locales[0]) } ?: "—"
        }
    }

    /**
     * The drawable a theme attribute points at, or [fallback] when the current style does not set
     * it. Drawables like the nav pill now belong to the style rather than to one file, so they have
     * to be resolved at runtime instead of named.
     */
    private fun resolveDrawable(attr: Int, fallback: Int): Int {
        val tv = TypedValue()
        return if (theme.resolveAttribute(attr, tv, true)) tv.resourceId else fallback
    }

    /** The colour a theme attribute resolves to, or [fallback] when the style leaves it unset. */
    private fun resolveColor(attr: Int, fallback: Int): Int {
        val tv = TypedValue()
        return if (theme.resolveAttribute(attr, tv, true)) tv.data else fallback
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
        // With no card fill the countdown sits straight on the backdrop instead of on glass. The
        // accent it normally uses can match that backdrop exactly, so in the minimal composition it
        // takes the ordinary body colour instead and the accent goes back when a card is present.
        binding.textCountdown.setTextColor(
            if (Layouts.isMinimal(style)) resolveColor(android.R.attr.textColorPrimary, Color.BLACK)
            else resolveColor(androidx.appcompat.R.attr.colorPrimary, Color.BLACK)
        )
        // The scrim must stay in BOTH branches. A single ink colour cannot clear 4.5:1 on both
        // ends of the hero gradient (light stop needs luminance <= 0.175, dark stop >= 0.67), so
        // dropping the scrim in the non-celestial branch would put the header text back on the
        // light end of the gradient (measured glass 1.9-3.0:1, clay 2.0-3.1:1, skeuo 3.4-5.2:1).
        // The celestial branch layers the same scrim with the star field.
        binding.headerBand.setBackgroundResource(
            if (Layouts.isCelestial(style)) R.drawable.bg_header_celestial
            else R.drawable.bg_header_scrim
        )
        binding.arcGauge.visibility = if (Layouts.isArc(style)) View.VISIBLE else View.GONE
        binding.progressNext.visibility =
            if (Layouts.isCelestial(style)) View.VISIBLE else View.GONE
    }

    /** Shows exactly one header box; the other five stay hidden. Defaults to the center clock. */
    private fun applyHeaderStyle() {
        val selected = settings.headerStyle
        binding.headerCenter.visibility = if (selected == SettingsStore.HERO_CENTER) View.VISIBLE else View.GONE
        binding.headerSpread.visibility = if (selected == SettingsStore.HERO_SPREAD) View.VISIBLE else View.GONE
        binding.headerChips.visibility = if (selected == SettingsStore.HERO_CHIPS) View.VISIBLE else View.GONE
        binding.headerColumns.visibility = if (selected == SettingsStore.HERO_COLUMNS) View.VISIBLE else View.GONE
        binding.headerTrio.visibility = if (selected == SettingsStore.HERO_TRIO) View.VISIBLE else View.GONE
        binding.headerGlass.visibility = if (selected == SettingsStore.HERO_GLASS) View.VISIBLE else View.GONE
    }

    private fun renderCountdown() {
        val now = LocalDateTime.now(schedule.zone())
        val clockText = TimeFormat.civil(
            now.toLocalTime(), !settings.display24Hour, resources.configuration.locales[0]
        )
        for (t in headerTexts()) t.clock.text = clockText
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

    /**
     * Warns when the phone's clock cannot agree with the country's official clock, and shows exactly
     * which row and which switches to touch in the phone's own Settings app.
     *
     * Re-run on every resume: the user comes back from that screen and the card has to disappear on
     * its own once the clock is right, which is also the only proof that the fix worked. Nothing is
     * dismissed by hand, because a dismissed warning leaves a silently wrong prayer time.
     *
     * The quoted names come from [ClockLabels], which answers in the phone's menu language rather than
     * the app's, and the button opens that screen directly instead of making the user hunt for it.
     */
    private fun renderClockNotice() {
        val officialZone = runCatching { schedule.zone() }.getOrNull()
        val autoTime = runCatching {
            Settings.Global.getInt(contentResolver, Settings.Global.AUTO_TIME, 1) != 0
        }.getOrDefault(true)
        val autoZone = runCatching {
            Settings.Global.getInt(contentResolver, Settings.Global.AUTO_TIME_ZONE, 1) != 0
        }.getOrDefault(true)
        val notice = officialZone?.let {
            ClockCheck.at(Instant.now(), ZoneId.systemDefault(), it, autoTime, autoZone)
        }
        if (notice == null || !notice.isWarning) {
            binding.groupClock.visibility = View.GONE
            return
        }

        val locale = resources.configuration.locales[0]
        val bidi = androidx.core.text.BidiFormatter.getInstance(locale)
        val labels = ClockLabels.forSystem()
        val rawDateTime = ClockSettings.screenLabel(this) ?: labels.dateAndTime

        // Wrap injected system labels and terms with BidiFormatter to isolate English/LTR spans within Persian/RTL sentences.
        val dateTime = bidi.unicodeWrap(rawDateTime)
        val autoTimeLabel = bidi.unicodeWrap(labels.automaticDateAndTime)
        val autoZoneLabel = bidi.unicodeWrap(labels.automaticTimeZone)
        val minutesStr = TimeFormat.number(notice.minutesAway.toInt(), locale)
        val rawPlace = if (settings.cityName.isBlank()) schedule.positionLabel(this) else settings.cityName
        val place = bidi.unicodeWrap(rawPlace)
        val devOffset = bidi.unicodeWrap(notice.formattedDeviceOffset)
        val offOffset = bidi.unicodeWrap(notice.formattedOfficialOffset)

        binding.groupClock.visibility = View.VISIBLE
        binding.textClockTitle.text = when (notice.kind) {
            ClockNotice.Kind.ZONE_MISMATCH -> getString(R.string.clock_notice_title_zone, place)
            else -> getString(R.string.clock_notice_title_manual)
        }

        binding.textClockBody.text = when (notice.kind) {
            ClockNotice.Kind.ZONE_MISMATCH -> {
                val mainBody = when {
                    notice.isAhead -> getString(R.string.clock_notice_body_zone_ahead, devOffset, minutesStr, place, offOffset)
                    notice.isBehind -> getString(R.string.clock_notice_body_zone_behind, devOffset, minutesStr, place, offOffset)
                    else -> getString(R.string.clock_notice_body_zone, devOffset, place, offOffset, minutesStr)
                }
                if (autoTime && autoZone) {
                    mainBody + "\n\n" + getString(R.string.clock_notice_hint_wrong_city)
                } else {
                    mainBody
                }
            }
            else -> when {
                !autoTime && !autoZone -> getString(R.string.clock_notice_body_manual_both, autoTimeLabel, autoZoneLabel)
                !autoTime -> getString(R.string.clock_notice_body_manual, autoTimeLabel)
                else -> getString(R.string.clock_notice_body_manual_zone, autoZoneLabel)
            }
        }

        val steps = notice.steps
        if (steps.isEmpty()) {
            binding.textClockSteps.visibility = View.GONE
            binding.textClockSteps.text = ""
        } else {
            binding.textClockSteps.visibility = View.VISIBLE
            binding.textClockSteps.text = steps.mapIndexed { index, step ->
                val action = when (step) {
                    ClockNotice.Step.OPEN_SETTINGS -> getString(R.string.clock_notice_step_open_screen, dateTime)
                    ClockNotice.Step.ENABLE_AUTO_TIME -> getString(R.string.clock_notice_step_turn_on, autoTimeLabel)
                    ClockNotice.Step.ENABLE_AUTO_ZONE -> getString(R.string.clock_notice_step_turn_on, autoZoneLabel)
                }
                getString(R.string.clock_notice_step, TimeFormat.number(index + 1, locale), action)
            }.joinToString("\n")
        }
        binding.buttonClockSettings.text = getString(R.string.clock_notice_open, dateTime)
    }

    private fun refreshLocation() {
        LocationController.updatePosition(this, force = false) { position ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                AlarmScheduler.rescheduleAll(this, "location")
                renderAll(force = true)
                renderHealth()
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
        const val TAB_TIMES = 0
        const val TAB_QIBLA = 1
        const val TAB_SETTINGS = 2
        const val STATE_ACTIVE_TAB = "active_tab"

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
        val JALALI_MONTH_RES = intArrayOf(
            R.string.jalali_month_1, R.string.jalali_month_2, R.string.jalali_month_3,
            R.string.jalali_month_4, R.string.jalali_month_5, R.string.jalali_month_6,
            R.string.jalali_month_7, R.string.jalali_month_8, R.string.jalali_month_9,
            R.string.jalali_month_10, R.string.jalali_month_11, R.string.jalali_month_12
        )
    }
}
