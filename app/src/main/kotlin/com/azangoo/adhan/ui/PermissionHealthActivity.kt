package com.azangoo.adhan.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityPermissionHealthBinding
import com.azangoo.adhan.notif.Notifier
import com.azangoo.adhan.overlay.OverlayAccess

/**
 * A diagnostics page for the things a Go ROM silently switches off.
 *
 * This exists because on heavily-skinned budget firmware the failure mode of a prayer app is not an
 * error message - it is simply that Fajr never arrives. Showing the user one green or red line per
 * capability is the only honest way to tell "the maths is wrong" apart from "the system killed us".
 *
 * The Android 10 overlay permission appears here as optional, because that is exactly what it is:
 * it only gates the ticker.
 */
class PermissionHealthActivity : LocalizedActivity() {

    private lateinit var binding: ActivityPermissionHealthBinding
    private lateinit var settings: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPermissionHealthBinding.inflate(layoutInflater)
        setContentView(binding.root)
        settings = SettingsStore.get(this)
        binding.buttonBack.setOnClickListener { finish() }
        binding.buttonRetry.setOnClickListener {
            AlarmScheduler.rescheduleAll(this, "manual-health")
            refresh()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val brand = displayNameFor(Build.MANUFACTURER)
        val autostartRow = row(
            if (brand == null) R.string.health_card_autostart else R.string.autostart_brand_title,
            true,
            R.string.health_fix_autostart,
            null
        )
        if (brand != null) {
            autostartRow.findViewById<TextView>(R.id.health_title).text =
                getString(R.string.autostart_brand_title, brand)
        }
        val rows = listOf(
            row(R.string.health_card_notifications, Notifier.canPostNotifications(this),
                R.string.health_fix_notifications, Settings.ACTION_APP_NOTIFICATION_SETTINGS),
            row(R.string.health_card_exact_alarms, OverlayAccess.canScheduleExactAlarms(this),
                R.string.health_fix_generic, null),
            row(R.string.health_card_battery, OverlayAccess.isIgnoringBatteryOptimizations(this),
                R.string.health_fix_battery, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            row(R.string.health_card_location,
                settings.locationMode != SettingsStore.MODE_GPS ||
                    LocationController.hasPermission(this),
                R.string.health_fix_generic, null),
            row(R.string.health_card_full_screen, OverlayAccess.hasFullScreenIntentAccess(this),
                R.string.health_fix_generic, null),
            autostartRow,
            row(R.string.health_card_overlay, OverlayAccess.canDrawOverlays(this),
                R.string.health_fix_overlay, null, optional = true)
        )
        binding.healthList.removeAllViews()
        for (entry in rows) binding.healthList.addView(entry)

        // The overlay probe hands back resource ids, never text: this is the one place that owns a
        // localised Context, so this is the one place that resolves them. Branded and generic builds
        // both render `hintRes` the same way - a bullet per hint.
        val hints = OverlayAccess.autoStartHintsFor(Build.MANUFACTURER)
        binding.textHints.text = hints.hintRes.joinToString("\n") { "• " + getString(it) }
        binding.textSummary.setText(
            if (rows.none { it.tag == TAG_BAD }) R.string.health_all_good else R.string.health_problems
        )
    }

    /**
     * A display name for the autostart tour when [Build.MANUFACTURER] is a known app-killer brand,
     * else null (the generic title and generic hints stay).
     */
    private fun displayNameFor(manufacturer: String): String? {
        val brand = manufacturer.trim().lowercase()
        return when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> "Xiaomi"
            brand.contains("samsung") -> "Samsung"
            brand.contains("huawei") || brand.contains("honor") -> "Huawei"
            brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") -> "Oppo"
            brand.contains("vivo") || brand.contains("iqoo") -> "Vivo"
            else -> null
        }
    }

    private fun row(
        titleRes: Int,
        ok: Boolean,
        fixRes: Int,
        action: String?,
        optional: Boolean = false
    ): View {
        val view = LayoutInflater.from(this)
            .inflate(R.layout.item_health, binding.healthList, false)
        val title = view.findViewById<TextView>(R.id.health_title)
        val status = view.findViewById<TextView>(R.id.health_status)
        val fix = view.findViewById<TextView>(R.id.health_fix)
        title.setText(titleRes)
        status.setText(
            when {
                ok -> R.string.health_ok
                optional -> R.string.health_optional_off
                else -> R.string.health_blocked
            }
        )
        status.setTextColor(
            ContextCompat.getColor(this, if (ok) R.color.ok_green else R.color.warn_red)
        )
        fix.setText(fixRes)
        fix.setOnClickListener { openSettings(action, titleRes) }
        view.tag = if (ok || optional) null else TAG_BAD
        return view
    }

    private fun openSettings(action: String?, titleRes: Int) {
        val target: Intent? = when {
            // These settings screens take the package as an extra. Attaching a `package:` data URI
            // as well made Android 16 reject the launch outright ("Not an effective intent",
            // START_INTENT_NOT_RESOLVED), so every fix link on this screen silently did nothing.
            action != null -> runCatching {
                Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }.getOrNull()
            titleRes == R.string.health_card_overlay -> OverlayAccess.requestOverlayIntent(this)
            titleRes == R.string.health_card_exact_alarms ->
                OverlayAccess.requestExactAlarmSettings(this)
            titleRes == R.string.health_card_full_screen ->
                OverlayAccess.fullScreenIntentSettingsIntent(this)
            else -> OverlayAccess.overlayScreenSettingsIntent(this)
        } ?: OverlayAccess.overlayScreenSettingsIntent(this)
        runCatching { startActivity(target) }
    }

    private companion object {
        const val TAG_BAD = "bad"
    }
}
