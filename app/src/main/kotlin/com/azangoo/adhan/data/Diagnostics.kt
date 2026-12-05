package com.azangoo.adhan.data

import android.content.Context
import android.os.Build
import com.azangoo.adhan.BuildConfig
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.notif.Notifier
import com.azangoo.adhan.overlay.OverlayAccess
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Collects the phone's own state for a report: version, model, the settings that change when the
 * call to prayer rings, the six permission grants a Go ROM can quietly take away, and the log.
 *
 * The snapshot is gathered here and formatted in [DiagnosticsFormat] so the shape of the block is
 * testable without a device, and this object stays a thin reader of Android state. A probe that
 * throws on some ROM reads as "not granted" instead of losing the whole report: a partial
 * snapshot still tells the reader more than no report at all.
 */
object Diagnostics {

    /** Fixed order so two reports from the same phone are comparable line by line. */
    private val HEALTH_ORDER = listOf("notif", "exact", "battery", "location", "fullscreen", "overlay")

    private val WHITESPACE = Regex("\\s+")

    /** The whole block as it goes on the wire. Never throws; an empty string means "send without". */
    fun block(context: Context): String =
        runCatching { DiagnosticsFormat.block(snapshot(context)) }.getOrDefault("")

    fun snapshot(context: Context): DiagnosticsSnapshot {
        val app = context.applicationContext
        val settings = SettingsStore.get(app)
        val schedule = ScheduleRepository.get(app)
        val zone = schedule.zone()
        val enabled = settings.enabledPrayers
        val now = System.currentTimeMillis()
        val entries = PrayerLog.recent(app, 48)
        return DiagnosticsSnapshot(
            appVersion = BuildConfig.VERSION_NAME,
            device = device(),
            method = method(settings),
            coords = coordinates(settings),
            zone = settings.timezoneId.ifEmpty { "device" },
            sound = DiagnosticsFormat.soundTokens(sounds(settings, enabled), enabled),
            volume = volume(settings),
            health = DiagnosticsFormat.healthTokens(health(app, settings), HEALTH_ORDER),
            scheduledDay = settings.lastScheduledDay,
            entries = entries,
            missing = missing(app, schedule, entries, enabled, zone, now),
            nowMillis = now
        )
    }

    private fun device(): String {
        val raw = "${Build.MANUFACTURER} ${Build.MODEL} " +
            "/ Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT})"
        return raw.replace(WHITESPACE, " ").trim()
    }

    private fun method(settings: SettingsStore): String =
        if (settings.methodId == SettingsStore.METHOD_CUSTOM) {
            String.format(
                Locale.US,
                "CUSTOM fajr=%.1f isha=%.1f",
                settings.customFajrAngle,
                settings.customIshaAngle
            )
        } else {
            settings.methodId
        }

    private fun coordinates(settings: SettingsStore): String =
        if (!settings.hasCoordinates) {
            "none"
        } else {
            String.format(
                Locale.US,
                "%.2f,%.2f elev=%d",
                settings.latitude,
                settings.longitude,
                settings.elevationMeters.toInt()
            )
        }

    /** A negative setting means "follow the phone's own volume", not a number below zero. */
    private fun volume(settings: SettingsStore): String =
        if (settings.volume < 0f) "device"
        else String.format(Locale.US, "%.2f", settings.volume)

    private fun sounds(settings: SettingsStore, enabled: Set<Prayer>): Map<Prayer, String> =
        enabled.associateWith { settings.soundFor(it).kind.name.lowercase(Locale.US) }

    private fun health(context: Context, settings: SettingsStore): Map<String, Boolean> = mapOf(
        "notif" to probe { Notifier.canPostNotifications(context) },
        "exact" to probe { OverlayAccess.canScheduleExactAlarms(context) },
        "battery" to probe { OverlayAccess.isIgnoringBatteryOptimizations(context) },
        "location" to probe {
            settings.locationMode != SettingsStore.MODE_GPS || LocationController.hasPermission(context)
        },
        "fullscreen" to probe { OverlayAccess.hasFullScreenIntentAccess(context) },
        "overlay" to probe { OverlayAccess.canDrawOverlays(context) }
    )

    /**
     * Today and yesterday are the only days a user can still be asking about. A prayer whose time
     * the calculator left empty (high latitudes in summer) is skipped rather than reported, and so
     * is one that fell due before this build was installed: the log cannot have an entry for it, so
     * calling it a miss would be a false accusation against a working alarm.
     */
    private fun missing(
        context: Context,
        schedule: ScheduleRepository,
        entries: List<PrayerLogEntry>,
        enabled: Set<Prayer>,
        zone: ZoneId,
        now: Long
    ): List<Pair<String, Prayer>> {
        val today = LocalDate.now(zone)
        val installedAt = recordingSince(context, entries)
        val out = ArrayList<Pair<String, Prayer>>()
        for (day in listOf(today.minusDays(1), today)) {
            val times = schedule.timesFor(day)
            val scheduled = enabled.mapNotNull { prayer ->
                times.timeOf(prayer)?.atZone(zone)?.toInstant()?.toEpochMilli()?.let { prayer to it }
            }.filter { (_, due) -> due >= installedAt }.toMap()
            if (scheduled.isEmpty()) continue
            PrayerLogCodec.missing(entries, day.toString(), scheduled, enabled, now)
                .forEach { out += day.toString() to it }
        }
        return out
    }

    /**
     * When this build started recording. A log entry is the only proof that recording was running,
     * so the oldest entry wins over `lastUpdateTime`: otherwise every update would wipe out two days
     * of accusations, and the misses this block exists to catch would be excused for a whole day.
     * With no entries yet, the install time is the best bound there is.
     */
    private fun recordingSince(context: Context, entries: List<PrayerLogEntry>): Long =
        entries.minOfOrNull { it.at } ?: installedAt(context)

    private fun installedAt(context: Context): Long = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    }.getOrDefault(0L)

    /** A probe that fails reads as "not granted": a missing line is worse than a false one. */
    private fun probe(check: () -> Boolean): Boolean = runCatching(check).getOrDefault(false)
}
