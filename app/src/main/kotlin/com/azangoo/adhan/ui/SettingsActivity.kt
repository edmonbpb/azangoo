package com.azangoo.adhan.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.audio.AdhanPlayer
import com.azangoo.adhan.core.CalculationMethod
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.core.ShadowFactor
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.LocationPermissionRequestState
import com.azangoo.adhan.data.LocationPermissionResult
import com.azangoo.adhan.data.LocationRequestGate
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.data.SoundResolver
import com.azangoo.adhan.data.SoundSpec
import com.azangoo.adhan.databinding.ActivitySettingsBinding
import com.azangoo.adhan.notif.AdhanDisplayMode
import com.azangoo.adhan.notif.AdhanLaunchPlanner
import com.azangoo.adhan.overlay.OverlayAccess
import com.azangoo.adhan.overlay.OverlayService
import com.azangoo.adhan.util.TimeFormat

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
class SettingsActivity : LocalizedActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var settings: SettingsStore
    private lateinit var player: AdhanPlayer

    /** Finding and failure messages stay beside the GPS switch until the next successful fix. */
    private var locationStatus: String? = null
    private var findingLocation = false

    /** A reply from an older fix or permission prompt must not overwrite a newer choice. */
    private val locationRequestGate = LocationRequestGate()
    private var activeLocationFixRequestId = 0L
    private val locationPermissionRequests = LocationPermissionRequestState()
    private var locationPermissionRequestId = 0L

    private val askLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it } && LocationController.hasPermission(this)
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
                locationStatus = getString(R.string.location_permission_needed)
                rearm()
                rebuildSoon()
            }
            LocationPermissionResult.STALE -> Unit
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsStore.get(this)
        player = AdhanPlayer(this)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        restoreLocationState(savedInstanceState)
        build()
        resumeLocationFixIfNeeded()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_FINDING_LOCATION, findingLocation)
        outState.putLong(STATE_LOCATION_PERMISSION_REQUEST_ID, locationPermissionRequestId)
        super.onSaveInstanceState(outState)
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
            locationStatus = getString(R.string.location_finding)
        }
    }

    private fun resumeLocationFixIfNeeded() {
        if (!findingLocation || locationPermissionRequestId != 0L) return
        if (settings.locationMode != SettingsStore.MODE_GPS) {
            findingLocation = false
            locationStatus = null
            rebuildSoon()
        } else if (!LocationController.hasPermission(this)) {
            findingLocation = false
            locationStatus = getString(R.string.location_permission_needed)
            rebuildSoon()
        } else {
            requestLocationFix()
        }
    }

    override fun onPause() {
        player.stopPreview()
        super.onPause()
    }

    override fun onDestroy() {
        locationRequestGate.next()
        activeLocationFixRequestId = 0L
        player.stop()
        super.onDestroy()
    }

    private fun build() {
        val root: LinearLayout = binding.settingsContainer
        root.removeAllViews()

        section(R.string.section_location)
        valueRow(
            R.string.pref_position, ScheduleRepository.get(this).positionLabel(this),
            onClick = { startActivity(Intents.cityPicker(this)) }
        )
        switchRow(
            R.string.pref_use_gps,
            settings.locationMode == SettingsStore.MODE_GPS,
            value = locationStatus ?: ScheduleRepository.get(this).positionLabel(this)
        ) { on ->
            if (on) {
                settings.locationMode = SettingsStore.MODE_GPS
                settings.onboardingDone = true
                rearm()
                if (LocationController.hasPermission(this)) {
                    requestLocationFix()
                } else {
                    activeLocationFixRequestId = 0L
                    val requestId = locationRequestGate.next()
                    locationPermissionRequestId = requestId
                    locationPermissionRequests.begin(requestId)
                    findingLocation = true
                    locationStatus = getString(R.string.location_finding)
                    rebuildSoon()
                    askLocation.launch(LOCATION_PERMISSIONS)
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
        valueRow(R.string.pref_method, getString(CalculationMethod.labelRes(settings.methodId))) {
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
        }

        section(R.string.section_sound)
        valueRow(R.string.pref_adhan_length, getString(R.string.minutes_value,
            settings.adhanDurationSeconds / 60)) { pickDuration() }
        // An action row, not a preference: the value slot stays empty so the row reads as a button
        // instead of showing the "—" that a missing value would print.
        valueRow(R.string.pref_stop_preview, "") { player.stopPreview() }
        sliderRow(R.string.pref_volume, settings.volume)
        switchRow(R.string.pref_vibrate, settings.vibrate) { settings.vibrate = it }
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
            startActivity(Intents.adhanScreen(this, Prayer.FAJR, AdhanActivity.PREVIEW_EVENT))
        }

        section(R.string.section_overlay)
        switchRow(R.string.pref_overlay_ticker, settings.overlayTickerEnabled) { on ->
            settings.overlayTickerEnabled = on
            if (on && !OverlayAccess.canDrawOverlays(this)) {
                runCatching { startActivity(OverlayAccess.requestOverlayIntent(this)) }
            }
            applyOverlay()
        }
        textRow(R.string.overlay_explained)

        section(R.string.section_display)
        switchRow(R.string.pref_24h, settings.display24Hour) { settings.display24Hour = it }
        switchRow(R.string.pref_show_hijri, settings.showHijri) { settings.showHijri = it }
        switchRow(R.string.pref_show_extras, settings.showSunriseAndImsak) {
            settings.showSunriseAndImsak = it
        }
        valueRow(R.string.pref_language, languageLabel()) { pickLanguage() }
        valueRow(R.string.section_style, styleLabel()) { startActivity(Intents.themePicker(this)) }
        // The composition choice lives on its own screen with a preview, so this row is a doorway
        // rather than a dialog: picking a layout blind, from a list of three words, told the user
        // nothing about what they were choosing.
        valueRow(R.string.section_layout, layoutLabel()) { startActivity(Intents.themePicker(this)) }
        textRow(R.string.skin_applied_hint)
        valueRow(R.string.pref_theme, themeLabel()) { pickTheme() }
        // The font rows come last in the section: they change every screen at once, so they read
        // as the final word on how the app looks rather than as one more line of options.
        valueRow(R.string.pref_font_family, fontFamilyLabel()) { pickFontFamily() }
        valueRow(R.string.pref_font_size, fontSizeLabel()) { pickFontSize() }

        section(R.string.section_about)
        valueRow(R.string.pref_health, 0) { startActivity(Intents.permissionHealth(this)) }
        textRow(R.string.app_license)
    }

    /** Requests one fix and repaints the location rows without leaving the settings screen. */
    private fun requestLocationFix() {
        if (settings.locationMode != SettingsStore.MODE_GPS ||
            !LocationController.hasPermission(this) || isDestroyed
        ) {
            return
        }
        val callbackRequestId = locationRequestGate.next()
        activeLocationFixRequestId = callbackRequestId
        findingLocation = true
        locationStatus = getString(R.string.location_finding)
        rebuildSoon()
        LocationController.updatePosition(
            this, force = false, requestGate = locationRequestGate
        ) { position ->
            if (callbackRequestId != activeLocationFixRequestId ||
                settings.locationMode != SettingsStore.MODE_GPS || isFinishing || isDestroyed
            ) {
                return@updatePosition
            }
            activeLocationFixRequestId = 0L
            findingLocation = false
            locationStatus = if (position == null) getString(R.string.location_fix_failed) else null
            if (position != null) rearm()
            rebuildSoon()
        }
    }

    // ---- row builders ---------------------------------------------------------------------------

    private fun section(titleRes: Int) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_section, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.section_title).setText(titleRes)
        binding.settingsContainer.addView(view)
    }

    private fun valueRow(
        titleRes: Int,
        value: Any?,
        indent: Boolean = false,
        onClick: () -> Unit
    ) {
        val view = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_value, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.setting_title).setText(titleRes)
        view.findViewById<TextView>(R.id.setting_value).text = value?.toString() ?: "—"
        if (indent) {
            val edge = (20 * resources.displayMetrics.density).toInt()
            view.setPadding(edge, view.paddingTop, view.paddingRight, view.paddingBottom)
        }
        view.setOnClickListener { onClick() }
        binding.settingsContainer.addView(view)
    }

    private fun textRow(textRes: Int) {
        val view = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_text, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.setting_text).setText(textRes)
        binding.settingsContainer.addView(view)
    }

    private fun switchRow(
        titleRes: Int,
        checked: Boolean,
        value: String? = null,
        onChange: (Boolean) -> Unit
    ) {
        val view = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_switch, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.setting_title).setText(titleRes)
        if (value != null) {
            view.findViewById<TextView>(R.id.setting_value).apply {
                text = value
                visibility = View.VISIBLE
            }
        }
        val toggle = view.findViewById<SwitchCompat>(R.id.setting_switch)
        toggle.isChecked = checked
        toggle.setOnCheckedChangeListener { _: CompoundButton, on -> onChange(on) }
        view.setOnClickListener { toggle.toggle() }
        binding.settingsContainer.addView(view)
    }

    private fun stepperRow(titleRes: Int, value: Int, min: Int, max: Int, step: Int, onChange: (Int) -> Unit) {
        val view = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_stepper, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.setting_title).setText(titleRes)
        val label = view.findViewById<TextView>(R.id.stepper_value)
        val down = view.findViewById<View>(R.id.stepper_down)
        val up = view.findViewById<View>(R.id.stepper_up)
        down.contentDescription = getString(R.string.stepper_decrease)
        up.contentDescription = getString(R.string.stepper_increase)
        var current = value
        // "3" and "+" are separate tokens to the bidi algorithm, so "+5" in an RTL paragraph can
        // render as "5+" - which reads as a minus. The resource owns the order instead of string
        // concatenation doing it, and the Persian variant isolates the whole run.
        fun show() {
            label.text = if (current > 0) getString(R.string.stepper_positive, current) else current.toString()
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
        val view = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_slider, binding.settingsContainer, false)
        view.findViewById<TextView>(R.id.setting_title).setText(titleRes)
        val label = view.findViewById<TextView>(R.id.slider_value)
        val bar = view.findViewById<SeekBar>(R.id.setting_slider)
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        bar.max = max
        bar.progress = if (initial < 0f) max else (initial * max).toInt().coerceIn(0, max)
        label.text = if (initial < 0f) getString(R.string.volume_device)
        else getString(R.string.percent_value, (initial * 100).toInt())
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar?, progress: Int, fromUser: Boolean) {
                val ratio = progress.toFloat() / max
                label.text = getString(R.string.volume_percent, progress)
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
        val labels = ids.map { getString(CalculationMethod.labelRes(it)) }.toTypedArray()
        val current = ids.indexOf(settings.methodId).coerceAtLeast(0)
        singleChoice(R.string.pref_method, labels, current) { which ->
            settings.methodId = ids[which]
            rearm()
            rebuildSoon()
        }
    }

    private fun pickAsr() {
        val values = ShadowFactor.values()
        singleChoice(R.string.pref_asr, arrayOf(getString(R.string.asr_standard), getString(R.string.asr_hanafi)),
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
                if (it == 0) getString(R.string.none)
                else getString(R.string.minutes_value, it)
            }.toTypedArray(),
            options.indexOf(settings.preReminderMinutes(prayer)).coerceAtLeast(0)
        ) { which ->
            settings.setPreReminderMinutes(prayer, options[which])
            rearm()
        }
    }

    private fun pickDuration() {
        val options = intArrayOf(60, 120, 180, 240, 300, 420, 600)
        singleChoice(R.string.pref_adhan_length,
            options.map { getString(R.string.seconds_value, it) }.toTypedArray(),
            options.indexOf(settings.adhanDurationSeconds).coerceAtLeast(0)) { which ->
            settings.adhanDurationSeconds = options[which]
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
     * Per-prayer sound choice. The system ringtone picker and the document picker are used instead of
     * a custom file browser: both already exist on every Android build and both persist read access
     * for us, which is the part that is easy to get wrong.
     */
    private fun pickSound(prayer: Prayer) {
        val stored = settings.soundFor(prayer)
        val options = ArrayList<Pair<String, SoundSpec?>>()
        for (spec in SoundSpec.bundledOptions) options += soundName(spec) to spec
        options += getString(R.string.sound_ringtone_picker) to null
        options += getString(R.string.sound_file_picker) to null
        val labels = options.map { it.first }.toTypedArray()
        val current = options.indexOfFirst { it.second == stored }.coerceAtLeast(0)
        singleChoice(R.string.pref_sound, labels, current) { which ->
            val chosen = options[which].second
            soundTargetPrayer = prayer
            soundUsesDocument = which == options.size - 1
            when {
                chosen != null -> {
                    settings.setSoundFor(prayer, chosen)
                    if (!player.preview(
                            chosen,
                            5,
                            settings.volume,
                            onError = ::showSoundPlayFailed
                        )
                    ) {
                        showSoundPlayFailed()
                    }
                    rebuildSoon()
                }
                soundUsesDocument -> launchSafely(documentPickerIntent())
                else -> launchSafely(ringtonePickerIntent())
            }
        }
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
        runCatching { soundPicker.launch(intent) }
            .onFailure { android.util.Log.w("Settings", "system sound picker unavailable", it) }
    }

    private val soundPicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val prayer = soundTargetPrayer ?: return@registerForActivityResult
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val picked = result.data?.let { data ->
           @Suppress("DEPRECATION")
            data.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                ?: data.data
        }
        if (picked == null) return@registerForActivityResult
        persistSound(prayer, picked)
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
        contentResolver.takePersistableUriPermission(
            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
        true
    }.getOrDefault(false)

    private var soundTargetPrayer: Prayer? = null
    private var soundUsesDocument = false

    private fun pickLanguage() {
        val tags = App.languageTags()
        singleChoice(R.string.pref_language,
            tags.map { getString(it.second) }.toTypedArray(),
            tags.indexOfFirst { it.first == settings.languageTag }.coerceAtLeast(0)) { which ->
            settings.languageTag = tags[which].first
            // setApplicationLocales was tried first and failed silently on this device: AppCompat
            // only restarts Activities for apps targeting API 33+, so the screen kept the old
            // language while the system per-app locale setting claimed the new one.
            (application as App).onLanguageChanged()
        }
    }

    private fun pickTheme() {
        singleChoice(R.string.pref_theme,
            arrayOf(getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark)),
            settings.darkMode) { which ->
            settings.darkMode = which
            // recreate() alone re-inflates against the old night mode, so the mode has to be applied
            // first or the choice would only land on the next cold start.
            (application as App).applyThemeMode()
            recreate()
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
            fontFamilyKeys.map { getString(fontFamilyLabelRes(it)) }.toTypedArray(),
            current) { which ->
            settings.fontFamily = fontFamilyKeys[which]
            // The whole app draws its text through the chosen typeface, so every open screen has to
            // be rebuilt; recreating this activity alone would leave the rest on the old font.
            (application as App).onFontChanged()
        }
    }

    private fun pickFontSize() {
        val current = fontSizeValues.indexOf(settings.fontSize).coerceAtLeast(0)
        singleChoice(R.string.pref_font_size,
            fontSizeValues.map { getString(fontSizeLabelRes(it)) }.toTypedArray(),
            current) { which ->
            settings.fontSize = fontSizeValues[which]
            (application as App).onFontChanged()
        }
    }

    private fun singleChoice(titleRes: Int, items: Array<String>, current: Int, onPick: (Int) -> Unit): Dialog =
        AlertDialog.Builder(this)
            .setTitle(titleRes)
            .setSingleChoiceItems(items, current) { dialog, which ->
                onPick(which)
                dialog.dismiss()
                // Every row shows a computed value, so any choice can change what another row reads.
                binding.settingsContainer.post { build() }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()

    /** Rows show computed text, so a change to one preference must repaint the others. */
    private fun rebuildSoon() {
        binding.settingsContainer.post { build() }
    }

    // ---- labels ---------------------------------------------------------------------------------

    private fun showSoundPlayFailed() {
        Toast.makeText(this, R.string.sound_play_failed, Toast.LENGTH_SHORT).show()
    }

    private fun asrLabel() = getString(
        if (settings.shadowFactor == ShadowFactor.HANAFI) R.string.asr_hanafi else R.string.asr_standard
    )

    private fun reminderLabel(prayer: Prayer): String {
        val minutes = settings.preReminderMinutes(prayer)
        return if (minutes == 0) getString(R.string.none)
        else getString(R.string.minutes_value, minutes)
    }

    private fun soundLabel(prayer: Prayer) = soundName(settings.soundFor(prayer))

    private fun soundName(spec: SoundSpec): String {
        if (spec.value.startsWith("azan_sib_")) {
            val index = SoundSpec.sibIndex(spec.value) ?: return getString(R.string.sound_custom)
            return getString(
                R.string.sound_azan_sib_number,
                TimeFormat.number(index, App.locale())
            )
        }
        return getString(
            when (spec) {
                SoundSpec.BUNDLED_ADHAN -> R.string.sound_adhan
                SoundSpec.BUNDLED_AZAN_QATAR -> R.string.sound_azan_qatar
                SoundSpec.BUNDLED_AZAN_SURAIHI -> R.string.sound_azan_suraihi
                SoundSpec.BUNDLED_AZAN_FOUAD -> R.string.sound_azan_fouad
                SoundSpec.BUNDLED_AZAN_HARAK -> R.string.sound_azan_harak
                SoundSpec.BUNDLED_AZAN_01 -> R.string.sound_azan_01
                SoundSpec.BUNDLED_AZAN_02 -> R.string.sound_azan_02
                SoundSpec.BUNDLED_AZAN_03 -> R.string.sound_azan_03
                SoundSpec.BUNDLED_AZAN_04 -> R.string.sound_azan_04
                SoundSpec.BUNDLED_AZAN_05 -> R.string.sound_azan_05
                SoundSpec.BUNDLED_AZAN_06 -> R.string.sound_azan_06
                SoundSpec.BUNDLED_AZAN_07 -> R.string.sound_azan_07
                SoundSpec.BUNDLED_AZAN_08 -> R.string.sound_azan_08
                SoundSpec.BUNDLED_AZAN_09 -> R.string.sound_azan_09
                SoundSpec.BUNDLED_AZAN_10 -> R.string.sound_azan_10
                SoundSpec.BUNDLED_AZAN_11 -> R.string.sound_azan_11
                SoundSpec.BUNDLED_AZAN_12 -> R.string.sound_azan_12
                SoundSpec.BUNDLED_CHIME -> R.string.sound_chime
                SoundSpec.BUNDLED_BEEP -> R.string.sound_beep
                SoundSpec.SILENT -> R.string.sound_silent
                else -> R.string.sound_custom
            }
        )
    }

    private fun launchModeLabel() = launchModeName(modeFromPreference())

    private fun launchModeName(mode: AdhanDisplayMode) = getString(
        when (mode) {
            AdhanDisplayMode.FULL_SCREEN_INTENT -> R.string.launch_full_screen
            AdhanDisplayMode.HEADS_UP -> R.string.launch_heads_up
            AdhanDisplayMode.NOTIFICATION_ONLY -> R.string.launch_notification_only
        }
    )

    private fun modeFromPreference(): AdhanDisplayMode = runCatching {
        AdhanLaunchPlanner.plan(this, OverlayAccess.canDrawOverlays(this))
    }.getOrDefault(AdhanDisplayMode.HEADS_UP)

    private fun languageLabel() = getString(
        App.languageTags().firstOrNull { it.first == settings.languageTag }?.second
            ?: R.string.language_system
    )

    private fun styleLabel() = getString(
        when (settings.skin) {
            "skeuo" -> R.string.style_skeuo
            "neumo" -> R.string.style_neumo
            "clay" -> R.string.style_clay
            "minimal" -> R.string.style_minimal
            "maximal" -> R.string.style_maximal
            "brutal" -> R.string.style_brutal
            "liquid" -> R.string.style_liquid
            else -> R.string.style_glass
        }
    )

    private fun layoutLabel() = getString(
        when (settings.layoutStyle) {
            SettingsStore.LAYOUT_MINIMAL -> R.string.layout_minimal
            SettingsStore.LAYOUT_CELESTIAL -> R.string.layout_celestial
            else -> R.string.layout_arc
        }
    )

    private fun themeLabel() = getString(
        when (settings.darkMode) {
            1 -> R.string.theme_light
            2 -> R.string.theme_dark
            else -> R.string.theme_system
        }
    )

    /** An unknown stored value falls back to the device font, which is what the store also does. */
    private fun fontFamilyLabel() = getString(fontFamilyLabelRes(settings.fontFamily))

    private fun fontFamilyLabelRes(key: String) = when (key) {
        "vazir" -> R.string.font_vazir
        "sahel" -> R.string.font_sahel
        "shabnam" -> R.string.font_shabnam
        "samim" -> R.string.font_samim
        "gandom" -> R.string.font_gandom
        else -> R.string.font_default
    }

    private fun fontSizeLabel() = getString(fontSizeLabelRes(settings.fontSize))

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
        if (settings.overlayTickerEnabled && OverlayAccess.canDrawOverlays(this)) {
            OverlayService.show(this)
        } else {
            OverlayService.hide(this)
        }
    }

    private fun rearm() {
        AlarmScheduler.rescheduleAll(this, "settings")
    }

    private companion object {
        const val STATE_FINDING_LOCATION = "findingLocation"
        const val STATE_LOCATION_PERMISSION_REQUEST_ID = "locationPermissionRequestId"
        val LOCATION_PERMISSIONS = arrayOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}
