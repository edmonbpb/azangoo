package com.azangoo.adhan.overlay

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.azangoo.adhan.R

/**
 * Permission probes for the two capabilities Android 10 tightened.
 *
 * Both are treated strictly as optional upgrades. Nothing in the alarm, scheduling or audio path
 * reads them, so a denial can only reduce convenience - it cannot stop the Adhan.
 */
object OverlayAccess {

    /** SYSTEM_ALERT_WINDOW: "display over other apps". */
    fun canDrawOverlays(context: Context): Boolean =
        runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

    /** Deep link to this app's row in the overlay-permission list. */
    fun requestOverlayIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            android.net.Uri.parse("package:${context.packageName}")
        )

    fun overlayScreenSettingsIntent(context: Context): Intent =
        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(android.net.Uri.parse("package:${context.packageName}"))

    /**
     * USE_FULL_SCREEN_INTENT. Android 14 only grants it automatically to apps in the calling/alarm
     * categories, makes it a per-app toggle the user can revoke, and a ROM may still refuse, so
     * this probes the live state instead of assuming the manifest declaration is enough. Before
     * API 34 there is no such toggle at all, so the answer is yes.
     */
    fun hasFullScreenIntentAccess(context: Context): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 34) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return runCatching {
            android.app.NotificationManager::class.java
                .getMethod("canUseFullScreenIntent")
                .invoke(manager) as? Boolean
        }.getOrDefault(true) ?: true
    }

    @androidx.annotation.RequiresApi(34)
    fun requestFullScreenIntentSettings(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
            android.net.Uri.parse("package:${context.packageName}")
        )

    fun fullScreenIntentSettingsIntent(context: Context): Intent =
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                android.net.Uri.parse("package:${context.packageName}")
            )
        } else {
            overlayScreenSettingsIntent(context)
        }

    /** Battery optimisation is the other thing that silently eats alarms on Go devices. */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val manager = context.getSystemService(Context.POWER_SERVICE)
            as? android.os.PowerManager ?: return true
        return runCatching { manager.isIgnoringBatteryOptimizations(context.packageName) }
            .getOrDefault(true)
    }

    fun requestIgnoringBatteryOptimizations(context: Context): Intent =
        Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            android.net.Uri.parse("package:${context.packageName}")
        )

    fun batteryOptimizationSettings(): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    /** Exact alarms became a runtime grant on Android 12; report it so the UI can explain. */
    fun canScheduleExactAlarms(context: Context): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 31) return true
        val manager = context.getSystemService(Context.ALARM_SERVICE)
            as? android.app.AlarmManager ?: return true
        return runCatching { manager.canScheduleExactAlarms() }.getOrDefault(true)
    }

    fun requestExactAlarmSettings(context: Context): Intent =
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                android.net.Uri.parse("package:${context.packageName}")
            )
        } else {
            overlayScreenSettingsIntent(context)
        }

    fun notificationSettings(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    /**
     * Resource ids of the autostart hints for app-killers from Xiaomi/Huawei/Oppo/Vivo, which need a
     * manual tour that no API can deep-link.
     *
     * Ids, not text: this object probes capabilities and hands out permissions, and the only thing
     * it should know about the UI is which hint to show. Resolving them needs a `Context`, which a
     * permission probe must not require - `PermissionHealthActivity` does the `getString`.
     */
    fun autoStartSettingsHints(): List<Int> = autoStartHintsFor(Build.MANUFACTURER).hintRes

    /**
     * The brand-specific autostart tour for a given manufacturer. Matches on the [Build.MANUFACTURER]
     * string, case-insensitive and trimmed, folding each ROM family to one row:
     *  - xiaomi / redmi / poco
     *  - samsung
     *  - huawei / honor
     *  - oppo / realme / oneplus
     *  - vivo / iqoo
     * Anything unknown (or blank) falls back to the four generic hints.
     *
     * Pure over the manufacturer string so it is testable on a plain JVM without Android.
     */
    fun autoStartHintsFor(manufacturer: String): BrandHints {
        val brand = manufacturer.trim().lowercase()
        return when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") ->
                BrandHints(
                    R.string.autostart_brand_title,
                    listOf(
                        R.string.autostart_hint_brand_xiaomi_1,
                        R.string.autostart_hint_brand_xiaomi_2
                    )
                )
            brand.contains("samsung") ->
                BrandHints(
                    R.string.autostart_brand_title,
                    listOf(
                        R.string.autostart_hint_brand_samsung_1,
                        R.string.autostart_hint_brand_samsung_2
                    )
                )
            brand.contains("huawei") || brand.contains("honor") ->
                BrandHints(
                    R.string.autostart_brand_title,
                    listOf(
                        R.string.autostart_hint_brand_huawei_1,
                        R.string.autostart_hint_brand_huawei_2
                    )
                )
            brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") ->
                BrandHints(
                    R.string.autostart_brand_title,
                    listOf(
                        R.string.autostart_hint_brand_oppo_1,
                        R.string.autostart_hint_brand_oppo_2
                    )
                )
            brand.contains("vivo") || brand.contains("iqoo") ->
                BrandHints(
                    R.string.autostart_brand_title,
                    listOf(
                        R.string.autostart_hint_brand_vivo_1,
                        R.string.autostart_hint_brand_vivo_2
                    )
                )
            else -> BrandHints(
                R.string.autostart_brand_title,
                listOf(
                    R.string.autostart_hint_security,
                    R.string.autostart_hint_battery,
                    R.string.autostart_hint_recent,
                    R.string.autostart_hint_optimisation
                )
            )
        }
    }

    /** The label for a brand's autostart tour plus its ordered hint bullets, as resource ids. */
    data class BrandHints(val brandLabelRes: Int, val hintRes: List<Int>)
}
