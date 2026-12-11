package com.azangoo.adhan.ui

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CompoundButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import com.azangoo.adhan.App
import com.azangoo.adhan.BuildConfig
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.alarm.Vibration
import com.azangoo.adhan.audio.AdhanPlayer
import com.azangoo.adhan.core.CalculationMethod
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.core.ShadowFactor
import com.azangoo.adhan.data.DonationConfig
import com.azangoo.adhan.data.FeatureFlags
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.LocationPermissionRequestState
import com.azangoo.adhan.data.LocationPermissionResult
import com.azangoo.adhan.data.LocationRequestGate
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.data.SoundResolver
import com.azangoo.adhan.data.SoundSpec
import com.azangoo.adhan.data.updater.AppUpdate
import com.azangoo.adhan.data.updater.AppUpdateChecker
import com.azangoo.adhan.databinding.IncludeSettingsContentBinding
import com.azangoo.adhan.notif.AdhanDisplayMode
import com.azangoo.adhan.widget.WidgetUpdater
import com.azangoo.adhan.notif.AdhanLaunchPlanner
import com.azangoo.adhan.overlay.OverlayAccess
import com.azangoo.adhan.overlay.OverlayService

/**
 * Every preference the app has, in one scrolling list of collapsible categories.
 *
 * Hand-built instead of `androidx.preference` on purpose: the preference framework keeps its own
 * fragment back stack and a RecyclerView adapter alive for the life of the screen, and this app's
 * settings are a fixed list of about twenty switches. A 1 GB device gets the same result from
 * inflated rows for a fraction of the retained heap.
 *
 * A category is a header plus a body that stays closed until it is tapped, and the search field
 * filters those same painted rows instead of building a second list: a hit has to be able to show
 * the row in place, around the value it currently holds.
 *
 * Each control writes straight through [SettingsStore] and then re-arms the alarms, so a change
 * cannot sit in the UI without reaching the scheduler.
 */
class SettingsPanelController(
    private val activity: AppCompatActivity,
    private val binding: IncludeSettingsContentBinding,
    private val askLocationPermission: () -> Unit
) {

    private val settings = SettingsStore.get(activity)
    private val player = AdhanPlayer(activity)
    private var initialized = false

    /**
     * The open categories, by stable id.
     *
     * A rebuild runs after almost every toggle, and it removes every view in the container. The set
     * lives here, not in the views, so flipping a switch inside «صدا» cannot close it; the saved
     * instance state carries it across a rotation for the same reason.
     */
    private val expanded = LinkedHashSet<String>()

    /**
     * Categories the user closed while a query was on screen, by stable id.
     *
     * A search forces every matching category open, so a header tap during a search cannot mean
     * "open it". It collapses the body for this search only: the set is cleared as soon as the
     * field is empty, and it never writes to [expanded], which stays the accordion the user chose.
     */
    private val collapsedWhileSearching = LinkedHashSet<String>()

    /** The live search text. Held out of the field so a rebuild cannot clear what was typed. */
    private var searchQuery = ""

    /** Per-prayer patrol that needs the torch on this prayertime; set when a flash row is toggled on. */
    private var flashTargetPrayer: Prayer? = null
    private var flashPermissionLauncher: ActivityResultLauncher<String>? = null

    /** Finding and failure messages stay beside the GPS switch until the next successful fix. */
    private var locationStatus: String? = null
    private var findingLocation = false

    /** A reply from an older fix or permission prompt must not overwrite a newer choice. */
    private val locationRequestGate = LocationRequestGate()
    private var activeLocationFixRequestId = 0L
    private val locationPermissionRequests = LocationPermissionRequestState()
    private var locationPermissionRequestId = 0L

    fun onLocationPermissionResult(grants: Map<String, Boolean>) {
        val granted = grants.values.any { it } && LocationController.hasPermission(activity)
        when (locationPermissionRequests.result(locationPermissionRequestId, granted)) {
            LocationPermissionResult.CURRENT_GRANTED -> {
                locationPermissionRequestId = 0L
                requestLocationFix()
            }
            LocationPermissionResult.CURRENT_DENIED -> {
                locationPermissionRequestId = 0L
                findingLocation = false
                activeLocationFixRequestId = 0L
                locationRequestGate.next()
                settings.locationMode = SettingsStore.MODE_MANUAL
                locationStatus = activity.getString(R.string.location_permission_needed)
                rearm()
                rebuildSoon()
            }
            LocationPermissionResult.STALE -> Unit
        }
    }

    fun initIfNeeded(savedInstanceState: Bundle? = null) {
        if (initialized) return
        initialized = true
        restoreLocationState(savedInstanceState)
        restoreSoundPickerState(savedInstanceState)
        restoreSearchState(savedInstanceState)
        registerSoundPicker()
        registerFlashPermission()
        wireSearch()
        build()
        resumeLocationFixIfNeeded()
    }

    fun onResume() {
        if (!initialized) return
        resetUpdateCheckState()
        val overlayGranted = OverlayAccess.canDrawOverlays(activity)
        if (settings.overlayTickerEnabled && overlayGranted) {
            applyOverlay()
        }
        val label = ScheduleRepository.get(activity).positionLabel(activity)
        val launchMode = modeFromPreference()
        val adhanStyle = settings.adhanScreenStyle
        if (label != shownPositionLabel ||
            overlayGranted != shownOverlayGranted ||
            launchMode != shownLaunchMode ||
            adhanStyle != shownAdhanStyle
        ) {
            shownPositionLabel = label
            shownOverlayGranted = overlayGranted
            shownLaunchMode = launchMode
            shownAdhanStyle = adhanStyle
            rebuildSoon()
        }
    }

    fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_FINDING_LOCATION, findingLocation)
        outState.putLong(STATE_LOCATION_PERMISSION_REQUEST_ID, locationPermissionRequestId)
        outState.putString(STATE_SOUND_TARGET_PRAYER, soundTargetPrayer?.name)
        outState.putBoolean(STATE_SOUND_USES_DOCUMENT, soundUsesDocument)
        outState.putString(STATE_SEARCH_QUERY, searchQuery)
        outState.putStringArrayList(STATE_EXPANDED, ArrayList(expanded))
    }

    private fun restoreLocationState(savedInstanceState: Bundle?) {
        findingLocation = savedInstanceState?.getBoolean(STATE_FINDING_LOCATION, false) ?: false
        locationPermissionRequestId = savedInstanceState?.getLong(
            STATE_LOCATION_PERMISSION_REQUEST_ID, 0L
        ) ?: 0L
        if (locationPermissionRequestId != 0L) {
            locationPermissionRequests.begin(locationPermissionRequestId)
            locationRequestGate.advanceTo(locationPermissionRequestId)
        }
        if (findingLocation) {
            locationStatus = activity.getString(R.string.location_finding)
        }
    }

    private fun restoreSoundPickerState(savedInstanceState: Bundle?) {
        soundTargetPrayer = savedInstanceState?.getString(STATE_SOUND_TARGET_PRAYER)
            ?.let { runCatching { Prayer.valueOf(it) }.getOrNull() }
        soundUsesDocument = savedInstanceState?.getBoolean(STATE_SOUND_USES_DOCUMENT, false) ?: false
    }

    /**
     * The search is a view of the same list, not a screen of its own, so a rotation has to bring back
     * both halves: what was typed and which categories were open before typing.
     */
    private fun restoreSearchState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return
        searchQuery = savedInstanceState.getString(STATE_SEARCH_QUERY, "").orEmpty()
        expanded.clear()
        savedInstanceState.getStringArrayList(STATE_EXPANDED)?.let { expanded.addAll(it) }
        keepOnlyLastOpen()
    }

    private fun resumeLocationFixIfNeeded() {
        if (!findingLocation || locationPermissionRequestId != 0L) return
        if (settings.locationMode != SettingsStore.MODE_GPS) {
            findingLocation = false
            locationStatus = null
            rebuildSoon()
        } else if (!LocationController.hasPermission(activity)) {
            findingLocation = false
            locationStatus = activity.getString(R.string.location_permission_needed)
            rebuildSoon()
        } else {
            requestLocationFix()
        }
    }

    fun onPause() {
        player.stopPreview()
        stopVibratePreview()
    }

    fun onDestroy() {
        locationRequestGate.next()
        activeLocationFixRequestId = 0L
        soundPicker?.unregister()
        soundPicker = null
        flashPermissionLauncher?.unregister()
        flashPermissionLauncher = null
        player.stop()
    }

    /** The location row's text as last painted; the picker can change it behind this screen. */
    private var shownPositionLabel: String? = null
    private var shownOverlayGranted: Boolean? = null
    private var shownLaunchMode: AdhanDisplayMode? = null
    private var shownAdhanStyle: String? = null

    /**
     * True while a check is unanswered: a second tap on the row is dropped instead of stacking a
     * second dialog. Cleared by the answer, and again on every resume so a query that never
     * reported cannot keep the row dead for the life of the screen.
     */
    private var updateCheckInFlight = false

    private fun resetUpdateCheckState() {
        updateCheckInFlight = false
    }

    // ---- search ---------------------------------------------------------------------------------

    /**
     * Hooks the field the include inflated once.
     *
     * The bar is never re-inflated and [build] is never called from here: typing filters the views
     * that already exist, so the caret, the keyboard and the scroll position all survive a keystroke.
     */
    private fun wireSearch() {
        binding.settingsSearch.setText(searchQuery)
        binding.settingsSearch.setSelection(binding.settingsSearch.text.length)
        binding.settingsSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString().orEmpty()
                binding.settingsSearchClear.visibility =
                    if (searchQuery.isBlank()) View.GONE else View.VISIBLE
                applyFilter()
            }
        })
        binding.settingsSearchClear.setOnClickListener { clearSearch() }
        binding.settingsEmptyClear.setOnClickListener { clearSearch() }
        binding.settingsSearchClear.visibility =
            if (searchQuery.isBlank()) View.GONE else View.VISIBLE
    }

    /** Both clear buttons: empty the field and fall back to the accordion the user left open. */
    private fun clearSearch() {
        binding.settingsSearch.setText("")
        // An already empty field fires no watcher, so the accordion is restored explicitly.
        searchQuery = ""
        collapsedWhileSearching.clear()
        binding.settingsSearchClear.visibility = View.GONE
        applyFilter()
    }

    /**
     * Paints the search result over the rows [build] already laid out.
     *
     * No query: the accordion, with exactly the bodies in [expanded] open. With a query: a category
     * is shown when its own title matches or one of its rows does, and every shown category is
     * forced open unless the user closed it for this search. Forcing open must not write to
     * [expanded], or clearing the field would leave every category stuck open.
     */
    private fun applyFilter() {
        if (SettingsSearch.normalize(searchQuery).isEmpty()) {
            keepOnlyLastOpen()
            collapsedWhileSearching.clear()
            for (header in headers) {
                val open = header.category.id in expanded
                header.view.visibility = View.VISIBLE
                header.body.visibility = if (open) View.VISIBLE else View.GONE
                header.chevron.visibility = header.body.visibility
            }
            for (row in rowEntries) {
                row.view.visibility = View.VISIBLE
                paintTitle(row, prefixed = false)
            }
            binding.settingsScroll.visibility = View.VISIBLE
            binding.settingsEmpty.visibility = View.GONE
            return
        }

        val rowsByCategory = rowEntries.groupBy { it.category }
        var anyMatch = false
        for (header in headers) {
            val rows = rowsByCategory[header.category].orEmpty()
            val titleMatches = SettingsSearch.matches(searchQuery, activity.getString(header.category.titleRes))
            val matching = rows.filter { SettingsSearch.matches(searchQuery, it.haystack) }
            val visible = titleMatches || matching.isNotEmpty()
            val bodyShown = visible && header.category.id !in collapsedWhileSearching
            header.view.visibility = if (visible) View.VISIBLE else View.GONE
            header.body.visibility = if (bodyShown) View.VISIBLE else View.GONE
            header.chevron.visibility = header.body.visibility
            for (row in rows) {
                val shown = titleMatches || row in matching
                row.view.visibility = if (shown) View.VISIBLE else View.GONE
                // Five prayers share one row title, so a hit has to say which prayer it belongs to.
                paintTitle(row, prefixed = shown && row.prayerName != null)
            }
            if (visible) anyMatch = true
        }
        binding.settingsScroll.visibility = if (anyMatch) View.VISIBLE else View.GONE
        binding.settingsEmpty.visibility = if (anyMatch) View.GONE else View.VISIBLE
    }

    private fun paintTitle(row: RowEntry, prefixed: Boolean) {
        val view = row.titleView ?: return
        val prayer = row.prayerName
        view.text = if (prefixed && prayer != null) prayer + SEPARATOR + row.baseTitle else row.baseTitle
    }

    private fun onHeaderClick(category: SettingsCategory, body: LinearLayout, chevron: ImageView) {
        // A tap means "show me this section". While a query is on screen every matching category is
        // already open, so the tap can only mean the opposite; it is remembered for this search only.
        if (SettingsSearch.normalize(searchQuery).isNotEmpty()) {
            if (!collapsedWhileSearching.remove(category.id)) collapsedWhileSearching.add(category.id)
            val shown = category.id !in collapsedWhileSearching
            body.visibility = if (shown) View.VISIBLE else View.GONE
            chevron.visibility = body.visibility
            return
        }
        // Normal mode is a single-open accordion: opening a section closes whatever was open before,
        // and tapping the already-open section closes it. Repaint every header because the previous
        // open section must leave the screen, not just this one.
        if (!expanded.remove(category.id)) {
            expanded.clear()
            expanded.add(category.id)
        }
        for (header in headers) {
            val shown = header.category.id == category.id && header.category.id in expanded
            header.body.visibility = if (shown) View.VISIBLE else View.GONE
            header.chevron.visibility = header.body.visibility
        }
    }

    /** Collapses [expanded] to the one section opened last; a saved bundle or a search clear can hold several ids. */
    private fun keepOnlyLastOpen() {
        while (expanded.size > 1) expanded.remove(expanded.first())
    }

    /**
     * Closes the category that was opened last, for the back button.
     *
     * A query owns the search field and the forced-open bodies, so back leaves it alone. The list is
     * not rebuilt: only the one header is repainted, which keeps the scroll position.
     */
    fun closeTopOpenCategory(): Boolean {
        if (SettingsSearch.normalize(searchQuery).isNotEmpty()) return false
        if (expanded.isEmpty()) return false
        // Insertion order is opening order, so the last id is the section the user opened most recently.
        val id = expanded.last()
        expanded.remove(id)
        val header = headers.firstOrNull { it.category.id == id } ?: return true
        header.body.visibility = View.GONE
        header.chevron.visibility = View.GONE
        return true
    }

    private fun build() {
        if (activity.isFinishing || activity.isDestroyed) return
        val root: LinearLayout = binding.settingsContainer
        root.removeAllViews()
        headers.clear()
        rowEntries.clear()
        currentCategory = null
        currentBody = null
        shownOverlayGranted = OverlayAccess.canDrawOverlays(activity)
        shownLaunchMode = modeFromPreference()
        shownAdhanStyle = settings.adhanScreenStyle

        category(SettingsCategory.LOCATION)
        val positionLabel = ScheduleRepository.get(activity).positionLabel(activity)
        shownPositionLabel = positionLabel
        valueRow(
            R.string.pref_position, positionLabel,
            onClick = { activity.startActivity(Intents.cityPicker(activity)) }
        )
        switchRow(
            R.string.pref_use_gps,
            settings.locationMode == SettingsStore.MODE_GPS,
            value = locationStatus ?: ScheduleRepository.get(activity).positionLabel(activity),
            // The Persian row already spells out GPS; the keyword lets a Latin query reach it too.
            keywords = listOf("gps")
        ) { on ->
            if (on) {
                settings.locationMode = SettingsStore.MODE_GPS
                settings.onboardingDone = true
                rearm()
                if (LocationController.hasPermission(activity)) {
                    requestLocationFix()
                } else {
                    activeLocationFixRequestId = 0L
                    val requestId = locationRequestGate.next()
                    locationPermissionRequestId = requestId
                    locationPermissionRequests.begin(requestId)
                    findingLocation = true
                    locationStatus = activity.getString(R.string.location_finding)
                    rebuildSoon()
                    askLocationPermission()
                }
            } else {
                locationRequestGate.next()
                activeLocationFixRequestId = 0L
                findingLocation = false
                locationPermissionRequestId = 0L
                locationPermissionRequests.cancel()
                settings.locationMode = SettingsStore.MODE_MANUAL
                locationStatus = null
                rearm()
                rebuildSoon()
            }
        }

        category(SettingsCategory.CALCULATION)
        valueRow(R.string.pref_method, activity.getString(CalculationMethod.labelRes(settings.methodId))) {
            pickMethod()
        }
        valueRow(R.string.pref_asr, asrLabel(), keywords = listOf("madhhab", "مذهب")) { pickAsr() }
        stepperRow(
            R.string.pref_imsak, settings.imsakMinutes, 0, 30, 5,
            keywords = listOf("imsak", "امساک")
        ) {
            settings.imsakMinutes = it
            rearm()
        }

        category(SettingsCategory.PRAYERS)
        for (prayer in Prayer.alarmOrder) {
            switchRow(prayerLabel(prayer), settings.isEnabled(prayer)) { on ->
                settings.setEnabled(prayer, on)
                rearm()
                // The category header counts the enabled prayers, so it repaints with the new count.
                rebuildSoon()
            }
            valueRow(
                R.string.pref_reminder_before,
                reminderLabel(prayer),
                indent = true,
                prayer = prayer,
                keywords = listOf("reminder", "یادآوری")
            ) { pickReminder(prayer) }
            valueRow(
                R.string.pref_sound,
                soundLabel(prayer),
                indent = true,
                prayer = prayer,
                keywords = listOf("adhan", "اذان")
            ) {
                pickSound(prayer)
            }
            // Per-prayer alerts (locked decisions): no global vibrate switch, these are per prayer.
            switchRow(
                R.string.pref_vibrate,
                settings.vibrateFor(prayer),
                indent = true,
                prayer = prayer,
                keywords = listOf("vibration", "لرزش")
            ) { on ->
                settings.setVibrateFor(prayer, on)
                rebuildSoon()
            }
            if (settings.vibrateFor(prayer)) {
                valueRow(
                    R.string.vibrate_pattern,
                    vibratePatternLabel(settings.vibratePatternFor(prayer)),
                    indent = true,
                    prayer = prayer,
                    keywords = listOf("vibration", "لرزش")
                ) {
                    pickVibratePattern(prayer)
                }
            }
            switchRow(
                R.string.flash,
                settings.flashFor(prayer),
                indent = true,
                prayer = prayer,
                keywords = listOf("flash", "torch", "فلاش", "مشعل")
            ) { on ->
                toggleFlash(prayer, on)
            }
            // "Silent + vibrate" is set here (outside the mini-player). Once active the prayer row
            // already shows it via soundLabel, so this action only makes sense while it is off.
            if (!settings.soundFor(prayer).isVibrateOnly) {
                valueRow(
                    R.string.sound_vibrate_only,
                    null,
                    indent = true,
                    prayer = prayer,
                    keywords = listOf("silent", "بی‌صدا")
                ) {
                    toggleVibrateOnly(prayer)
                }
            }
        }

        category(SettingsCategory.SOUND)
        // An action row, not a preference: the value slot stays empty so the row reads as a button
        // instead of showing the "â€”" that a missing value would print.
        valueRow(R.string.pref_stop_preview, "") { player.stopPreview() }
        sliderRow(R.string.pref_volume, settings.volume)
        switchRow(R.string.pref_vibrate, settings.vibrate, keywords = listOf("vibration")) {
            settings.vibrate = it
        }
        // Always play on the phone's speaker even with a headset plugged in; the description under
        // it explains the trade-off so flipping it on is an informed choice.
        switchRow(
            R.string.always_use_speaker,
            settings.alwaysUseSpeaker,
            keywords = listOf("speaker", "بلندگو")
        ) {
            settings.alwaysUseSpeaker = it
        }
        textRow(R.string.always_use_speaker_desc)
        switchRow(R.string.pref_quiet_mode, settings.useNotificationInsteadOfAlarm) { on ->
            settings.useNotificationInsteadOfAlarm = on
            rearm()
        }

        category(SettingsCategory.ADHAN_SCREEN)
        valueRow(
            R.string.pref_adhan_style,
            adhanStyleLabel(),
            keywords = listOf("adhan", "theme", "style", "اذان", "طراحی", "گرافیک")
        ) {
            activity.startActivity(Intents.adhanStylePicker(activity))
        }
        valueRow(R.string.pref_launch_mode, launchModeLabel()) { pickLaunchMode() }
        switchRow(R.string.pref_auto_dismiss, settings.autoDismissAdhanScreen) {
            settings.autoDismissAdhanScreen = it
        }
        switchRow(R.string.pref_keep_screen_on, settings.keepScreenOnDuringAdhan) {
            settings.keepScreenOnDuringAdhan = it
        }
        valueRow(R.string.pref_adhan_now, null) {
            activity.startActivity(Intents.adhanScreen(activity, Prayer.FAJR, AdhanActivity.PREVIEW_EVENT))
        }

        category(SettingsCategory.OVERLAY)
        switchRow(
            R.string.pref_overlay_ticker,
            settings.overlayTickerEnabled,
            keywords = listOf("overlay", "ticker")
        ) { on ->
            settings.overlayTickerEnabled = on
            if (on && !OverlayAccess.canDrawOverlays(activity)) {
                runCatching { activity.startActivity(OverlayAccess.requestOverlayIntent(activity)) }
            }
            applyOverlay()
        }
        textRow(R.string.overlay_explained)

        category(SettingsCategory.DISPLAY)
        // Both of these change text the home-screen widget draws, and neither touches the alarm
        // schedule, so they repaint the widget directly instead of going through rearm().
        switchRow(
            R.string.pref_24h,
            settings.display24Hour,
            keywords = listOf("clock", "ساعت")
        ) {
            settings.display24Hour = it
            repaintWidget()
        }
        switchRow(
            R.string.pref_show_hijri,
            settings.showHijri,
            keywords = listOf("hijri", "قمری")
        ) {
            settings.showHijri = it
            repaintWidget()
        }
        switchRow(
            R.string.pref_show_extras,
            settings.showSunriseAndImsak,
            keywords = listOf("sunrise", "طلوع")
        ) {
            settings.showSunriseAndImsak = it
        }
        valueRow(R.string.pref_language, languageLabel(), keywords = listOf("language", "زبان")) { pickLanguage() }
        valueRow(
            R.string.section_style,
            styleLabel(),
            keywords = listOf("skin", "style", "پوسته", "تم")
        ) { activity.startActivity(Intents.themePicker(activity)) }
        // The composition choice lives on its own screen with a preview, so this row is a doorway
        // rather than a dialog: picking a layout blind, from a list of three words, told the user
        // nothing about what they were choosing.
        valueRow(
            R.string.section_layout,
            layoutLabel(),
            keywords = listOf("layout", "چیدمان")
        ) { activity.startActivity(Intents.themePicker(activity)) }
        // The widget gallery is a doorway for the same reason the two rows above are: the choice is
        // one of twelve looks, and a name alone does not say what they look like.
        valueRow(
            R.string.widget_section, "",
            keywords = listOf("widget", "ویجت")
        ) {
            activity.startActivity(Intent(activity, WidgetPickerActivity::class.java))
        }
        textRow(R.string.skin_applied_hint, keywords = listOf("skin", "پوسته"))
        valueRow(
            R.string.pref_theme,
            themeLabel(),
            keywords = listOf("theme", "dark", "light", "تم", "تیره", "روشن")
        ) { pickTheme() }
        // The font rows come last in the section: they change every screen at once, so they read
        // as the final word on how the app looks rather than as one more line of options.
        valueRow(
            R.string.pref_font_family,
            fontFamilyLabel(),
            keywords = listOf("font", "typeface", "فونت")
        ) { pickFontFamily() }
        valueRow(
            R.string.pref_font_size,
            fontSizeLabel(),
            keywords = listOf("font", "text size", "فونت", "اندازه")
        ) { pickFontSize() }

        // Two diagnoses, not settings: they open a report and belong with the support rows rather
        // than under Display, where they used to sit at the bottom of the look-and-feel list.
        category(SettingsCategory.DIAGNOSTICS)
        valueRow(
            R.string.pref_health, "",
            keywords = listOf("permission", "block", "مجوز", "دسترسی")
        ) { activity.startActivity(Intents.permissionHealth(activity)) }
        valueRow(
            R.string.prayer_log_row, "",
            keywords = listOf("log", "گزارش", "سابقه")
        ) { activity.startActivity(Intents.prayerLog(activity)) }

        // Support sits after the everyday settings and before About: it is an ask, not an option, so
        // it must not push the switches the user came for further down the list. A release build with
        // the heart-switch off drops the whole block, rows and section header together.
        if (FeatureFlags.supportVisible(BuildConfig.DEBUG)) {
            category(SettingsCategory.SUPPORT)
            // Both rows leave the settings screen, so the value slot stays empty: an em dash there
            // would read as a missing setting rather than as a doorway.
            valueRow(
                R.string.donate_row, "",
                keywords = listOf("support", "donate", "حمایت", "کمک")
            ) { activity.startActivity(Intents.donate(activity)) }
            valueRow(
                R.string.report_row, "",
                keywords = listOf("report", "problem", "گزارش", "مشکل")
            ) { copyReport() }
            if (BuildConfig.DEBUG) {
                switchRow(
                    R.string.debug_support_preview_row,
                    settings.supportDebugPreview
                ) { settings.supportDebugPreview = it }
                textRow(R.string.debug_support_preview_hint)
            }
        }

        // The update row only exists where Bazaar is installed: the store SDK cannot answer
        // without it, and a dead row would read as a broken app rather than as a missing store.
        if (AppUpdateChecker.isSupported(activity)) {
            category(SettingsCategory.UPDATE)
            valueRow(
                R.string.update_row, "",
                keywords = listOf("update", "بروزرسانی", "دانلود")
            ) { checkForUpdate() }
        }

        category(SettingsCategory.ABOUT)
        valueRow(
            R.string.about_row_title, "",
            keywords = listOf("about", "version", "درباره", "نسخه")
        ) { activity.startActivity(Intents.about(activity)) }

        currentCategory = null
        currentBody = null
        // The field survived the rebuild, so the result of what is in it has to be repainted too;
        // otherwise a switch flipped inside a search result would leave the stale list on screen.
        applyFilter()
    }

    /**
     * Puts the short technical block on the clipboard, then - once a support handle exists - opens
     * that messenger profile (Eitaa, else Bale) so the user only has to paste and send. With no
     * handle set, the toast is the whole result, which is why it names the clipboard. An open
     * failure never loses the copy.
     */
    private fun copyReport() {
        val text = SupportReport.build(activity)
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("azangoo report", text))
        val profileUrl = DonationConfig.supportProfileUrl()
        if (profileUrl == null) {
            Toast.makeText(activity, R.string.support_report_copied, Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(activity, R.string.support_report_sent, Toast.LENGTH_LONG).show()
        val opened = runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(profileUrl)))
        }.isSuccess
        if (!opened) {
            Toast.makeText(activity, R.string.support_report_copied, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Asks Bazaar whether a newer build exists and turns the answer into one dialog or one toast.
     * The row is only drawn when the store is installed, so a missing-store answer here is a
     * leftover case rather than the normal path. One query runs at a time: a second tap while the
     * store is still answering is dropped instead of stacking two dialogs.
     */
    private fun checkForUpdate() {
        if (updateCheckInFlight) return
        updateCheckInFlight = true
        AppUpdateChecker.check(activity) { update ->
            updateCheckInFlight = false
            if (activity.isFinishing || activity.isDestroyed) return@check
            when (update) {
                AppUpdate.NONE ->
                    Toast.makeText(activity, R.string.update_none, Toast.LENGTH_SHORT).show()
                AppUpdate.UNAVAILABLE ->
                    Toast.makeText(activity, R.string.update_unavailable, Toast.LENGTH_SHORT).show()
                AppUpdate.AVAILABLE ->
                    AlertDialog.Builder(activity)
                        .setTitle(R.string.update_available_title)
                        .setMessage(R.string.update_available_body)
                        .setPositiveButton(R.string.update_now) { _, _ ->
                            // A false return means the store app refused the call itself, so the
                            // user needs to know nothing was queued.
                            if (!AppUpdateChecker.startUpdate(activity)) {
                                Toast.makeText(activity, R.string.update_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                AppUpdate.DOWNLOADED ->
                    AlertDialog.Builder(activity)
                        .setTitle(R.string.update_downloaded_title)
                        .setMessage(R.string.update_downloaded_body)
                        .setPositiveButton(R.string.update_install) { _, _ ->
                            AppUpdateChecker.installDownloaded(activity) { ok ->
                                if (!ok && !activity.isFinishing && !activity.isDestroyed) {
                                    Toast.makeText(activity, R.string.update_failed, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
            }
        }
    }

    /** Requests one fix and repaints the location rows without leaving the settings screen. */
    private fun requestLocationFix() {
        if (settings.locationMode != SettingsStore.MODE_GPS ||
            !LocationController.hasPermission(activity) || activity.isDestroyed
        ) {
            return
        }
        val callbackRequestId = locationRequestGate.next()
        activeLocationFixRequestId = callbackRequestId
        findingLocation = true
        locationStatus = activity.getString(R.string.location_finding)
        rebuildSoon()
        LocationController.updatePosition(activity, force = false, requestGate = locationRequestGate
        ) { position ->
            if (callbackRequestId != activeLocationFixRequestId ||
                settings.locationMode != SettingsStore.MODE_GPS || activity.isFinishing || activity.isDestroyed
            ) {
                return@updatePosition
            }
            activeLocationFixRequestId = 0L
            findingLocation = false
            locationStatus = if (position == null) activity.getString(R.string.location_fix_failed) else null
            if (position != null) rearm()
            rebuildSoon()
        }
    }

    /** The category being filled and the body its rows go into; both reset between categories. */
    private var currentCategory: SettingsCategory? = null
    private var currentBody: LinearLayout? = null

    /** One entry per painted header/row, in build order: what the search filter walks. */
    private val headers = ArrayList<HeaderEntry>()
    private val rowEntries = ArrayList<RowEntry>()

    // ---- row builders ---------------------------------------------------------------------------

    /** The body of the category being filled; a row never lands outside one. */
    private fun bodyTarget(): LinearLayout = currentBody ?: binding.settingsContainer

    /**
     * One category: a header card plus the body its rows are added to.
     *
     * The header is the same `item_section` the theme and widget pickers inflate, so the icon, the
     * subtitle and the chevron are all filled here instead of in the layout. Every body starts
     * closed: eleven open sections in one scroll is the list this replaces.
     */
    private fun category(category: SettingsCategory) {
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_section, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.section_title).setText(category.titleRes)
        view.findViewById<ImageView>(R.id.section_icon).apply {
            setImageResource(category.iconRes)
            visibility = View.VISIBLE
        }
        val subtitle = subtitleFor(category)
        view.findViewById<TextView>(R.id.section_subtitle).apply {
            text = subtitle
            visibility = if (subtitle.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        val chevron = view.findViewById<ImageView>(R.id.section_chevron).apply {
            contentDescription = activity.getString(R.string.settings_collapse_section)
        }
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val open = category.id in expanded
        body.visibility = if (open) View.VISIBLE else View.GONE
        chevron.visibility = body.visibility
        view.setOnClickListener { onHeaderClick(category, body, chevron) }
        chevron.setOnClickListener { onHeaderClick(category, body, chevron) }

        binding.settingsContainer.addView(view)
        binding.settingsContainer.addView(body)
        headers += HeaderEntry(category, view, body, chevron)
        currentCategory = category
        currentBody = body
    }

    /**
     * The one-line summary under a category title: what the category is currently set to, so the
     * closed header still answers the question the user opened it for. Null hides the line.
     */
    private fun subtitleFor(category: SettingsCategory): String? = when (category) {
        SettingsCategory.LOCATION -> ScheduleRepository.get(activity).positionLabel(activity)
        SettingsCategory.CALCULATION ->
            activity.getString(CalculationMethod.labelRes(settings.methodId)) + SEPARATOR + asrLabel()
        SettingsCategory.PRAYERS -> activity.getString(
            R.string.settings_summary_prayers,
            Prayer.alarmOrder.count { settings.isEnabled(it) },
            Prayer.alarmOrder.size
        )
        SettingsCategory.SOUND ->
            if (settings.volume < 0f) activity.getString(R.string.volume_device)
            else activity.getString(R.string.percent_value, (settings.volume * 100).toInt())
        SettingsCategory.ADHAN_SCREEN -> adhanStyleLabel() + SEPARATOR + launchModeLabel()
        SettingsCategory.DISPLAY -> styleLabel() + SEPARATOR + layoutLabel()
        SettingsCategory.UPDATE -> BuildConfig.VERSION_NAME
        else -> null
    }

    private fun valueRow(
        titleRes: Int,
        value: Any?,
        indent: Boolean = false,
        prayer: Prayer? = null,
        keywords: List<String> = emptyList(),
        onClick: () -> Unit
    ) {
        val parent = bodyTarget()
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_setting_value, parent, false)
        val titleView = view.findViewById<TextView>(R.id.setting_title)
        titleView.setText(titleRes)
        val shownValue = value?.toString() ?: "\u2014"
        // The value is a capsule now, so "" would draw as an empty pill. The doorway rows pass ""
        // on purpose to read as plain rows, so an empty value hides the capsule instead.
        view.findViewById<TextView>(R.id.setting_value).apply {
            text = shownValue
            visibility = if (shownValue.isEmpty()) View.GONE else View.VISIBLE
        }
        if (indent) {
            val edge = (20 * activity.resources.displayMetrics.density).toInt()
            view.setPadding(edge, view.paddingTop, view.paddingRight, view.paddingBottom)
        }
        view.setOnClickListener { onClick() }
        parent.addView(view)
        registerRow(view, titleView, titleRes, shownValue, prayer, keywords)
    }

    private fun textRow(textRes: Int, keywords: List<String> = emptyList()) {
        val parent = bodyTarget()
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_setting_text, parent, false)
        val textView = view.findViewById<TextView>(R.id.setting_text)
        textView.setText(textRes)
        parent.addView(view)
        // A hint has no title of its own: its whole sentence is what the user reads and searches.
        registerRow(view, null, textRes, null, null, keywords)
    }

    private fun switchRow(
        titleRes: Int,
        checked: Boolean,
        value: String? = null,
        indent: Boolean = false,
        prayer: Prayer? = null,
        keywords: List<String> = emptyList(),
        onChange: (Boolean) -> Unit
    ) {
        val parent = bodyTarget()
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_setting_switch, parent, false)
        // Every row shares the same android:id `setting_switch`, so on an activity recreate Android
        // would restore one row's checked state onto every row - and fire its listener, writing a
        // wrong value to a different setting. State is always re-derived from SettingsStore when the
        // list is rebuilt, so save/restore for this subtree is not just unwanted, it is harmful.
        view.isSaveFromParentEnabled = false
        val titleView = view.findViewById<TextView>(R.id.setting_title)
        titleView.setText(titleRes)
        if (value != null) {
            view.findViewById<TextView>(R.id.setting_value).apply {
                text = value
                visibility = View.VISIBLE
            }
        }
        if (indent) {
            val edge = (20 * activity.resources.displayMetrics.density).toInt()
            view.setPadding(edge, view.paddingTop, view.paddingRight, view.paddingBottom)
        }
        val toggle = view.findViewById<SwitchCompat>(R.id.setting_switch)
        // The switch itself must not save its checked state either: with no saved state there is no
        // cross-row restore to clash with build(), which always sets it from the store.
        toggle.isSaveEnabled = false
        toggle.isChecked = checked
        toggle.setOnCheckedChangeListener { _: CompoundButton, on -> onChange(on) }
        view.setOnClickListener { toggle.toggle() }
        parent.addView(view)
        registerRow(view, titleView, titleRes, value, prayer, keywords)
    }

    private fun stepperRow(
        titleRes: Int,
        value: Int,
        min: Int,
        max: Int,
        step: Int,
        keywords: List<String> = emptyList(),
        onChange: (Int) -> Unit
    ) {
        val parent = bodyTarget()
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_setting_stepper, parent, false)
        val titleView = view.findViewById<TextView>(R.id.setting_title)
        titleView.setText(titleRes)
        val label = view.findViewById<TextView>(R.id.stepper_value)
        val down = view.findViewById<View>(R.id.stepper_down)
        val up = view.findViewById<View>(R.id.stepper_up)
        down.contentDescription = activity.getString(R.string.stepper_decrease)
        up.contentDescription = activity.getString(R.string.stepper_increase)
        var current = value
        // "3" and "+" are separate tokens to the bidi algorithm, so "+5" in an RTL paragraph can
        // render as "5+" - which reads as a minus. The resource owns the order instead of string
        // concatenation doing it, and the Persian variant isolates the whole run.
        fun show() {
            label.text = if (current > 0) activity.getString(R.string.stepper_positive, current) else current.toString()
        }
        show()
        down.setOnClickListener {
            current = (current - step).coerceAtLeast(min)
            show(); onChange(current)
        }
        up.setOnClickListener {
            current = (current + step).coerceAtMost(max)
            show(); onChange(current)
        }
        parent.addView(view)
        registerRow(view, titleView, titleRes, label.text, null, keywords)
    }

    /**
     * Volume is a slider over the alarm stream, with -1 meaning "follow the device". A Go device
     * often has a single quiet speaker, so being able to push past the media volume via the alarm
     * stream is the difference between hearing the Adhan and not.
     */
    private fun sliderRow(titleRes: Int, initial: Float, keywords: List<String> = emptyList()) {
        val parent = bodyTarget()
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_setting_slider, parent, false)
        // Same duplicate-id collision as switchRow: `setting_slider` reappears on every row, so a
        // recreate would restore one row's progress onto all of them and rewrite the volume. The
        // progress is set from the store here, so no saved state is wanted.
        view.isSaveFromParentEnabled = false
        val titleView = view.findViewById<TextView>(R.id.setting_title)
        titleView.setText(titleRes)
        val label = view.findViewById<TextView>(R.id.slider_value)
        val bar = view.findViewById<SeekBar>(R.id.setting_slider)
        bar.isSaveEnabled = false
        val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        bar.max = max
        bar.progress = if (initial < 0f) max else (initial * max).toInt().coerceIn(0, max)
        val shownValue = if (initial < 0f) activity.getString(R.string.volume_device)
        else activity.getString(R.string.percent_value, (initial * 100).toInt())
        label.text = shownValue
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar?, progress: Int, fromUser: Boolean) {
                val ratio = progress.toFloat() / max
                label.text = activity.getString(R.string.volume_percent, progress)
                settings.volume = if (progress >= max) -1f else ratio
            }

            override fun onStartTrackingTouch(seek: SeekBar?) = Unit
            override fun onStopTrackingTouch(seek: SeekBar?) {
                if (!player.preview(
                        settings.defaultSound,
                        3,
                        settings.volume,
                        onError = ::showSoundPlayFailed
                    )
                ) {
                    showSoundPlayFailed()
                }
                // The sound header prints the volume, so it repaints once the thumb is released
                // instead of waiting for the next unrelated rebuild.
                rebuildSoon()
            }
        })
        view.findViewById<View>(R.id.slider_preview).setOnClickListener {
            if (!player.preview(
                    settings.defaultSound,
                    5,
                    settings.volume,
                    onError = ::showSoundPlayFailed
                )
            ) {
                showSoundPlayFailed()
            }
        }
        parent.addView(view)
        registerRow(view, titleView, titleRes, shownValue, null, keywords)
    }

    /**
     * Records one row for the search.
     *
     * The haystack is the words the user can see on this row - category, title, the current value -
     * plus the prayer name for a per-prayer child and the handful of synonyms the caller passes in.
     * Nothing here is drawn; it only decides whether the row survives a query.
     */
    private fun registerRow(
        view: View,
        titleView: TextView?,
        titleRes: Int,
        value: CharSequence?,
        prayer: Prayer?,
        keywords: List<String>
    ) {
        val category = currentCategory ?: return
        val baseTitle = activity.getString(titleRes)
        val parts = ArrayList<String>(4 + keywords.size)
        parts += activity.getString(category.titleRes)
        parts += baseTitle
        val shownValue = value?.toString().orEmpty()
        if (shownValue.isNotEmpty() && shownValue != "\u2014") parts += shownValue
        val prayerName = prayer?.let { activity.getString(prayerLabel(it)) }
        if (prayerName != null) parts += prayerName
        parts += keywords
        rowEntries += RowEntry(
            view = view,
            category = category,
            // Normalised once here: the field normalises the query on every keystroke, and this
            // string never changes between builds.
            haystack = SettingsSearch.normalize(parts.joinToString(" ")),
            titleView = titleView,
            baseTitle = baseTitle,
            prayerName = prayerName
        )
    }

    // ---- pickers --------------------------------------------------------------------------------

    private fun pickMethod() {
        val ids = (CalculationMethod.all.map { it.id } + SettingsStore.METHOD_CUSTOM).distinct()
        val labels = ids.map { activity.getString(CalculationMethod.labelRes(it)) }.toTypedArray()
        val current = ids.indexOf(settings.methodId).coerceAtLeast(0)
        singleChoice(R.string.pref_method, labels, current) { which ->
            settings.methodId = ids[which]
            rearm()
            rebuildSoon()
        }
    }

    private fun pickAsr() {
        val values = ShadowFactor.values()
        singleChoice(R.string.pref_asr, arrayOf(activity.getString(R.string.asr_standard), activity.getString(R.string.asr_hanafi)),
            values.indexOf(settings.shadowFactor)) { which ->
            settings.shadowFactor = values[which]
            rearm()
        }
    }

    private fun pickReminder(prayer: Prayer) {
        val options = intArrayOf(0, 5, 10, 15, 20, 30, 45, 60)
        singleChoice(
            R.string.pref_reminder_before,
            options.map {
                if (it == 0) activity.getString(R.string.none)
                else activity.getString(R.string.minutes_value, it)
            }.toTypedArray(),
            options.indexOf(settings.preReminderMinutes(prayer)).coerceAtLeast(0)
        ) { which ->
            settings.setPreReminderMinutes(prayer, options[which])
            rearm()
        }
    }

    private fun pickLaunchMode() {
        val values = AdhanDisplayMode.values()
        singleChoice(R.string.pref_launch_mode,
            values.map { launchModeName(it) }.toTypedArray(),
            values.indexOf(modeFromPreference())) { which ->
            settings.adhanLaunchMode = when (values[which]) {
                AdhanDisplayMode.FULL_SCREEN_INTENT -> SettingsStore.LAUNCH_FULL_SCREEN_INTENT
                AdhanDisplayMode.HEADS_UP -> SettingsStore.LAUNCH_HEADS_UP
                AdhanDisplayMode.NOTIFICATION_ONLY -> SettingsStore.LAUNCH_NOTIFICATION_ONLY
            }
        }
    }

    /**
     * Per-prayer sound choice now opens a small mini-player instead of the single-choice list. The
     * system ringtone picker and the document picker still run behind the two non-playable entries
     * of the next/prev cycle: both already exist on every Android build and both persist read access
     * for us, which is the part that is easy to get wrong.
     */
    private fun pickSound(prayer: Prayer) {
        val stored = settings.soundFor(prayer)
        val playlist = buildSoundPlaylist()
        val current = playlist.indexOfFirst { it.spec.cacheKey == stored.cacheKey }
            .let { if (it < 0) 0 else it }
        showMiniPlayer(prayer, playlist, current)
    }

    /** One position in the mini-player's next/prev cycle. */
    private class MiniPlayerEntry(val label: String, val spec: SoundSpec)

    /** Full menu order: the playable built-ins in picker order. */
    private fun buildSoundPlaylist(): List<MiniPlayerEntry> {
        val list = ArrayList<MiniPlayerEntry>()
        for (spec in SoundSpec.bundledOptions) list += MiniPlayerEntry(soundName(spec), spec)
        return list
    }

    private fun showMiniPlayer(prayer: Prayer, playlist: List<MiniPlayerEntry>, startIndex: Int) {
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_mini_player, null)
        val dialog = Dialog(activity).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(view)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        val titleView = view.findViewById<TextView>(R.id.mini_player_title)
        val closeBtn = view.findViewById<View>(R.id.mini_player_close)
        val playBtn = view.findViewById<Button>(R.id.mini_player_play)
        val list = view.findViewById<ListView>(R.id.mini_player_list)
        val progressBar = view.findViewById<ProgressBar>(R.id.mini_player_progress)
        val timeLabel = view.findViewById<TextView>(R.id.mini_player_time)
        val volumeSeek = view.findViewById<SeekBar>(R.id.mini_player_volume)
        val volumeLabel = view.findViewById<TextView>(R.id.mini_player_volume_label)
        val allPrayers = view.findViewById<SwitchCompat>(R.id.mini_player_all_prayers)

        var index = startIndex
        var paused = false
        val handler = Handler(Looper.getMainLooper())

        fun formatClock(seconds: Int): String {
            val m = seconds / 60
            val s = seconds % 60
            return "$m:${String.format(Locale.US, "%02d", s)}"
        }

        fun updateTimeAndProgress() {
            if (player.isPreviewing) {
                val progress = player.progress()
                // Full-length preview: the total is the file's real length; short previews keep 8s.
                val total = if (player.lastPlaybackSeconds > 0) player.lastPlaybackSeconds else PREVIEW_SECONDS
                progressBar.progress = (progress * PROGRESS_MAX).toInt().coerceIn(0, PROGRESS_MAX)
                timeLabel.text = formatClock((progress * total).toInt()) + " / " + formatClock(total)
            } else {
                progressBar.progress = 0
                timeLabel.text = formatClock(0) + " / " + formatClock(PREVIEW_SECONDS)
            }
        }

        fun refreshTransport() {
            playBtn.text = activity.getString(
                if (paused || !player.isPreviewing) R.string.player_play else R.string.player_pause
            )
        }

        val progressTick = object : Runnable {
            override fun run() {
                updateTimeAndProgress()
                if (player.isPreviewing) {
                    handler.postDelayed(this, PROGRESS_TICK_MS)
                } else {
                    refreshTransport()
                }
            }
        }

        fun stopProgress() {
            handler.removeCallbacks(progressTick)
            progressBar.progress = 0
            timeLabel.text = formatClock(0) + " / " + formatClock(PREVIEW_SECONDS)
        }

        fun startPreview() {
            val spec = playlist[index].spec
            paused = false
            if (spec.isSilent) {
                // Silence has no audio: stop any preview and show no progress.
                player.stopPreview()
                stopProgress()
                return
            }
            // seconds = -1 means play to the file's real end, not a fixed 8s preview.
            player.preview(spec, -1, settings.volume, onError = ::showSoundPlayFailed)
            handler.removeCallbacks(progressTick)
            handler.post(progressTick)
        }

        fun updateTitle() {
            val prayerName = activity.getString(prayerLabel(prayer))
            titleView.text = activity.getString(R.string.player_sound_title) +
                " — " + prayerName + " — " + playlist[index].label
        }

        fun showIndex(newIndex: Int) {
            index = newIndex
            list.setItemChecked(index, true)
            updateTitle()
            player.stopPreview()
            paused = false
            startPreview()
            refreshTransport()
        }

        fun togglePlay() {
            if (player.isPreviewing) {
                player.stopPreview()
                paused = true
                stopProgress()
            } else {
                val spec = playlist[index].spec
                if (spec.isSilent) return
                paused = false
                player.preview(spec, -1, settings.volume, onError = ::showSoundPlayFailed)
                handler.removeCallbacks(progressTick)
                handler.post(progressTick)
            }
            refreshTransport()
        }

        fun saveCurrent() {
            val spec = playlist[index].spec
            if (allPrayers.isChecked) {
                for (p in Prayer.alarmOrder) settings.setSoundFor(p, spec)
            } else {
                settings.setSoundFor(prayer, spec)
            }
            rebuildSoon()
            Toast.makeText(activity, R.string.player_save_sound, Toast.LENGTH_SHORT).show()
        }

        view.findViewById<View>(R.id.mini_player_save).setOnClickListener { saveCurrent() }
        closeBtn.setOnClickListener {
            handler.removeCallbacks(progressTick)
            player.stopPreview()
            if (dialog.isShowing) dialog.dismiss()
        }
        playBtn.setOnClickListener { togglePlay() }
        dialog.setOnDismissListener {
            handler.removeCallbacks(progressTick)
            player.stopPreview()
        }

        // Scrollable list of every bundled sound; tapping one previews it in full.
        list.choiceMode = ListView.CHOICE_MODE_SINGLE
        list.adapter = ArrayAdapter(
            activity,
            android.R.layout.simple_list_item_single_choice,
            playlist.map { it.label }
        )
        list.setOnItemClickListener { _, _, position, _ -> showIndex(position) }

        // Volume slider: mirror the settings slider row's behavior exactly - alarm stream, -1 means
        // "follow the device", and releasing the thumb re-applies the volume to the preview.
        val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val initialVolume = settings.volume
        volumeSeek.max = maxVolume
        volumeSeek.progress =
            if (initialVolume < 0f) maxVolume else (initialVolume * maxVolume).toInt().coerceIn(0, maxVolume)
        volumeLabel.text = if (initialVolume < 0f) activity.getString(R.string.volume_device)
        else activity.getString(R.string.percent_value, (initialVolume * 100).toInt())
        volumeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar?, progress: Int, fromUser: Boolean) {
                val ratio = progress.toFloat() / maxVolume
                volumeLabel.text = activity.getString(R.string.volume_percent, progress)
                settings.volume = if (progress >= maxVolume) -1f else ratio
            }

            override fun onStartTrackingTouch(seek: SeekBar?) = Unit

            override fun onStopTrackingTouch(seek: SeekBar?) {
                val spec = playlist[index].spec
                if (!spec.isSilent && !paused) {
                    // Restart the current preview so the newly chosen volume takes effect.
                    showIndex(index)
                }
            }
        })

        allPrayers.isChecked = false // default off: save only for the opened prayer

        updateTitle()
        list.post { list.setItemChecked(index, true) }
        startPreview()
        refreshTransport()
        dialog.show()
    }

    private fun ringtonePickerIntent() = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
    }

    private fun documentPickerIntent() = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "audio/*"
    }

    private fun launchSafely(intent: Intent) {
        val launcher = soundPicker ?: return
        runCatching { launcher.launch(intent) }
            .onFailure { android.util.Log.w("Settings", "system sound picker unavailable", it) }
    }

    private var soundPicker: ActivityResultLauncher<Intent>? = null

    private fun registerSoundPicker() {
        soundPicker = activity.activityResultRegistry.register(
            "az_sound_picker",
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            val prayer = soundTargetPrayer ?: return@register
            if (result.resultCode != android.app.Activity.RESULT_OK) return@register
            val picked = result.data?.let { data ->
                @Suppress("DEPRECATION")
                data.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                    ?: data.data
            }
            if (picked == null) return@register
            persistSound(prayer, picked)
        }
    }

    private fun registerFlashPermission() {
        flashPermissionLauncher = activity.activityResultRegistry.register(
            "az_flash_permission",
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            val prayer = flashTargetPrayer
            flashTargetPrayer = null
            // Only confirm the switch when the CAMERA grant actually landed; without it the torch
            // will never light, so leaving the row off is the honest state.
            if (granted && prayer != null) {
                settings.setFlashFor(prayer, true)
            }
            rebuildSoon()
        }
    }

    private fun toggleFlash(prayer: Prayer, on: Boolean) {
        if (!on) {
            settings.setFlashFor(prayer, false)
            rebuildSoon()
            return
        }
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                activity, android.Manifest.permission.CAMERA
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            settings.setFlashFor(prayer, true)
            rebuildSoon()
        } else {
            flashTargetPrayer = prayer
            flashPermissionLauncher?.launch(android.Manifest.permission.CAMERA)
        }
    }

    private fun vibratePatternLabel(pattern: Int): String = activity.getString(
        when (pattern) {
            SettingsStore.VIBRATE_NONE -> R.string.vibrate_pattern_none
            SettingsStore.VIBRATE_LONG -> R.string.vibrate_pattern_long
            SettingsStore.VIBRATE_PULSE -> R.string.vibrate_pattern_pulse
            else -> R.string.vibrate_pattern_short
        }
    )

    private fun pickVibratePattern(prayer: Prayer) {
        stopVibratePreview()
        val labels = arrayOf(
            activity.getString(R.string.vibrate_pattern_none),
            activity.getString(R.string.vibrate_pattern_short),
            activity.getString(R.string.vibrate_pattern_long),
            activity.getString(R.string.vibrate_pattern_pulse)
        )
        val values = intArrayOf(
            SettingsStore.VIBRATE_NONE,
            SettingsStore.VIBRATE_SHORT,
            SettingsStore.VIBRATE_LONG,
            SettingsStore.VIBRATE_PULSE
        )
        val current = settings.vibratePatternFor(prayer)
        val startIndex = values.indexOf(current).takeIf { it >= 0 } ?: 1
        var checked = values[startIndex]
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.vibrate_pattern)
            .setSingleChoiceItems(labels, startIndex) { _, which ->
                checked = values[which]
                if (checked == SettingsStore.VIBRATE_NONE) {
                    // "None" never previews; it only stops whatever is playing.
                    stopVibratePreview()
                } else {
                    // A real pattern previews the exact adhan waveform for 5s, but does not dismiss
                    // or persist - the user keeps feeling options until Save is tapped.
                    startVibratePreview(checked)
                }
            }
            .setPositiveButton(R.string.vibrate_pattern_save) { _, _ ->
                settings.setVibratePatternFor(prayer, checked)
                rebuildSoon()
                // The dialog dismisses on its own; its dismiss listener stops the preview.
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
        // Cancel, back press, outside-tap and onPause all land here: stop the vibration, never save.
        dialog.setOnDismissListener { stopVibratePreview() }
    }

    // ---- vibrate pattern preview ----------------------------------------------------------------

    private var vibratePreviewHandler: Handler? = null
    private var vibratePreviewStop: Runnable? = null
    private var vibratePreviewDevice: Vibrator? = null

    /**
     * Stops any preview vibration and cancels its auto-stop schedule. Safe to call repeatedly; a
     * no-op when there is no active preview. Also used by [onPause] so a preview never survives the
     * screen going away.
     */
    private fun stopVibratePreview() {
        vibratePreviewStop?.let { vibratePreviewHandler?.removeCallbacks(it) }
        vibratePreviewStop = null
        runCatching { vibratePreviewDevice?.cancel() }
        vibratePreviewDevice = null
    }

    /**
     * Physically vibrates the exact waveform for [pattern] for [Vibration.PREVIEW_WINDOW_MS]. Stops
     * any prior preview first. A missing Vibrator, an already-vibrating device, or any platform
     * error is swallowed by [runCatching] - never a crash, and NONE never reaches here.
     */
    private fun startVibratePreview(pattern: Int) {
        stopVibratePreview()
        val waveform = Vibration.waveformFor(pattern) ?: return
        val vibrator = activity.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        vibratePreviewDevice = vibrator
        val repeated = Vibration.previewWaveform(Vibration.PREVIEW_WINDOW_MS, waveform)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(repeated, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(repeated, -1)
            }
        }
        val handler = vibratePreviewHandler
            ?: Handler(Looper.getMainLooper()).also { vibratePreviewHandler = it }
        val stop = Runnable { stopVibratePreview() }
        vibratePreviewStop = stop
        handler.postDelayed(stop, Vibration.PREVIEW_WINDOW_MS)
    }

    private fun toggleVibrateOnly(prayer: Prayer) {
        // "Silent + vibrate" is a per-prayer mode set outside the mini-player. Picking it replaces
        // the prayer's sound; picking any real sound from the mini-player replaces it back.
        settings.setSoundFor(prayer, SoundSpec.VIBRATE_ONLY_SPEC)
        rebuildSoon()
        // Explain the one surprising part - this mode makes the adhan inaudible - the first time it
        // is ever picked. One-shot: tapping OK records that this user has now seen it.
        if (!settings.vibrateOnlyHintShown && !activity.isFinishing && !activity.isDestroyed) {
            android.app.AlertDialog.Builder(activity)
                .setTitle(R.string.vibrate_only_hint_title)
                .setMessage(R.string.vibrate_only_hint_body)
                .setPositiveButton(android.R.string.ok) { _, _ -> settings.vibrateOnlyHintShown = true }
                .show()
        }
    }

    /**
     * A ringtone URI and a document URI need different SoundSpec kinds because they are played back
     * differently - only the document one carries a persistable permission.
     */
    private fun persistSound(prayer: Prayer, uri: Uri) {
        val spec = if (soundUsesDocument) SoundSpec.fromDocumentUri(uri)
        else SoundSpec.fromRingtoneUri(uri)
        settings.setSoundFor(prayer, spec)
        val take = takePersistableUriPermission(uri)
        if (!take) {
            android.util.Log.w("Settings", "could not persist read access for $uri")
        }
        rebuildSoon()
    }

    private fun takePersistableUriPermission(uri: Uri): Boolean = runCatching {
        activity.contentResolver.takePersistableUriPermission(
            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
        true
    }.getOrDefault(false)

    private var soundTargetPrayer: Prayer? = null
    private var soundUsesDocument = false

    private fun pickLanguage() {
        val tags = App.languageTags()
        singleChoice(R.string.pref_language,
            tags.map { activity.getString(it.second) }.toTypedArray(),
            tags.indexOfFirst { it.first == settings.languageTag }.coerceAtLeast(0)) { which ->
            settings.languageTag = tags[which].first
            // setApplicationLocales was tried first and failed silently on this device: AppCompat
            // only restarts Activities for apps targeting API 33+, so the screen kept the old
            // language while the system per-app locale setting claimed the new one.
            (activity.application as App).onLanguageChanged()
        }
    }

    private fun pickTheme() {
        singleChoice(R.string.pref_theme,
            arrayOf(activity.getString(R.string.theme_system), activity.getString(R.string.theme_light), activity.getString(R.string.theme_dark)),
            settings.darkMode) { which ->
            if (settings.darkMode == which) return@singleChoice
            val previousMode = AppCompatDelegate.getDefaultNightMode()
            settings.darkMode = which
            // recreate() alone re-inflates against the old night mode, so the mode has to be applied
            // first or the choice would only land on the next cold start. When setDefaultNightMode
            // changes the mode, AppCompat recreates live activities itself; avoid a second recreate().
            (activity.application as App).applyThemeMode()
            if (AppCompatDelegate.getDefaultNightMode() == previousMode) {
                (activity.application as App).onSkinChanged()
            }
            repaintWidget()
        }
    }

    /**
     * The font keys in the order the picker shows them. The order comes from the store, so the
     * dialog, the row label and the saved value can never drift apart.
     */
    private val fontFamilyKeys = SettingsStore.FONT_FAMILIES

    /** The four text-size steps, smallest first, matching the store's own 0..3 range. */
    private val fontSizeValues = listOf(0, 1, 2, 3)

    private fun pickFontFamily() {
        val current = fontFamilyKeys.indexOf(settings.fontFamily).coerceAtLeast(0)
        singleChoice(R.string.pref_font_family,
            fontFamilyKeys.map { activity.getString(fontFamilyLabelRes(it)) }.toTypedArray(),
            current) { which ->
            settings.fontFamily = fontFamilyKeys[which]
            // The whole app draws its text through the chosen typeface, so every open screen has to
            // be rebuilt; recreating this activity alone would leave the rest on the old font.
            (activity.application as App).onFontChanged()
        }
    }

    private fun pickFontSize() {
        val current = fontSizeValues.indexOf(settings.fontSize).coerceAtLeast(0)
        singleChoice(R.string.pref_font_size,
            fontSizeValues.map { activity.getString(fontSizeLabelRes(it)) }.toTypedArray(),
            current) { which ->
            settings.fontSize = fontSizeValues[which]
            (activity.application as App).onFontChanged()
        }
    }

    private fun singleChoice(titleRes: Int, items: Array<String>, current: Int, onPick: (Int) -> Unit): Dialog =
        AlertDialog.Builder(activity)
            .setTitle(titleRes)
            .setSingleChoiceItems(items, current) { dialog, which ->
                onPick(which)
                dialog.dismiss()
                // Every row shows a computed value, so any choice can change what another row reads.
                rebuildSoon()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()

    /** Rows show computed text, so a change to one preference must repaint the others. */
    private fun rebuildSoon() {
        binding.settingsContainer.post {
            if (activity.isFinishing || activity.isDestroyed) return@post
            build()
        }
    }

    // ---- labels ---------------------------------------------------------------------------------

    private fun showSoundPlayFailed() {
        Toast.makeText(activity, R.string.sound_play_failed, Toast.LENGTH_SHORT).show()
    }

    private fun asrLabel() = activity.getString(
        if (settings.shadowFactor == ShadowFactor.HANAFI) R.string.asr_hanafi else R.string.asr_standard
    )

    private fun reminderLabel(prayer: Prayer): String {
        val minutes = settings.preReminderMinutes(prayer)
        return if (minutes == 0) activity.getString(R.string.none)
        else activity.getString(R.string.minutes_value, minutes)
    }

    private fun soundLabel(prayer: Prayer) = soundName(settings.soundFor(prayer))

    /** The 26 Sibseiah recitation labels, indexed by the trailing number on their asset key. */
    private val muadhinLabels = intArrayOf(
        R.string.sound_azan_sib_01,
        R.string.sound_azan_sib_02,
        R.string.sound_azan_sib_03,
        R.string.sound_azan_sib_04,
        R.string.sound_azan_sib_05,
        R.string.sound_azan_sib_06,
        R.string.sound_azan_sib_07,
        R.string.sound_azan_sib_08,
        R.string.sound_azan_sib_09,
        R.string.sound_azan_sib_10,
        R.string.sound_azan_sib_11,
        R.string.sound_azan_sib_12,
        R.string.sound_azan_sib_13,
        R.string.sound_azan_sib_14,
        R.string.sound_azan_sib_15,
        R.string.sound_azan_sib_16,
        R.string.sound_azan_sib_17,
        R.string.sound_azan_sib_18,
        R.string.sound_azan_sib_19,
        R.string.sound_azan_sib_20,
        R.string.sound_azan_sib_21,
        R.string.sound_azan_sib_22,
        R.string.sound_azan_sib_23,
        R.string.sound_azan_sib_24,
        R.string.sound_azan_sib_25,
        R.string.sound_azan_sib_26
    )

    private fun soundName(spec: SoundSpec): String {
        val asset = spec.value
        if (spec.kind == SoundSpec.Kind.BUNDLED && asset.startsWith("azan_sib_")) {
            val n = asset.removePrefix("azan_sib_").toIntOrNull()
            if (n != null && n in 1..muadhinLabels.size) {
                return activity.getString(muadhinLabels[n - 1])
            }
        }
        return activity.getString(
            when (spec) {
                SoundSpec.BUNDLED_CHIME -> R.string.sound_chime
                SoundSpec.BUNDLED_BEEP -> R.string.sound_beep
                SoundSpec.SILENT -> R.string.sound_silent
                SoundSpec.VIBRATE_ONLY_SPEC -> R.string.sound_vibrate_only
                else -> R.string.sound_custom
            }
        )
    }

    private fun launchModeLabel() = launchModeName(modeFromPreference())

    private fun adhanStyleLabel() = activity.getString(AdhanScreenStyle.fromKey(settings.adhanScreenStyle).titleRes)

    private fun launchModeName(mode: AdhanDisplayMode) = activity.getString(
        when (mode) {
            AdhanDisplayMode.FULL_SCREEN_INTENT -> R.string.launch_full_screen
            AdhanDisplayMode.HEADS_UP -> R.string.launch_heads_up
            AdhanDisplayMode.NOTIFICATION_ONLY -> R.string.launch_notification_only
        }
    )

    private fun modeFromPreference(): AdhanDisplayMode = runCatching {
        AdhanLaunchPlanner.plan(activity, OverlayAccess.canDrawOverlays(activity))
    }.getOrDefault(AdhanDisplayMode.HEADS_UP)

    private fun languageLabel() = activity.getString(
        App.languageTags().firstOrNull { it.first == settings.languageTag }?.second
            ?: R.string.language_system
    )

    private fun styleLabel() = activity.getString(
        when (settings.skin) {
            "emerald" -> R.string.style_emerald
            "turquoise" -> R.string.style_turquoise
            "oled" -> R.string.style_oled
            "celestial" -> R.string.style_nightsky
            "kashi" -> R.string.style_kashi
            "ink" -> R.string.style_ink
            else -> R.string.style_glass
        }
    )

    private fun layoutLabel() = activity.getString(
        when (settings.layoutStyle) {
            SettingsStore.LAYOUT_MINIMAL -> R.string.layout_minimal
            SettingsStore.LAYOUT_CELESTIAL -> R.string.layout_celestial
            else -> R.string.layout_arc
        }
    )

    private fun themeLabel() = activity.getString(
        when (settings.darkMode) {
            1 -> R.string.theme_light
            2 -> R.string.theme_dark
            else -> R.string.theme_system
        }
    )

    /** An unknown stored value falls back to the device font, which is what the store also does. */
    private fun fontFamilyLabel() = activity.getString(fontFamilyLabelRes(settings.fontFamily))

    private fun fontFamilyLabelRes(key: String) = when (key) {
        "vazir" -> R.string.font_vazir
        "sahel" -> R.string.font_sahel
        "shabnam" -> R.string.font_shabnam
        "samim" -> R.string.font_samim
        "gandom" -> R.string.font_gandom
        else -> R.string.font_default
    }

    private fun fontSizeLabel() = activity.getString(fontSizeLabelRes(settings.fontSize))

    private fun fontSizeLabelRes(value: Int) = when (value) {
        1 -> R.string.font_size_large
        2 -> R.string.font_size_larger
        3 -> R.string.font_size_largest
        else -> R.string.font_size_normal
    }

    private fun prayerLabel(prayer: Prayer) = when (prayer) {
        Prayer.FAJR -> R.string.fajr
        Prayer.SUNRISE -> R.string.sunrise
        Prayer.DHUHR -> R.string.dhuhr
        Prayer.ASR -> R.string.asr
        Prayer.MAGHRIB -> R.string.maghrib
        Prayer.ISHA -> R.string.isha
    }

    private fun applyOverlay() {
        if (settings.overlayTickerEnabled && OverlayAccess.canDrawOverlays(activity)) {
            OverlayService.show(activity)
        } else {
            OverlayService.hide(activity)
        }
    }

    private fun rearm() {
        AlarmScheduler.rescheduleAll(activity, "settings")
    }

    /** A display-only setting changed; the widget shows it even though the alarms do not move. */
    private fun repaintWidget() {
        WidgetUpdater.updateAll(activity)
    }

    /** A painted category header and the body it opens; kept so the search can hide it as a unit. */
    private class HeaderEntry(
        val category: SettingsCategory,
        val view: View,
        val body: LinearLayout,
        val chevron: ImageView
    )

    /**
     * A painted row or hint. [baseTitle] is what build() wrote, so showing the prayer name in front
     * during a search is reversible; [prayerName] is null for a row that belongs to no prayer.
     */
    private class RowEntry(
        val view: View,
        val category: SettingsCategory,
        val haystack: String,
        val titleView: TextView?,
        val baseTitle: String,
        val prayerName: String?
    )

    /**
     * The settings screen's table of contents, in the order it is drawn.
     *
     * `id` is what [expanded] and the saved instance state store, so renaming a title or swapping an
     * icon never loses which sections the user had open.
     */
    private enum class SettingsCategory(
        val id: String,
        val titleRes: Int,
        val iconRes: Int
    ) {
        LOCATION("location", R.string.section_location, R.drawable.ic_setting_location),
        CALCULATION("calculation", R.string.section_calculation, R.drawable.ic_setting_calculation),
        PRAYERS("prayers", R.string.section_prayers, R.drawable.ic_setting_prayers),
        SOUND("sound", R.string.section_sound, R.drawable.ic_setting_sound),
        ADHAN_SCREEN("adhan_screen", R.string.section_adhan_screen, R.drawable.ic_setting_adhan),
        OVERLAY("overlay", R.string.section_overlay, R.drawable.ic_setting_overlay),
        DISPLAY("display", R.string.section_display, R.drawable.ic_setting_display),
        DIAGNOSTICS("diagnostics", R.string.section_diagnostics, R.drawable.ic_setting_support),
        SUPPORT("support", R.string.section_support, R.drawable.ic_setting_support),
        UPDATE("update", R.string.section_update, R.drawable.ic_setting_update),
        ABOUT("about", R.string.section_about, R.drawable.ic_setting_about)
    }

    private companion object {
        const val STATE_FINDING_LOCATION = "findingLocation"
        const val STATE_LOCATION_PERMISSION_REQUEST_ID = "locationPermissionRequestId"
        const val STATE_SOUND_TARGET_PRAYER = "soundTargetPrayer"
        const val STATE_SOUND_USES_DOCUMENT = "soundUsesDocument"
        const val STATE_SEARCH_QUERY = "settingsSearchQuery"
        const val STATE_EXPANDED = "settingsExpandedCategories"

        /** Between a category subtitle's two halves and in front of a per-prayer search hit. */
        const val SEPARATOR = " · "

        /** The mini-player preview runs for this many seconds and the progress bar counts to it. */
        const val PREVIEW_SECONDS = 8
        /** Progress bar granularity: 1000 is smooth enough and avoids per-millisecond churn. */
        const val PROGRESS_MAX = 1000
        /** How often the progress bar repaints while a preview is playing. */
        const val PROGRESS_TICK_MS = 200L

        val LOCATION_PERMISSIONS = arrayOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}
