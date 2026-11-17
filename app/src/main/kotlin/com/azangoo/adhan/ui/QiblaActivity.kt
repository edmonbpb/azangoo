package com.azangoo.adhan.ui

import android.os.Bundle
import com.azangoo.adhan.R
import com.azangoo.adhan.core.Qibla
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityQiblaBinding
import com.azangoo.adhan.util.TimeFormat

class QiblaActivity : LocalizedActivity() {

    private lateinit var binding: ActivityQiblaBinding
    private lateinit var settings: SettingsStore
    private lateinit var schedule: ScheduleRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsStore.get(this)
        schedule = ScheduleRepository.get(this)
        binding = ActivityQiblaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        binding.toolbarTitle.setText(R.string.qibla_title)

        // A fresh install has no coordinates, and coordinates() answers (0,0) rather than throwing.
        // At Null Island the bearing is a perfectly well-formed number that means nothing to the
        // user standing in Tehran, so the absent case is caught before the maths instead of after.
        val bearing = if (settings.hasCoordinates) {
            runCatching { Qibla.bearing(schedule.coordinates()) }.getOrNull()
        } else {
            null
        }
        if (bearing != null) {
            binding.azCompassDial.setBearing(bearing.toFloat())
            val text = getString(R.string.qibla_bearing, bearing)
            binding.textQiblaBearing.text = TimeFormat.toArabicIndicDigits(
                text,
                resources.configuration.locales[0]
            )
            binding.textQiblaHint.setText(R.string.qibla_hint)
        } else {
            binding.azCompassDial.setBearing(0f)
            binding.textQiblaBearing.text = "—"
            // The hint slot explains the missing number rather than repeating how the dial works,
            // which would be the answer to a question this user has not been able to ask yet.
            binding.textQiblaHint.setText(R.string.qibla_needs_location)
        }
    }
}
