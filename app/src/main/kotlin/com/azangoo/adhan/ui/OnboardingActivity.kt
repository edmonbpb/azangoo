package com.azangoo.adhan.ui

import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.data.City
import com.azangoo.adhan.data.CityRepository
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.LocationPermissionRequestState
import com.azangoo.adhan.data.LocationPermissionResult
import com.azangoo.adhan.data.LocationRequestGate
import com.azangoo.adhan.data.PersianText
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.data.OnboardingGate
import com.azangoo.adhan.databinding.ActivityOnboardingBinding
import com.azangoo.adhan.notif.Notifier
import com.azangoo.adhan.overlay.OverlayAccess

/**
 * The single-wizard onboarding flow for a fresh install: city, permissions, clock, then a welcome
 * splash that leads to the main screen.
 *
 * One activity, three include layouts in a [android.widget.FrameLayout]; only the current step is
 * visible. The step index is kept in [`onSaveInstanceState`] and re-derived from persisted facts on
 * create, so rotation and process death stay safe. A user who closes the app mid-flow is treated as
 * a fresh install again on the next launch, because [onboardingVersion] is only written at the very
 * end.
 */
class OnboardingActivity : LocalizedActivity() {

    private lateinit var binding: ActivityOnboardingBinding
    private lateinit var cities: CityRepository
    private lateinit var settings: SettingsStore

    private val handler = Handler(Looper.getMainLooper())

    // ---- location step state -----------------------------------------------------------------------
    private val locationGate = LocationRequestGate()
    private val locationPermissionState = LocationPermissionRequestState()
    private var locationPermissionRequestId = 0L
    private var activeFixRequestId = 0L
    private var findingLocation = false

    /**
     * Whether the system dialog has already been shown once this screen. A second request after a
     * permanent denial would never appear, so the rows open the app's settings screen instead.
     */
    private var locationPermissionAsked = false
    private var notificationAsked = false

    /** The country the user most recently picked; country step gates the city step. */
    private var selectedCountryCode: String? = null
    private var currentCountryCities: List<City> = emptyList()

    /** The not-yet-confirmed GPS suggestion and its zone, kept in memory only. */
    private var pendingGps: City? = null
    private var pendingZoneId = ""

    /** Back goes to the previous step, or finishes on the country/city step. */
    private val backCallback = object : androidx.activity.OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            onBack()
        }
    }

    /** One-shot so a double tap / double onResume can never repeat the completion block. */
    private var completed = false
    private var step = STEP_LOCATION

    private val askLocationPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it } && LocationController.hasPermission(this)
        when (locationPermissionState.result(locationPermissionRequestId, granted)) {
            LocationPermissionResult.CURRENT_GRANTED -> {
                locationPermissionRequestId = 0L
                // A grant on the permissions step only lights up its row. Starting a fix there
                // would write a "location failed" message into the hidden location step.
                if (step == STEP_LOCATION) startLocationFix() else renderPermissions()
            }
            LocationPermissionResult.CURRENT_DENIED -> {
                locationPermissionRequestId = 0L
                activeFixRequestId = 0L
                locationGate.next()
                abandonLocationAttempt()
                if (step == STEP_LOCATION) {
                    binding.includeLocation.textLocationStatus.text =
                        getString(R.string.location_permission_needed)
                } else {
                    renderPermissions()
                }
            }
            LocationPermissionResult.STALE -> Unit
        }
    }

    private val askPostNotifications = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // Re-draw the row so "Needed" turns into "Granted" the moment the user answers.
        if (step == STEP_PERMISSIONS) renderPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        cities = CityRepository.get(this)
        settings = SettingsStore.get(this)

        binding.buttonBack.setOnClickListener { onBack() }
        onBackPressedDispatcher.addCallback(this, backCallback)

        val restoredStep = savedInstanceState?.getInt(STATE_STEP, -1) ?: -1
        step = if (restoredStep in 0..STEP_CLOCK) {
            restoredStep
        } else if (settings.hasCoordinates) {
            STEP_PERMISSIONS
        } else {
            STEP_LOCATION
        }

        // Restore a mid-flight permission request across rotation if one was in progress. The
        // location *fix* is deliberately not restored: its callback belongs to the destroyed
        // instance and returns early, so keeping the flag would leave the GPS button dead.
        if (savedInstanceState != null) {
            locationPermissionRequestId =
                savedInstanceState.getLong(STATE_LOCATION_PERMISSION_REQUEST_ID, 0L)
            if (locationPermissionRequestId != 0L) {
                locationPermissionState.begin(locationPermissionRequestId)
                locationGate.advanceTo(locationPermissionRequestId)
            }
            // The mode to fall back to must survive rotation too: a denied dialog answered after a
            // recreate still has to undo the optimistic GPS switch, or the app sits in GPS mode
            // with no coordinates and the wizard's Next never enables.
            previousLocationMode = savedInstanceState.getString(STATE_PREVIOUS_LOCATION_MODE)
            locationPermissionAsked = savedInstanceState.getBoolean(STATE_LOCATION_ASKED, false)
            notificationAsked = savedInstanceState.getBoolean(STATE_NOTIFICATION_ASKED, false)
        }

        setupLocationStep()
        setupPermissionsStep()
        setupClockStep()
        // A language or night-mode switch recreates the screen; without this the user is thrown
        // back to the country list from the middle of picking a city. Restored before goToStep so
        // the country list is never built just to be hidden again.
        val restoredCountry = savedInstanceState?.getString(STATE_COUNTRY_CODE)
        if (step == STEP_LOCATION && !restoredCountry.isNullOrEmpty()) selectCountry(restoredCountry)
        goToStep(step, fromState = false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(STATE_STEP, step)
        outState.putLong(STATE_LOCATION_PERMISSION_REQUEST_ID, locationPermissionRequestId)
        outState.putString(STATE_COUNTRY_CODE, selectedCountryCode)
        previousLocationMode?.let { outState.putString(STATE_PREVIOUS_LOCATION_MODE, it) }
        outState.putBoolean(STATE_LOCATION_ASKED, locationPermissionAsked)
        outState.putBoolean(STATE_NOTIFICATION_ASKED, notificationAsked)
        super.onSaveInstanceState(outState)
    }

    // ---- step navigation ---------------------------------------------------------------------------

    private fun onBack() {
        // Inside step 0 the country list and the city list are two halves of one screen; Back
        // closes the city half first rather than quitting the wizard from behind a panel the user
        // may simply want to change their country in.
        if (step == STEP_LOCATION && binding.includeLocation.cityPanel.isVisible) {
            binding.includeLocation.cityPanel.visibility = View.GONE
            binding.includeLocation.countryPanel.visibility = View.VISIBLE
            selectedCountryCode = null
            currentCountryCities = emptyList()
            binding.includeLocation.editCitySearch.text.clear()
            renderCountryFiltered(binding.includeLocation.editCountrySearch.text?.toString().orEmpty())
        } else if (step == STEP_LOCATION) {
            finish()
        } else {
            goToStep(step - 1, fromState = false)
        }
    }

    private fun goToStep(target: Int, fromState: Boolean) {
        step = target
        binding.includeLocation.root.visibility =
            if (target == STEP_LOCATION) View.VISIBLE else View.GONE
        binding.includePermissions.root.visibility =
            if (target == STEP_PERMISSIONS) View.VISIBLE else View.GONE
        binding.includeClock.root.visibility =
            if (target == STEP_CLOCK) View.VISIBLE else View.GONE

        binding.stepTitle.text = when (target) {
            STEP_LOCATION -> getString(R.string.onboarding_location_title)
            STEP_PERMISSIONS -> getString(R.string.onboarding_permissions_title)
            else -> getString(R.string.onboarding_clock_title)
        }
        renderDots(target)
        if (target == STEP_CLOCK) refreshClockStep()
        if (target == STEP_PERMISSIONS) renderPermissions()
        if (target == STEP_LOCATION) restoreLocationConfirmation()
        if (target == STEP_LOCATION && !fromState && selectedCountryCode == null) {
            renderCountryFiltered("")
        }
    }

    /** Three decorative dots; the active one is emphasised in code. */
    private fun renderDots(active: Int) {
        val host = binding.stepDots
        host.removeAllViews()
        val activeColor = themedColor(R.attr.azToolbarInk)
        val dotColor = themedColor(android.R.attr.textColorSecondary)
        // The bullets mean "step N of three" to a sighted user; to TalkBack three anonymous dots
        // would be read as three bullet characters. The group carries the sentence instead, and
        // the dots themselves stay out of the reading order. Digits follow the locale, like every
        // other number in the app.
        val locale = resources.configuration.locales[0]
        host.contentDescription = getString(
            R.string.onboarding_step_of,
            com.azangoo.adhan.util.TimeFormat.number(active + 1, locale),
            com.azangoo.adhan.util.TimeFormat.number(STEP_COUNT, locale)
        )
        for (i in 0 until STEP_COUNT) {
            host.addView(TextView(this).apply {
                text = "•"
                textSize = 20f
                setTextColor(if (i == active) activeColor else dotColor)
                setPadding(textPadding, 0, textPadding, 0)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
        }
    }

    // ---- step 0: country + city --------------------------------------------------------------------

    private fun setupLocationStep() {
        val inc = binding.includeLocation
        inc.buttonUseMyLocation.setOnClickListener { useDeviceLocation() }
        inc.buttonConfirmCity.setOnClickListener { confirmGpsSuggestion() }
        inc.buttonNextLocation.setOnClickListener { goToStep(STEP_PERMISSIONS, fromState = false) }
        inc.editCountrySearch.addTextChangedListener(countryWatcher())
        inc.editCitySearch.addTextChangedListener(cityWatcher())
    }

    /**
     * Keeps the location step usable across rotation / process death. A GPS suggestion lives only in
     * memory, so a freshly created screen never shows a dead Confirm button; if coordinates are
     * already stored (a city was confirmed before this create) Next is re-enabled so the user is
     * not stranded on a step whose data is already saved.
     */
    private fun restoreLocationConfirmation() {
        val inc = binding.includeLocation
        if (pendingGps == null) inc.buttonConfirmCity.isVisible = false
        if (settings.hasCoordinates) {
            inc.buttonNextLocation.isVisible = true
            inc.buttonNextLocation.isEnabled = true
            if (inc.textLocationStatus.text.isNullOrBlank()) {
                inc.textLocationStatus.text = getString(
                    R.string.onboarding_city_chosen,
                    settings.cityName.ifBlank { ScheduleRepository.get(this).positionLabel(this) }
                )
            }
        }
    }

    private fun countryWatcher() = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            // Debounced like the city box: re-filtering and re-inflating up to 244 rows on every
            // keystroke is visible lag on the 1 GB device this app targets.
            handler.removeCallbacks(countryFilter)
            val query = s?.toString().orEmpty().trim()
            countryFilterQuery = query
            handler.postDelayed(countryFilter, SEARCH_DELAY_MS)
        }
    }

    private var countryFilterQuery = ""
    private val countryFilter = Runnable { renderCountryFiltered(countryFilterQuery) }

    /** One row per country code, reused across filter passes instead of re-inflated. */
    private val countryRowCache = HashMap<String, View>()

    private fun renderCountryFiltered(query: String) {
        val inc = binding.includeLocation
        val folded = cities.foldedCountries()
        val foldedQuery = PersianText.fold(query)
        val matches = if (foldedQuery.isEmpty()) {
            folded.entries
        } else {
            folded.entries.filterIndexed { index, entry ->
                PersianText.matches(folded.foldedDisplay[index], foldedQuery) ||
                    PersianText.matches(folded.foldedLatin[index], foldedQuery) ||
                    PersianText.matches(folded.foldedPersian[index], foldedQuery) ||
                    entry.code.contains(foldedQuery, true)
            }
        }.take(COUNTRY_CAP)
        inc.textCountryEmpty.isVisible = matches.isEmpty()
        val host = inc.countryList
        host.removeAllViews()
        for (entry in matches) {
            host.addView(countryRow(entry.code, entry.name))
        }
    }

    private fun countryRow(code: String, name: String): View {
        // Each country row is inflated once and reused from this cache: 244 rows are built on the
        // first keystroke and on every filter pass, and re-inflating a three-line layout for a
        // one-line label was the heaviest thing this screen did on a 1 GB device. The label is set
        // on every render, so a language switch is reflected even though the view is reused.
        val row = countryRowCache.getOrPut(code) {
            LayoutInflater.from(this)
                .inflate(R.layout.item_onboarding_country, binding.includeLocation.countryList, false)
                .also { view -> view.setOnClickListener { selectCountry(code) } }
        }
        row.findViewById<TextView>(R.id.country_name).text = name
        (row.parent as? ViewGroup)?.removeView(row)
        return row
    }

    private fun selectCountry(code: String) {
        selectedCountryCode = code
        currentCountryCities = cities.byCountry(code)
        val inc = binding.includeLocation
        inc.countryPanel.visibility = View.GONE
        inc.cityPanel.visibility = View.VISIBLE
        inc.cityLabel.text = cityLabelFor(code)
        inc.editCitySearch.text.clear()
        renderCities("")
        // The country chosen may have been far down the 244-row list, so the scroll position carries
        // over and the city panel's search box opens off-screen. Bring the top of the step back.
        inc.locationScroll.scrollTo(0, 0)
    }

    private fun cityLabelFor(code: String): String {
        val entry = cities.countries().firstOrNull { it.code == code }
        return if (entry == null) {
            getString(R.string.onboarding_city_label)
        } else {
            getString(R.string.onboarding_city_of_country, entry.name)
        }
    }

    private fun cityWatcher() = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            // Only this box's own pending render is dropped. removeCallbacksAndMessages(null) here
            // used to cancel the country box's debounce as well, so typing a city right after a
            // country keystroke could silently leave the country list unfiltered.
            handler.removeCallbacks(cityFilter)
            val query = s?.toString().orEmpty().trim()
            cityFilterQuery = query
            handler.postDelayed(cityFilter, SEARCH_DELAY_MS)
        }
    }

    private var cityFilterQuery = ""
    private val cityFilter = Runnable { renderCities(cityFilterQuery) }

    private fun renderCities(query: String) {
        val inc = binding.includeLocation
        val folded = PersianText.fold(query)
        val results: List<City> = if (folded.isEmpty()) {
            currentCountryCities.take(SEARCH_CAP)
        } else {
            currentCountryCities.filter {
                PersianText.matches(it.name, folded) ||
                    (it.nameFa.isNotEmpty() && PersianText.matches(it.nameFa, folded))
            }.take(SEARCH_CAP)
        }
        inc.textCityEmpty.isVisible = results.isEmpty()
        val host = inc.cityList
        host.removeAllViews()
        for (city in results) host.addView(manualCityRow(city))
    }

    private fun manualCityRow(city: City): View {
        val row = LayoutInflater.from(this)
            .inflate(R.layout.item_city, binding.includeLocation.cityList, false)
        row.findViewById<TextView>(R.id.city_name).text = city.name
        row.findViewById<TextView>(R.id.city_tz).text = bidiWrap(city.timezoneId)
        val fa = city.nameFa.trim()
        row.findViewById<TextView>(R.id.city_country).text =
            if (fa.isEmpty()) city.country else "$fa - ${bidiWrap(city.country)}"
        row.setOnClickListener { chooseManual(city) }
        return row
    }

    /** Manual selection, mirroring CityPickerActivity.choose() but without onboarding/finish/reschedule. */
    private fun chooseManual(city: City) {
        locationGate.next()
        activeFixRequestId = 0L
        locationPermissionRequestId = 0L
        locationPermissionState.cancel()
        findingLocation = false
        clearPendingGps()
        settings.saveLocation(
            mode = SettingsStore.MODE_MANUAL,
            latitude = city.latitude,
            longitude = city.longitude,
            elevationMeters = city.elevation,
            cityName = city.name,
            countryName = city.country,
            timezoneId = city.timezoneId
        )
        binding.includeLocation.buttonNextLocation.isVisible = true
        binding.includeLocation.buttonNextLocation.isEnabled = true
        binding.includeLocation.textLocationStatus.text =
            getString(R.string.onboarding_city_chosen, displayCityName(city))
    }

    // ---- GPS suggestion ----------------------------------------------------------------------------

    private fun useDeviceLocation() {
        if (findingLocation) return
        // A permanently denied permission never shows the dialog again, so the button must not
        // switch to GPS mode and then sit there dead: send the user to the app's settings page.
        if (!LocationController.hasPermission(this) && locationPermissionBlocked()) {
            binding.includeLocation.textLocationStatus.text =
                getString(R.string.onboarding_location_permission_blocked)
            openAppSettings()
            return
        }
        // updatePosition only runs in GPS mode; select it before the fix. The fix persists the raw
        // coordinates itself, which is why confirm() below rewrites them from the accepted city.
        // The old mode is kept so a failed fix does not leave the app in GPS mode with no position.
        previousLocationMode = settings.locationMode
        settings.locationMode = SettingsStore.MODE_GPS
        if (LocationController.hasPermission(this)) {
            startLocationFix()
        } else {
            findingLocation = true
            binding.includeLocation.buttonUseMyLocation.isEnabled = false
            binding.includeLocation.textLocationStatus.text = getString(R.string.onboarding_location_finding)
            requestLocationPermission()
        }
    }

    /**
     * True once the system has stopped offering the location dialog: the permission was asked at
     * least once and the platform no longer offers a rationale prompt. Only then is the Settings
     * page the right target; before that, asking again is the correct behaviour.
     */
    private fun locationPermissionBlocked(): Boolean =
        locationPermissionAsked &&
            !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
                this, android.Manifest.permission.ACCESS_FINE_LOCATION
            )

    private fun requestLocationPermission() {
        if (locationPermissionBlocked()) {
            // The dialog cannot appear again. Put the optimistic GPS switch back and re-arm the
            // button before sending the user to Settings, or they return to a dead screen.
            abandonLocationAttempt()
            binding.includeLocation.textLocationStatus.text =
                getString(R.string.onboarding_location_permission_blocked)
            openAppSettings()
            return
        }
        locationPermissionAsked = true
        locationPermissionRequestId = locationGate.next()
        locationPermissionState.begin(locationPermissionRequestId)
        askLocationPermissions.launch(LOCATION_PERMISSIONS)
    }

    /**
     * The app's own detail page, with the "open this one screen" intents as a fallback. Every
     * permission row lands somewhere useful even on a ROM that refuses a deep link; if even this
     * fails, the user is told where to go by hand instead of being left on a silent tap.
     */
    private fun openAppSettings() {
        val opened = runCatching { startActivity(OverlayAccess.overlayScreenSettingsIntent(this)) }.isSuccess
        if (!opened) {
            val message = getString(R.string.onboarding_open_settings_manually)
            if (step == STEP_LOCATION) {
                binding.includeLocation.textLocationStatus.text = message
            } else {
                android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * A permission row's tap. A ROM may reject the exact settings intent (no such activity, or a
     * "not an effective intent" on newer releases); then the app's own page is opened, so a tapped
     * row is never a dead end.
     */
    private fun launchOrSettings(intent: android.content.Intent) {
        val opened = runCatching { startActivity(intent) }.isSuccess
        if (!opened) openAppSettings()
    }

    private var previousLocationMode: String? = null

    /** Undo the optimistic mode switch when no usable fix arrived. Never touches a real fix. */
    private fun abandonLocationAttempt() {
        // Also restores when coordinates already exist: the user picked their city by hand and the
        // GPS attempt failed, so the app must not drift back into auto-detect behind their back.
        previousLocationMode?.let { settings.locationMode = it }
        previousLocationMode = null
        findingLocation = false
        if (step == STEP_LOCATION) {
            binding.includeLocation.buttonUseMyLocation.isEnabled = true
        }
    }

    private fun startLocationFix() {
        if (!LocationController.hasPermission(this) || isDestroyed) return
        findingLocation = true
        binding.includeLocation.buttonUseMyLocation.isEnabled = false
        binding.includeLocation.textLocationStatus.text = getString(R.string.onboarding_location_finding)
        val callbackRequestId = locationGate.next()
        activeFixRequestId = callbackRequestId
        LocationController.updatePosition(this, force = true, requestGate = locationGate) { position ->
            if (callbackRequestId != activeFixRequestId || isFinishing || isDestroyed) {
                return@updatePosition
            }
            activeFixRequestId = 0L
            binding.includeLocation.buttonUseMyLocation.isEnabled = true
            findingLocation = false
            if (position == null) {
                abandonLocationAttempt()
                binding.includeLocation.textLocationStatus.text =
                    getString(R.string.location_fix_failed)
                return@updatePosition
            }
            val nearby = runCatching {
                cities.nearest(position.coordinates, limit = 1).firstOrNull()
            }.getOrNull()
            if (nearby == null) {
                abandonLocationAttempt()
                binding.includeLocation.textLocationStatus.text =
                    getString(R.string.location_fix_failed)
                return@updatePosition
            }
            // The raw fix is already stored, so the optimistic mode switch now stands.
            previousLocationMode = null
            // Held in memory only until the user confirms; no extra settings writes happen here
            // beyond those the mandatory updatePosition() already performed for the raw fix.
            pendingGps = nearby
            pendingZoneId = position.timezoneId
            binding.includeLocation.textLocationStatus.text =
                getString(R.string.onboarding_city_suggested, displayCityName(nearby))
            binding.includeLocation.buttonConfirmCity.isVisible = true
        }
    }

    private fun confirmGpsSuggestion() {
        val city = pendingGps ?: return
        // Confirm writes all six location fields exactly like CityPickerActivity.choose(), so the
        // accepted city - not the raw fix - is what the schedule is based on. The zone falls back to
        // the fix's own zone when the matched city has none.
        settings.saveLocation(
            mode = SettingsStore.MODE_GPS,
            latitude = city.latitude,
            longitude = city.longitude,
            elevationMeters = city.elevation,
            cityName = city.name,
            countryName = city.country,
            timezoneId = if (city.timezoneId.isNotBlank()) city.timezoneId else pendingZoneId
        )
        clearPendingGps()
        binding.includeLocation.buttonConfirmCity.isVisible = false
        binding.includeLocation.textLocationStatus.text =
            getString(R.string.onboarding_city_chosen, displayCityName(city))
        binding.includeLocation.buttonNextLocation.isVisible = true
        binding.includeLocation.buttonNextLocation.isEnabled = true
    }

    private fun clearPendingGps() {
        pendingGps = null
        pendingZoneId = ""
        binding.includeLocation.buttonConfirmCity.isVisible = false
    }

    private fun displayCityName(city: City): String {
        val fa = city.nameFa.trim()
        if (fa.isEmpty()) return city.name
        return "$fa (${bidiWrap(city.name)})"
    }

    /**
     * Isolates a Latin run inside Persian prose. The time-zone id and the Latin country name both
     * sit at the end of an RTL line, where the trailing bracket or dash otherwise jumps to the
     * wrong side and the whole line reorders.
     */
    private fun bidiWrap(latin: String): String =
        androidx.core.text.BidiFormatter.getInstance(resources.configuration.locales[0])
            .unicodeWrap(latin)

    // ---- step 1: permissions -----------------------------------------------------------------------

    private fun setupPermissionsStep() {
        binding.includePermissions.buttonNextPermissions.setOnClickListener {
            goToStep(STEP_CLOCK, fromState = false)
        }
    }

    private fun renderPermissions() {
        val inc = binding.includePermissions
        val rows = permissionRows()
        inc.permissionList.removeAllViews()
        for (row in rows) inc.permissionList.addView(row)
    }

    private fun permissionRows(): List<View> {
        val rows = ArrayList<View>()
        val notificationsRow = permissionRow(
            R.string.health_card_notifications,
            Notifier.canPostNotifications(this),
            fixLabelRes = if (manualNotifCardNeeded()) R.string.onboarding_notif_manual_action else null
        ) { requestNotifications() }
        rows.add(notificationsRow)
        if (manualNotifCardNeeded()) {
            rows.add(manualNotifCard())
        }
        if (Build.VERSION.SDK_INT >= 31) {
            rows.add(permissionRow(
                R.string.health_card_exact_alarms, OverlayAccess.canScheduleExactAlarms(this)
            ) { launchOrSettings(OverlayAccess.requestExactAlarmSettings(this)) })
        }
        rows.add(permissionRow(
            R.string.health_card_battery, OverlayAccess.isIgnoringBatteryOptimizations(this)
        ) { launchOrSettings(OverlayAccess.requestIgnoringBatteryOptimizations(this)) })
        rows.add(permissionRow(
            R.string.health_card_full_screen, OverlayAccess.hasFullScreenIntentAccess(this)
        ) { launchOrSettings(OverlayAccess.fullScreenIntentSettingsIntent(this)) })
        rows.add(permissionRow(
            R.string.health_card_overlay, OverlayAccess.canDrawOverlays(this)
        ) { launchOrSettings(OverlayAccess.requestOverlayIntent(this)) })
        rows.add(permissionRow(
            R.string.health_card_location,
            LocationController.hasPermission(this),
            optional = true
        ) { requestLocationPermission() })
        return rows
    }

    private fun permissionRow(
        titleRes: Int,
        ok: Boolean,
        optional: Boolean = false,
        fixLabelRes: Int? = null,
        action: () -> Unit
    ): View {
        val view = LayoutInflater.from(this)
            .inflate(R.layout.item_health, binding.includePermissions.permissionList, false)
        view.findViewById<TextView>(R.id.health_title).setText(titleRes)
        val status = view.findViewById<TextView>(R.id.health_status)
        status.setText(
            when {
                ok -> R.string.onboarding_perm_granted
                optional -> R.string.onboarding_perm_location_optional
                else -> R.string.onboarding_perm_missing
            }
        )
        status.setTextColor(
            ContextCompat.getColor(this, if (ok) R.color.ok_green else R.color.warn_red)
        )
        val fix = view.findViewById<TextView>(R.id.health_fix)
        // A granted row opens Settings only to change something; labelling it "Enable" there is a
        // lie about what the tap does. A caller can also override the label entirely (the manual
        // notifications card replaces "Enable" with its own call to action).
        fix.setText(fixLabelRes ?: (if (ok) R.string.onboarding_perm_open else R.string.onboarding_perm_enable))
        fix.setOnClickListener { action() }
        return view
    }

    /**
     * True when this build (target 29) sees Android 13+ but POST_NOTIFICATIONS is not granted. The
     * system auto-prompt does not appear for a legacy-target build, so the only working route is a
     * highlighted card that sends the user to the app's notification settings by hand.
     */
    private fun manualNotifCardNeeded(): Boolean =
        Build.VERSION.SDK_INT >= 33 &&
            applicationInfo.targetSdkVersion < 33 &&
            !Notifier.canPostNotifications(this)

    /** The explanatory card shown under the notifications row when [manualNotifCardNeeded]. */
    private fun manualNotifCard(): View {
        val view = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_text, binding.includePermissions.permissionList, false)
        view.findViewById<TextView>(R.id.setting_text).apply {
            text = getString(R.string.onboarding_notif_manual_title) + "\n" +
                getString(R.string.onboarding_notif_manual_body)
            setTextColor(ContextCompat.getColor(this@OnboardingActivity, R.color.warn_red))
        }
        return view
    }

    private fun requestNotifications() {
        // A POST_NOTIFICATIONS dialog only exists for apps targeting 33+. This build targets 29, so
        // on Android 13+ the request is silently dropped - measured 2026-12-07 on Android 16, where
        // the tap left no `user-set` flag on the permission. The system's own auto-prompt for legacy
        // targets also never appeared, so Settings is the only route that actually works here.
        val canShowDialog = Build.VERSION.SDK_INT >= 33 && applicationInfo.targetSdkVersion >= 33
        if (canShowDialog && !notificationAsked && !Notifier.canPostNotifications(this)) {
            notificationAsked = true
            askPostNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchOrSettings(OverlayAccess.notificationSettings(this))
        }
    }

    // ---- step 2: clock -----------------------------------------------------------------------------

    private fun setupClockStep() {
        binding.includeClock.buttonNextClock.setOnClickListener { finishWithWelcome() }
    }

    private fun refreshClockStep() {
        val inc = binding.includeClock
        val card = ClockNoticeCardBuilder.build(this, ScheduleRepository.get(this), settings)
        if (!card.visible) {
            inc.textClockStatus.isVisible = true
            inc.textClockStatus.text = getString(R.string.onboarding_clock_ok)
            inc.textClockStatus.setTextColor(ContextCompat.getColor(this, R.color.ok_green))
            inc.textClockTitle.isVisible = false
            inc.textClockBody.isVisible = false
            inc.textClockSteps.isVisible = false
            inc.buttonClockOpen.isVisible = false
            // "Not now, take me forward" reads like a warning; with the clock correct, the action
            // is simply finishing the wizard.
            inc.buttonNextClock.setText(R.string.onboarding_continue)
        } else {
            inc.buttonNextClock.setText(R.string.onboarding_clock_skip)
            inc.textClockStatus.isVisible = false
            inc.textClockTitle.isVisible = true
            inc.textClockTitle.text = card.title
            inc.textClockBody.isVisible = true
            inc.textClockBody.text = card.body
            if (card.steps == null) {
                inc.textClockSteps.isVisible = false
            } else {
                inc.textClockSteps.isVisible = true
                inc.textClockSteps.text = card.steps
            }
            inc.buttonClockOpen.isVisible = true
            inc.buttonClockOpen.text = card.buttonLabel
            inc.buttonClockOpen.setOnClickListener { ClockSettings.open(this) }
        }
    }

    // ---- lifecycle ---------------------------------------------------------------------------------

    override fun onResume() {
        super.onResume()
        // Re-read permissions and the clock when returning from a system Settings screen.
        if (step == STEP_PERMISSIONS) renderPermissions()
        if (step == STEP_CLOCK) refreshClockStep()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ---- completion --------------------------------------------------------------------------------

    private fun finishWithWelcome() {
        if (completed) return
        completed = true
        settings.onboardingDone = settings.hasCoordinates
        // The version is the "wizard completed" marker, and completing the wizard has no meaning
        // without a location: fixing that would only send a no-position install back into a wizard
        // where it has nothing to accept, and StorageGate would not even have entered Main. So the
        // version (and the fresh-confirm clear that rides on it) are written only when coordinates
        // exist; otherwise the install stays "not onboarded" for the next launch to retry.
        if (settings.hasCoordinates) {
            settings.onboardingVersion = OnboardingGate.CURRENT
            // Cleared on success so the flag keeps meaning "this install was fresh and has not finished
            // the wizard yet". Left set, a future CURRENT bump would re-run the wizard for every
            // already-onboarded user.
            settings.freshInstallConfirmed = false
            AlarmScheduler.rescheduleAll(this, "onboarding")
        }
        startActivity(Intents.welcomeSplash(this))
        finish()
    }

    private fun themedColor(attr: Int): Int = runCatching {
        val value = android.util.TypedValue()
        theme.resolveAttribute(attr, value, true)
        value.data
    }.getOrDefault(ContextCompat.getColor(this, R.color.ok_green))

    private val textPadding: Int get() = (8 * resources.displayMetrics.density).toInt()

    private companion object {
        const val STEP_LOCATION = 0
        const val STEP_PERMISSIONS = 1
        const val STEP_CLOCK = 2
        const val STEP_COUNT = 3
        // 244 countries are all shown; only search results are capped, and only as a guard.
        const val COUNTRY_CAP = 300
        const val SEARCH_CAP = 120
        const val SEARCH_DELAY_MS = 220L
        const val STATE_STEP = "step"
        const val STATE_LOCATION_PERMISSION_REQUEST_ID = "locationPermissionRequestId"
        const val STATE_PREVIOUS_LOCATION_MODE = "previousLocationMode"
        const val STATE_COUNTRY_CODE = "selectedCountryCode"
        const val STATE_LOCATION_ASKED = "locationPermissionAsked"
        const val STATE_NOTIFICATION_ASKED = "notificationPermissionAsked"

        val LOCATION_PERMISSIONS = arrayOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}
