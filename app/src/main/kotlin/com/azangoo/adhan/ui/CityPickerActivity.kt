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
import androidx.appcompat.app.AppCompatActivity
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.data.City
import com.azangoo.adhan.data.CityRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityCityPickerBinding

/**
 * Offline city chooser over the bundled gazetteer.
 *
 * The list is built from inflated rows inside a ScrollView rather than a ListView, and only the
 * first [VISIBLE_RESULTS] matches are shown. Typing "Teh" over 34 000 rows filters in about a
 * millisecond, but handing 34 000 views to a 1 GB device's layout pass would not come back, so the
 * cap is the design, not an optimisation.
 */
class CityPickerActivity : LocalizedActivity() {

    private lateinit var binding: ActivityCityPickerBinding
    private lateinit var cities: CityRepository
    private lateinit var settings: SettingsStore
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCityPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        cities = CityRepository.get(this)
        settings = SettingsStore.get(this)

        binding.buttonBack.setOnClickListener { finish() }
        binding.editSearch.addTextChangedListener(debounceWatcher())
        binding.buttonUseDevice.setOnClickListener { useDeviceLocation() }
        render(cities.popular)
        binding.textCount.text = getString(R.string.cities_available, cities.size)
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
            handler.postDelayed({
                val query = s?.toString().orEmpty()
                render(
                    if (query.isBlank()) cities.popular
                    else cities.search(query, VISIBLE_RESULTS)
                )
            }, SEARCH_DELAY_MS)
        }
    }

    private fun render(list: List<City>) {
        val container: LinearLayout = binding.listContainer
        container.removeAllViews()
        if (list.isEmpty()) {
            binding.textEmpty.visibility = View.VISIBLE
            return
        }
        binding.textEmpty.visibility = View.GONE
        for (city in list) {
            val row = LayoutInflater.from(this)
                .inflate(R.layout.item_city, container, false)
            row.findViewById<TextView>(R.id.city_name).text = city.name
            row.findViewById<TextView>(R.id.city_country).text = city.country
            row.findViewById<TextView>(R.id.city_tz).text = city.timezoneId
            row.isSelected = city.name == settings.cityName
            row.setOnClickListener { choose(city) }
            container.addView(row)
        }
    }

    private fun choose(city: City) {
        settings.locationMode = SettingsStore.MODE_MANUAL
        settings.latitude = city.latitude
        settings.longitude = city.longitude
        settings.elevationMeters = city.elevation
        settings.cityName = city.name
        settings.countryName = city.country
        settings.timezoneId = city.timezoneId
        settings.onboardingDone = true
        AlarmScheduler.rescheduleAll(this, "city")
        setResult(RESULT_OK, Intents.main(this))
        finish()
    }

    /** Falls back to GPS; the permission prompt belongs to the main screen, not here. */
    private fun useDeviceLocation() {
        settings.locationMode = SettingsStore.MODE_GPS
        settings.onboardingDone = true
        AlarmScheduler.rescheduleAll(this, "gps-mode")
        finish()
    }

    private companion object {
        const val VISIBLE_RESULTS = 120
        const val SEARCH_DELAY_MS = 220L
    }
}
