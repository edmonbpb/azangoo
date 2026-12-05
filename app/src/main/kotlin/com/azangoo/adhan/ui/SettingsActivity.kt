package com.azangoo.adhan.ui

import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import com.azangoo.adhan.databinding.ActivitySettingsBinding

/**
 * Standalone Settings activity, delegating all preference rows and actions to
 * [SettingsPanelController].
 */
class SettingsActivity : LocalizedActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var controller: SettingsPanelController

    private val askLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        controller.onLocationPermissionResult(grants)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        controller = SettingsPanelController(this, binding.settingsContent) {
            askLocation.launch(LOCATION_PERMISSIONS)
        }
        controller.initIfNeeded(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        controller.onResume()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        controller.onSaveInstanceState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        controller.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        controller.onDestroy()
        super.onDestroy()
    }

    private companion object {
        val LOCATION_PERMISSIONS = arrayOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}
