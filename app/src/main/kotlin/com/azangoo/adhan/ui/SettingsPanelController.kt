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
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CompoundButton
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
 * Every preference the app has, in one scrolling list built from two row layouts.
 *
 * Hand-built instead of `androidx.preference` on purpose: the preference framework keeps its own
 * fragment back stack and a RecyclerView adapter alive for the life of the screen, and this app's
 * settings are a fixed list of about twenty switches. A 1 GB device gets the same result from
 * inflated rows for a fraction of the retained heap.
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
        registerSoundPicker()
        registerFlashPermission()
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
        if (label != shownPositionLabel ||
            overlayGranted != shownOverlayGranted ||
            launchMode != shownLaunchMode
        ) {
            shownPositionLabel = label
            shownOverlayGranted = overlayGranted
            shownLaunchMode = launchMode
            rebuildSoon()
        }
    }

    fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_FINDING_LOCATION, findingLocation)
        outState.putLong(STATE_LOCATION_PERMISSION_REQUEST_ID, locationPermissionRequestId)
        outState.putString(STATE_SOUND_TARGET_PRAYER, soundTargetPrayer?.name)
        outState.putBoolean(STATE_SOUND_USES_DOCUMENT, soundUsesDocument)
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

    /**
     * True while a check is unanswered: a second tap on the row is dropped instead of stacking a
     * second dialog. Cleared by the answer, and again on every resume so a query that never
     * reported cannot keep the row dead for the life of the screen.
     */
    private var updateCheckInFlight = false

    private fun resetUpdateCheckState() {
        updateCheckInFlight = false
    }

    private fun build() {
        if (activity.isFinishing || activity.isDestroyed) return
        val root: LinearLayout = binding.settingsContainer
        root.removeAllViews()
        shownOverlayGranted = OverlayAccess.canDrawOverlays(activity)
        shownLaunchMode = modeFromPreference()

        section(R.string.section_location)
        val positionLabel = ScheduleRepository.get(activity).positionLabel(activity)
        shownPositionLabel = positionLabel
        valueRow(
            R.string.pref_position, positionLabel,
            onClick = { activity.startActivity(Intents.cityPicker(activity)) }
        )
        switchRow(
            R.string.pref_use_gps,
            settings.locationMode == SettingsStore.MODE_GPS,
            value = locationStatus ?: ScheduleRepository.get(activity).positionLabel(activity)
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

        section(R.string.section_calculation)
        valueRow(R.string.pref_method, activity.getString(CalculationMethod.labelRes(settings.methodId))) {
            pickMethod()
        }
        valueRow(R.string.pref_asr, asrLabel()) { pickAsr() }
        stepperRow(R.string.pref_imsak, settings.imsakMinutes, 0, 30, 5) {
            settings.imsakMinutes = it
            rearm()
        }

        section(R.string.section_prayers)
        for (prayer in Prayer.alarmOrder) {
            switchRow(prayerLabel(prayer), settings.isEnabled(prayer)) { on ->
                settings.setEnabled(prayer, on)
                rearm()
            }
            valueRow(
                R.string.pref_reminder_before,
                reminderLabel(prayer),
                indent = true
            ) { pickReminder(prayer) }
            valueRow(R.string.pref_sound, soundLabel(prayer), indent = true) {
                pickSound(prayer)
            }
            // Per-prayer alerts (locked decisions): no global vibrate switch, these are per prayer.
            switchRow(
                R.string.pref_vibrate,
                settings.vibrateFor(prayer),
                indent = true
            ) { on ->
                settings.setVibrateFor(prayer, on)
                rebuildSoon()
            }
            if (settings.vibrateFor(prayer)) {
                valueRow(R.string.vibrate_pattern, vibratePatternLabel(settings.vibratePatternFor(prayer)), indent = true) {
                    pickVibratePattern(prayer)
                }
            }
            switchRow(R.string.flash, settings.flashFor(prayer), indent = true) { on ->
                toggleFlash(prayer, on)
            }
            // "Silent + vibrate" is set here (outside the mini-player). Once active the prayer row
            // already shows it via soundLabel, so this action only makes sense while it is off.
            if (!settings.soundFor(prayer).isVibrateOnly) {
                valueRow(R.string.sound_vibrate_only, null, indent = true) {
                    toggleVibrateOnly(prayer)
                }
            }
        }

        section(R.string.section_sound)
        // An action row, not a preference: the value slot stays empty so the row reads as a button
        // instead of showing the "â€”" that a missing value would print.
        valueRow(R.string.pref_stop_preview, "") { player.stopPreview() }
        sliderRow(R.string.pref_volume, settings.volume)
        switchRow(R.string.pref_vibrate, settings.vibrate) { settings.vibrate = it }
        // Always play on the phone's speaker even with a headset plugged in; the description under
        // it explains the trade-off so flipping it on is an informed choice.
        switchRow(R.string.always_use_speaker, settings.alwaysUseSpeaker) {
            settings.alwaysUseSpeaker = it
        }
        textRow(R.string.always_use_speaker_desc)
        switchRow(R.string.pref_quiet_mode, settings.useNotificationInsteadOfAlarm) { on ->
            settings.useNotificationInsteadOfAlarm = on
            rearm()
        }

        section(R.string.section_adhan_screen)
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

        section(R.string.section_overlay)
        switchRow(R.string.pref_overlay_ticker, settings.overlayTickerEnabled) { on ->
            settings.overlayTickerEnabled = on
            if (on && !OverlayAccess.canDrawOverlays(activity)) {
                runCatching { activity.startActivity(OverlayAccess.requestOverlayIntent(activity)) }
            }
            applyOverlay()
        }
        textRow(R.string.overlay_explained)

        section(R.string.section_display)
        // Both of these change text the home-screen widget draws, and neither touches the alarm
        // schedule, so they repaint the widget directly instead of going through rearm().
        switchRow(R.string.pref_24h, settings.display24Hour) {
            settings.display24Hour = it
            repaintWidget()
        }
        switchRow(R.string.pref_show_hijri, settings.showHijri) {
            settings.showHijri = it
            repaintWidget()
        }
        switchRow(R.string.pref_show_extras, settings.showSunriseAndImsak) {
            settings.showSunriseAndImsak = it
        }
        valueRow(R.string.pref_language, languageLabel()) { pickLanguage() }
        valueRow(R.string.section_style, styleLabel()) { activity.startActivity(Intents.themePicker(activity)) }
        // The composition choice lives on its own screen with a preview, so this row is a doorway
        // rather than a dialog: picking a layout blind, from a list of three words, told the user
        // nothing about what they were choosing.
        valueRow(R.string.section_layout, layoutLabel()) { activity.startActivity(Intents.themePicker(activity)) }
        // The widget gallery is a doorway for the same reason the two rows above are: the choice is
        // one of twelve looks, and a name alone does not say what they look like.
        valueRow(R.string.widget_section, "") {
            activity.startActivity(Intent(activity, WidgetPickerActivity::class.java))
        }
        textRow(R.string.skin_applied_hint)
        valueRow(R.string.pref_theme, themeLabel()) { pickTheme() }
        // The font rows come last in the section: they change every screen at once, so they read
        // as the final word on how the app looks rather than as one more line of options.
        valueRow(R.string.pref_font_family, fontFamilyLabel()) { pickFontFamily() }
        valueRow(R.string.pref_font_size, fontSizeLabel()) { pickFontSize() }

        valueRow(R.string.pref_health, "") { activity.startActivity(Intents.permissionHealth(activity)) }
        valueRow(R.string.prayer_log_row, "") { activity.startActivity(Intents.prayerLog(activity)) }

        // Support sits after the everyday settings and before About: it is an ask, not an option, so
        // it must not push the switches the user came for further down the list. A release build with
        // the heart-switch off drops the whole block, rows and section header together.
        if (FeatureFlags.supportVisible(BuildConfig.DEBUG)) {
            section(R.string.section_support)
            // Both rows leave the settings screen, so the value slot stays empty: an em dash there
            // would read as a missing setting rather than as a doorway.
            valueRow(R.string.donate_row, "") { activity.startActivity(Intents.donate(activity)) }
            valueRow(R.string.report_row, "") { copyReport() }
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
            section(R.string.section_update)
            valueRow(R.string.update_row, "") { checkForUpdate() }
        }

        section(R.string.section_about)
        valueRow(R.string.about_row_title, "") { activity.startActivity(Intents.about(activity)) }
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

    // ---- row builders ---------------------------------------------------------------------------

    private fun section(titleRes: Int) {
        val view = LayoutInflater.from(activity).inflate(R.layout.item_section, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.section_title).setText(titleRes)
        binding.settingsContainer.addView(view)
    }

    private fun valueRow(
        titleRes: Int,
        value: Any?,
        indent: Boolean = false,
        onClick: () -> Unit
    ) {
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_setting_value, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.setting_title).setText(titleRes)
        view.findViewById<TextView>(R.id.setting_value).text = value?.toString() ?: "\u2014"
        if (indent) {
            val edge = (20 * activity.resources.displayMetrics.density).toInt()
            view.setPadding(edge, view.paddingTop, view.paddingRight, view.paddingBottom)
        }
        view.setOnClickListener { onClick() }
        binding.settingsContainer.addView(view)
    }

    private fun textRow(textRes: Int) {
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_setting_text, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.setting_text).setText(textRes)
        binding.settingsContainer.addView(view)
    }

    private fun switchRow(
        titleRes: Int,
        checked: Boolean,
        value: String? = null,
        indent: Boolean = false,
        onChange: (Boolean) -> Unit
    ) {
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_setting_switch, binding.settingsContainer, false)
        // Every row shares the same android:id `setting_switch`, so on an activity recreate Android
        // would restore one row's checked state onto every row - and fire its listener, writing a
        // wrong value to a different setting. State is always re-derived from SettingsStore when the
        // list is rebuilt, so save/restore for this subtree is not just unwanted, it is harmful.
        view.isSaveFromParentEnabled = false
        view.findViewById<TextView>(R.id.setting_title).setText(titleRes)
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
        binding.settingsContainer.addView(view)
    }

    private fun stepperRow(titleRes: Int, value: Int, min: Int, max: Int, step: Int, onChange: (Int) -> Unit) {
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_setting_stepper, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.setting_title).setText(titleRes)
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
        binding.settingsContainer.addView(view)
    }

    /**
     * Volume is a slider over the alarm stream, with -1 meaning "follow the device". A Go device
     * often has a single quiet speaker, so being able to push past the media volume via the alarm
     * stream is the difference between hearing the Adhan and not.
     */
    private fun sliderRow(titleRes: Int, initial: Float) {
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.item_setting_slider, binding.settingsContainer, false)
        // Same duplicate-id collision as switchRow: `setting_slider` reappears on every row, so a
        // recreate would restore one row's progress onto all of them and rewrite the volume. The
        // progress is set from the store here, so no saved state is wanted.
        view.isSaveFromParentEnabled = false
        view.findViewById<TextView>(R.id.setting_title).setText(titleRes)
        val label = view.findViewById<TextView>(R.id.slider_value)
        val bar = view.findViewById<SeekBar>(R.id.setting_slider)
        bar.isSaveEnabled = false
        val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        bar.max = max
        bar.progress = if (initial < 0f) max else (initial * max).toInt().coerceIn(0, max)
        label.text = if (initial < 0f) activity.getString(R.string.volume_device)
        else activity.getString(R.string.percent_value, (initial * 100).toInt())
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
        binding.settingsContainer.addView(view)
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

    private companion object {
        const val STATE_FINDING_LOCATION = "findingLocation"
        const val STATE_LOCATION_PERMISSION_REQUEST_ID = "locationPermissionRequestId"
        const val STATE_SOUND_TARGET_PRAYER = "soundTargetPrayer"
        const val STATE_SOUND_USES_DOCUMENT = "soundUsesDocument"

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
