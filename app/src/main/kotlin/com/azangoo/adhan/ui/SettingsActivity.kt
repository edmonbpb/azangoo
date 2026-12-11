package com.azangoo.adhan.ui

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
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

    /**
     * Back and the toolbar button share one rule: an open card is closed first, and only a second
     * press leaves the screen. The card is the most recent thing the user opened, so treating it as
     * the top of a stack is what the gesture already implies.
     */
    private val backToSettingsList = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (controller.closeTopOpenCategory()) return
            finish()
        }
    }

    /** The toolbar button runs the same close-then-leave rule as the system gesture. */
    private fun leaveOrCloseTopCard() {
        if (!controller.closeTopOpenCategory()) finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { leaveOrCloseTopCard() }
        controller = SettingsPanelController(this, binding.settingsContent) {
            askLocation.launch(LOCATION_PERMISSIONS)
        }
        onBackPressedDispatcher.addCallback(this, backToSettingsList)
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
