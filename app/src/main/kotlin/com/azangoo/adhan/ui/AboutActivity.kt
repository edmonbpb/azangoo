package com.azangoo.adhan.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.azangoo.adhan.BuildConfig
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.databinding.ActivityAboutBinding
import com.azangoo.adhan.util.TimeFormat

/**
 * What the app is, which version is installed, and the two things a user can act on: the report
 * form and the source code.
 *
 * The version is read from BuildConfig rather than from a string, because a translated copy of the
 * number is exactly what goes stale on the first release bump.
 */
class AboutActivity : LocalizedActivity() {

    private lateinit var binding: ActivityAboutBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }

        binding.textVersion.text = getString(
            R.string.about_version,
            TimeFormat.toArabicIndicDigits(
                BuildConfig.VERSION_NAME,
                resources.configuration.locales[0]
            )
        )

        addRow(R.string.about_report_row) { startActivity(Intents.report(this)) }
        addRow(R.string.about_github_row) {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL))) }
        }
        addRow(R.string.about_privacy_row) { startActivity(Intents.privacy(this)) }
        addRow(R.string.about_licenses_row) { startActivity(Intents.licenses(this)) }
    }

    private fun addRow(titleRes: Int, onClick: () -> Unit) {
        val view = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_value, binding.aboutRows, false)
        view.findViewById<TextView>(R.id.setting_title).setText(titleRes)
        // Every row here is a doorway with no value of its own. The value view is a pill now, so an
        // empty string would draw as an empty capsule; hiding it leaves a plain row.
        view.findViewById<TextView>(R.id.setting_value).visibility = View.GONE
        view.setOnClickListener { onClick() }
        binding.aboutRows.addView(view)
    }

    private companion object {
        const val GITHUB_URL = "https://github.com/edmonbpb/azangoo"
    }
}
