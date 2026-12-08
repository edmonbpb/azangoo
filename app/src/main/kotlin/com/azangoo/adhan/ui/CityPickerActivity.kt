package com.azangoo.adhan.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.data.City
import com.azangoo.adhan.data.CityRepository
import com.azangoo.adhan.data.CitySearchOnline
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.LocationPermissionRequestState
import com.azangoo.adhan.data.LocationPermissionResult
import com.azangoo.adhan.data.LocationRequestGate
import com.azangoo.adhan.data.PersianText
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityCityPickerBinding

/**
 * City chooser over the bundled gazetteer, with an online fallback.
 *
 * The list is built from inflated rows inside a ScrollView rather than a ListView, and only the
 * first [VISIBLE_RESULTS] matches are shown. Typing "Teh" over 34 000 rows filters in about a
 * millisecond, but handing 34 000 views to a 1 GB device's layout pass would not come back, so the
 * cap is the design, not an optimisation.
 *
 * The bundled CSV is Latin-only for most of the world, so an online lookup is offered for whatever
 * the offline gazetteer cannot answer. The lookup is best effort: no network simply leaves the
 * offline results, or a short "nothing found" line, on screen.
 */
class CityPickerActivity : LocalizedActivity() {

    private lateinit var binding: ActivityCityPickerBinding
    private lateinit var cities: CityRepository
    private lateinit var settings: SettingsStore
    private val handler = Handler(Looper.getMainLooper())
    private val online = CitySearchOnline()

    /** The device button stays disabled while permission or a one-shot fix is pending. */
    private var findingLocation = false

    /** Manual selection and newer requests make replies from older fixes or prompts irrelevant. */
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
                binding.buttonUseDevice.isEnabled = true
                settings.locationMode = SettingsStore.MODE_MANUAL
                AlarmScheduler.rescheduleAll(this, "gps-mode")
                binding.textDeviceLocation.text = getString(R.string.location_permission_needed)
            }
            LocationPermissionResult.STALE -> Unit
        }
    }

    /** Rows from the bundled CSV, shown first. */
    private var offlineResults: List<City> = emptyList()

    /** Rows from the last online lookup, shown after the offline ones. */
    private var onlineResults: List<City> = emptyList()

    /** True while an online lookup is in flight, so a "searching" row can be shown. */
    private var onlinePending = false

    /** True when the last online lookup failed (no network, a 5xx); shows a failure row. */
    private var onlineFailed = false

    /** The text the user typed most recently; the online lookup uses it. */
    private var queryText = ""

    /**
     * Bumped whenever the text changes and whenever a lookup starts. A reply whose token is stale
     * belongs to an older text and is dropped instead of overwriting the newer list.
     */
    private var requestToken = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCityPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        cities = CityRepository.get(this)
        settings = SettingsStore.get(this)
        restoreLocationState(savedInstanceState)

        binding.buttonBack.setOnClickListener { finish() }
        binding.editSearch.addTextChangedListener(debounceWatcher())
        binding.buttonUseDevice.setOnClickListener { useDeviceLocation() }
        offlineResults = cities.popular
        render()
        binding.textCount.text = getString(R.string.cities_available, cities.size)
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
        binding.buttonUseDevice.isEnabled = !findingLocation
        if (findingLocation) {
            binding.textDeviceLocation.text = getString(R.string.location_finding)
        } else {
            binding.textDeviceLocation.text = ScheduleRepository.get(this).positionLabel(this)
        }
    }

    private fun resumeLocationFixIfNeeded() {
        if (!findingLocation || locationPermissionRequestId != 0L) return
        if (settings.locationMode != SettingsStore.MODE_GPS) {
            findingLocation = false
            binding.buttonUseDevice.isEnabled = true
            binding.textDeviceLocation.text = ScheduleRepository.get(this).positionLabel(this)
        } else if (!LocationController.hasPermission(this)) {
            findingLocation = false
            binding.buttonUseDevice.isEnabled = true
            binding.textDeviceLocation.text = getString(R.string.location_permission_needed)
        } else {
            requestLocationFix()
        }
    }

    /**
     * Typing fast on a low-end soft keyboard produces a query per keystroke. Only the last one is
     * worth running, so pending repaints are dropped instead of queued.
     */
    private fun debounceWatcher() = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            handler.removeCallbacksAndMessages(null)
            val query = s?.toString().orEmpty().trim()
            queryText = query
            // The lookup for the previous text is worthless the moment the text changes: stop it
            // now rather than after the debounce, and make any reply that is already on its way
            // stale so it cannot land in the new list.
            online.cancel()
            requestToken++
            onlinePending = false
            onlineFailed = false
            onlineResults = emptyList()
            // Repaint right away so the rows of the previous lookup do not linger under the new
            // text. The offline rows stay: they are still a fair answer to what is on screen.
            render()
            handler.postDelayed({
                val results = if (query.isBlank()) cities.popular else cities.search(query, VISIBLE_RESULTS)
                offlineResults = results
                if (results.isEmpty() && longEnoughForOnline(query)) {
                    startOnlineSearch(query)
                } else {
                    render()
                }
            }, SEARCH_DELAY_MS)
        }
    }

    /**
     * Asks the geocoder for the current text and shows its rows under the offline ones.
     *
     * A reachable server with no matches looks like the empty list it always did. A failure to reach
     * the server is reported: the offline rows stay on screen and the online-search row stays
     * available for a retry, so the user is not silently told "nothing found" when the truth is "no
     * connection".
     */
    private fun startOnlineSearch(query: String) {
        val trimmed = query.trim()
        if (!longEnoughForOnline(trimmed)) {
            render()
            return
        }
        online.cancel()
        val token = ++requestToken
        onlinePending = true
        onlineFailed = false
        onlineResults = emptyList()
        render()
        online.searchDetailed(trimmed) { result ->
            runOnUiThread {
                if (token != requestToken || isFinishing || isDestroyed) return@runOnUiThread
                onlinePending = false
                onlineFailed = result is CitySearchOnline.SearchResult.Failed
                onlineResults = (result as? CitySearchOnline.SearchResult.Success)
                    ?.hits?.map { it.toCity() } ?: emptyList()
                render()
            }
        }
    }

    /**
     * Two characters is the shortest worth sending: "ته" is already a useful Persian prefix, one
     * character is not. The count is taken on the folded text, exactly as the lookup itself counts
     * it, so the two never disagree - a folded query that is too short would leave the "searching"
     * row on screen with no answer coming.
     */
    private fun longEnoughForOnline(query: String): Boolean =
        PersianText.fold(query).length >= MIN_ONLINE_QUERY

    /** Draws the whole list: offline rows, then the online ones, then the online-search row. */
    private fun render() {
        val container: LinearLayout = binding.listContainer
        container.removeAllViews()
        val nothingAtAll = offlineResults.isEmpty() && onlineResults.isEmpty() &&
            !onlinePending && !onlineFailed
        binding.textEmpty.visibility = if (nothingAtAll) View.VISIBLE else View.GONE
        for (city in offlineResults) {
            addCityRow(container, city)
        }
        if (onlinePending) {
            addMessageRow(container, getString(R.string.cities_searching_online))
        }
        if (onlineFailed) {
            // The lookup row below stays the way back, so a failure is a retry, not a dead end.
            addMessageRow(container, getString(R.string.cities_online_failed))
        }
        for (city in onlineResults) {
            addCityRow(container, city)
        }
        if (queryText.isNotBlank()) {
            addSearchRow(container)
        }
    }

    private fun addCityRow(container: LinearLayout, city: City) {
        val row = LayoutInflater.from(this)
            .inflate(R.layout.item_city, container, false)
        row.findViewById<TextView>(R.id.city_name).text = city.name
        row.findViewById<TextView>(R.id.city_country).text = subtitleFor(city)
        row.findViewById<TextView>(R.id.city_tz).text = city.timezoneId
        row.isSelected = city.name == settings.cityName
        row.setOnClickListener { choose(city) }
        container.addView(row)
    }

    /**
     * The Persian name of an offline city, when the lookup table has one, sits next to the country
     * on the second line. The row keeps the Latin name on the first line; the layout does not move.
     */
    private fun subtitleFor(city: City): String {
        val fa = city.nameFa.trim()
        if (fa.isEmpty()) return city.country
        if (city.country.isBlank()) return fa
        return "$fa - ${city.country}"
    }

    /** A plain, non-selectable line inside the list, for the "searching" notice. */
    private fun addMessageRow(container: LinearLayout, text: String) {
        val row = LayoutInflater.from(this)
            .inflate(R.layout.item_city, container, false)
        row.findViewById<TextView>(R.id.city_name).text = text
        row.findViewById<TextView>(R.id.city_country).text = ""
        row.findViewById<TextView>(R.id.city_tz).text = ""
        row.isClickable = false
        container.addView(row)
    }

    /**
     * The last row of the list: it runs the internet lookup for the current text even when the
     * offline gazetteer already found something, because the user may be after a different place.
     */
    private fun addSearchRow(container: LinearLayout) {
        val row = LayoutInflater.from(this)
            .inflate(R.layout.item_city, container, false)
        row.findViewById<TextView>(R.id.city_name).text = getString(R.string.cities_search_online)
        row.findViewById<TextView>(R.id.city_country).text = ""
        row.findViewById<TextView>(R.id.city_tz).text = ""
        row.setOnClickListener { startOnlineSearch(queryText) }
        container.addView(row)
    }

    private fun choose(city: City) {
        locationRequestGate.next()
        activeLocationFixRequestId = 0L
        locationPermissionRequestId = 0L
        locationPermissionRequests.cancel()
        findingLocation = false
        settings.saveLocation(
            mode = SettingsStore.MODE_MANUAL,
            latitude = city.latitude,
            longitude = city.longitude,
            elevationMeters = city.elevation,
            cityName = city.name,
            countryName = city.country,
            timezoneId = city.timezoneId
        )
        settings.onboardingDone = true
        AlarmScheduler.rescheduleAll(this, "city")
        setResult(RESULT_OK, Intents.main(this))
        finish()
    }

    /** Selects GPS and keeps the picker open while the detected place name is resolved. */
    private fun useDeviceLocation() {
        if (findingLocation) return
        settings.locationMode = SettingsStore.MODE_GPS
        settings.onboardingDone = true
        AlarmScheduler.rescheduleAll(this, "gps-mode")
        if (LocationController.hasPermission(this)) {
            requestLocationFix()
        } else {
            activeLocationFixRequestId = 0L
            findingLocation = true
            val requestId = locationRequestGate.next()
            locationPermissionRequestId = requestId
            locationPermissionRequests.begin(requestId)
            binding.buttonUseDevice.isEnabled = false
            binding.textDeviceLocation.text = getString(R.string.location_finding)
            askLocation.launch(LOCATION_PERMISSIONS)
        }
    }

    private fun requestLocationFix() {
        if (settings.locationMode != SettingsStore.MODE_GPS ||
            !LocationController.hasPermission(this) || isDestroyed
        ) {
            return
        }
        findingLocation = true
        binding.buttonUseDevice.isEnabled = false
        binding.textDeviceLocation.text = getString(R.string.location_finding)
        val callbackRequestId = locationRequestGate.next()
        activeLocationFixRequestId = callbackRequestId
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
            binding.buttonUseDevice.isEnabled = true
            binding.textDeviceLocation.text = if (position == null) {
                getString(R.string.location_fix_failed)
            } else {
                ScheduleRepository.get(this).positionLabel(this)
            }
            if (position != null) {
                AlarmScheduler.rescheduleAll(this, "gps-fix")
                setResult(RESULT_OK, Intents.main(this))
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        locationRequestGate.next()
        activeLocationFixRequestId = 0L
        online.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val STATE_FINDING_LOCATION = "findingLocation"
        const val STATE_LOCATION_PERMISSION_REQUEST_ID = "locationPermissionRequestId"
        const val VISIBLE_RESULTS = 120
        const val SEARCH_DELAY_MS = 220L

        /** Two characters: "ته" is already a useful Persian prefix, one is not. */
        const val MIN_ONLINE_QUERY = 2

        val LOCATION_PERMISSIONS = arrayOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}
