package com.azangoo.adhan.ui

import android.content.Context
import android.os.Build
import com.azangoo.adhan.BuildConfig
import com.azangoo.adhan.data.BuildChannel
import com.azangoo.adhan.notif.Notifier
import com.azangoo.adhan.overlay.OverlayAccess

/**
 * The short technical block the support row puts on the clipboard.
 *
 * It is deliberately separate from [com.azangoo.adhan.data.Diagnostics]' report body: that block is
 * long, private and meant for the issue tracker, while this one is five lines a volunteer can read
 * out of a chat message. The labels stay English constants rather than resources so two reports
 * from two languages still line up, and [format] takes plain strings so the shape is testable
 * without a device.
 */
object SupportReport {

    private const val HEADER = "azangoo technical report"
    private const val GRANTED = "granted"
    private const val NOT_GRANTED = "not granted"

    private val WHITESPACE = Regex("\\s+")

    /**
     * The block as text. Fixed order: the caller's permission list decides the order of the rows,
     * so two reports from the same phone are comparable line by line. No trailing blank line.
     */
    fun format(
        device: String,
        androidVersion: String,
        appVersion: String,
        channel: String,
        permissions: List<Pair<String, Boolean>>
    ): String {
        val lines = ArrayList<String>(5 + permissions.size)
        lines += HEADER
        lines += "device: $device"
        lines += "android: $androidVersion"
        lines += "app: $appVersion"
        lines += "channel: $channel"
        for ((name, granted) in permissions) {
            lines += "$name: " + if (granted) GRANTED else NOT_GRANTED
        }
        return lines.joinToString("\n").trimEnd()
    }

    /** Real values for the same block. Never throws; a probe that fails reads as "not granted". */
    fun build(context: Context): String {
        val app = context.applicationContext
        // Some ROMs pad the manufacturer or model with stray spaces, which would wrap the line.
        val device = "${Build.MANUFACTURER} ${Build.MODEL}".replace(WHITESPACE, " ").trim()
        val androidVersion = "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
        return format(
            device = device,
            androidVersion = androidVersion,
            appVersion = BuildConfig.VERSION_NAME,
            channel = BuildChannel.current.label,
            permissions = permissions(app)
        )
    }

    /** The five grants that decide whether the call to prayer can actually ring. */
    private fun permissions(context: Context): List<Pair<String, Boolean>> = listOf(
        "notification" to probe { Notifier.canPostNotifications(context) },
        "exact alarm" to probe { OverlayAccess.canScheduleExactAlarms(context) },
        "battery" to probe { OverlayAccess.isIgnoringBatteryOptimizations(context) },
        "fullscreen" to probe { OverlayAccess.hasFullScreenIntentAccess(context) },
        "overlay" to probe { OverlayAccess.canDrawOverlays(context) }
    )

    /** A probe that fails reads as "not granted": a missing line is worse than a false one. */
    private fun probe(check: () -> Boolean): Boolean = runCatching(check).getOrDefault(false)
}
