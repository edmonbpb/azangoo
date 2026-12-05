package com.azangoo.adhan.ui

import android.os.Bundle
import com.azangoo.adhan.R
import com.azangoo.adhan.databinding.ActivityQiblaBinding

/**
 * Standalone Qibla activity (used when opened via direct shortcut/Intent), delegating all
 * compass and bearing logic to [QiblaPanelController].
 */
class QiblaActivity : LocalizedActivity() {

    private lateinit var binding: ActivityQiblaBinding
    private lateinit var controller: QiblaPanelController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQiblaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        binding.toolbarTitle.setText(R.string.qibla_title)
        controller = QiblaPanelController(this, binding.qiblaContent)
        controller.initIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        controller.reload()
        controller.onResume()
    }

    override fun onPause() {
        controller.onPause()
        super.onPause()
    }
}
