package com.azangoo.adhan.ui

import android.os.Bundle
import android.view.View
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.core.CoordsValidator
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityManualCoordsBinding

class ManualCoordsActivity : LocalizedActivity() {
    private lateinit var binding: ActivityManualCoordsBinding
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityManualCoordsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val settings = SettingsStore.get(this)
        if (settings.hasCoordinates) {
            binding.editLat.setText(settings.latitude.toString())
            binding.editLon.setText(settings.longitude.toString())
        }
        binding.buttonSave.setOnClickListener {
            val parsed = CoordsValidator.validate(binding.editLat.text.toString(), binding.editLon.text.toString())
            if (parsed == null) {
                binding.textInvalid.visibility = View.VISIBLE
                return@setOnClickListener
            }
            settings.latitude = parsed.first
            settings.longitude = parsed.second
            settings.elevationMeters = 0.0
            settings.locationMode = SettingsStore.MODE_MANUAL
            settings.cityName = getString(R.string.qibla_source_manual)
            settings.countryName = ""
            settings.timezoneId = ""
            settings.locationFixTime = System.currentTimeMillis()
            settings.onboardingDone = true
            AlarmScheduler.rescheduleAll(this, "manual_coords")
            finish()
        }
    }
}
