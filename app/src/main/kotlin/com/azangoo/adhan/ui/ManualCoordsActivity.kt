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
            // One atomic write: manual coordinates have no name or zone of their own, so the store is
            // tagged with the on-screen "Manual" label. saveLocation stamps the fix time "now".
            settings.saveLocation(
                mode = SettingsStore.MODE_MANUAL,
                latitude = parsed.first,
                longitude = parsed.second,
                elevationMeters = 0.0,
                cityName = getString(R.string.qibla_source_manual),
                countryName = "",
                timezoneId = ""
            )
            settings.onboardingDone = true
            AlarmScheduler.rescheduleAll(this, "manual_coords")
            finish()
        }
    }
}
