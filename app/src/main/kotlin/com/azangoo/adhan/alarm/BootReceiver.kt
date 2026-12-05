package com.azangoo.adhan.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.azangoo.adhan.Intents
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.notif.Notifier

/**
 * Re-arms the schedule after anything that can invalidate it: boot, an app update, a clock or
 * timezone change, or a locale switch that changes how times are rendered.
 *
 * Android kills pending intents on reboot, so without this receiver an installed app would simply
 * go silent a few days after the user restarts the phone.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val settings = SettingsStore.get(appContext)
        if (!settings.onboardingDone) {
            // A fresh install has no position yet; scheduling now would use 0,0.
            return
        }
        Notifier.createChannels(appContext)
        when (intent.action) {
            android.content.Intent.ACTION_TIME_CHANGED,
            android.content.Intent.ACTION_DATE_CHANGED,
            android.content.Intent.ACTION_TIMEZONE_CHANGED ->
                // The stored civil times stay, but the instants they map to all move.
                AlarmScheduler.rescheduleAll(appContext, "clock")
            ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ->
                AlarmScheduler.rescheduleAll(appContext, "exact-alarm-permission")
            else -> AlarmScheduler.rescheduleAll(appContext, "boot")
        }
        if (settings.overlayTickerEnabled &&
            com.azangoo.adhan.overlay.OverlayAccess.canDrawOverlays(appContext)
        ) {
            runCatching {
                appContext.startService(Intents.overlay(appContext, true))
            }
        }
        // After a reboot the GPS cache is stale but the alarms must not wait for a fix.
        if (settings.locationMode == SettingsStore.MODE_GPS && LocationController.hasPermission(appContext)) {
            runCatching { LocationController.updatePosition(appContext) { position ->
                if (position != null) AlarmScheduler.rescheduleAll(appContext, "boot-fix")
            } }
        }
    }

    private companion object {
        const val ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
}
