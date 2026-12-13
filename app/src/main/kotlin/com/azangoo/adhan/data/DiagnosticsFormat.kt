package com.azangoo.adhan.data

import com.azangoo.adhan.core.Prayer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything an in-app report needs, captured once, plain data only. */
data class DiagnosticsSnapshot(
    val appVersion: String,
    /** e.g. "samsung SM-A155F / Android 16 (36)". */
    val device: String,
    /** "TEHRAN" or "CUSTOM fajr=18.0 isha=17.0". */
    val method: String,
    /**
     * "gps", "city", "manual" or "other": which stored setting the times came from.
     * A setting, never a coordinate: no location value rides in the report.
     */
    val origin: String,
    /** Stored tz id or "device". */
    val zone: String,
    /** "FAJR=bundled DHUHR=file ..." over the enabled prayers. */
    val sound: String,
    val volume: String,
    /** "notif=1 exact=1 battery=0 location=1 fullscreen=0 overlay=0". */
    val health: String,
    val scheduledDay: String,
    val entries: List<PrayerLogEntry>,
    /** (ISO day, prayer) pairs whose time passed with no delivery. */
    val missing: List<Pair<String, Prayer>>,
    val nowMillis: Long
)

/**
 * Assembles the diagnostics text that rides inside a report.
 *
 * All string building lives here, away from Android, because the exact shape is asserted by
 * unit tests: one short `env:` line per fact so a maintainer can scan it, then the log and the
 * misses below. The block is capped at [MAX_BLOCK] so a hostile or runaway log cannot push the
 * report past the relay's body limit.
 */
object DiagnosticsFormat {
    const val HEADER = "<!-- azangoo-diagnostics -->"
    const val MAX_BLOCK = 12000

    private val STAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
    private const val NO_ENTRIES = "none"

    /** Stands in for entries that existed but did not fit; never used when the log was empty. */
    private const val LOG_TRUNCATED = "older-entries-omitted"

    /** Newlines needed to join three groups: header + log body + missed. */
    private const val GROUP_JOINERS = 2

    /** "missed:" plus one content line is the smallest honest misses section. */
    private const val MIN_MISSED_LINES = 2

    /**
     * The whole block, exactly as it goes on the wire and into the issue body.
     *
     * The cap at [MAX_BLOCK] is applied by dropping the least valuable lines, never by cutting
     * into text: the `missed:` section and the `env:` header are the part a maintainer needs
     * most, so they are kept whole while the log is trimmed from its OLDEST end: newest entries
     * are admitted first, then printed oldest-first as before. Only the misses themselves may be
     * shortened, and then only by whole lines, so a reader never sees half a line or a bare
     * marker. Any snapshot that fits the cap is emitted byte-for-byte as before.
     */
    fun block(snapshot: DiagnosticsSnapshot): String {
        val header = headerLines(snapshot)
        val missedAll = missedLines(snapshot.missing)
        val logLines = snapshot.entries
            .sortedBy { it.at }
            .map { entry -> entryLine(entry, snapshot.zone) }

        val headerLength = joinLength(header)
        // Whichever one-line log body is used, it has to fit: budget for the longer placeholder.
        val logBodyFloor = maxOf(NO_ENTRIES.length, LOG_TRUNCATED.length)

        // The one place a cut is allowed: if header + misses alone overflow, drop missed lines
        // from the tail. The "missed:" label plus at least one line always stays, so the block
        // never ends in a bare section marker.
        var missedCount = missedAll.size
        while (missedCount > MIN_MISSED_LINES &&
            headerLength + logBodyFloor + joinLength(missedAll, missedCount) + GROUP_JOINERS > MAX_BLOCK
        ) {
            missedCount -= 1
        }
        val missed = missedAll.subList(0, missedCount)
        val missedLength = joinLength(missed)

        // Walk the log newest-first and keep the longest run that fits. A suffix of the
        // oldest-first order is still printed in time order, so nothing is re-shuffled.
        var kept = 0
        var keptLength = 0
        for (index in logLines.indices.reversed()) {
            val candidate = if (kept == 0) logLines[index].length else keptLength + logLines[index].length + 1
            if (headerLength + missedLength + candidate + GROUP_JOINERS > MAX_BLOCK) break
            keptLength = candidate
            kept += 1
        }
        // "none" means there really were no entries; if entries existed but none fitted, say so
        // in one complete line instead of pretending the log was empty.
        val logBody = when {
            kept > 0 -> logLines.subList(logLines.size - kept, logLines.size)
            logLines.isEmpty() -> listOf(NO_ENTRIES)
            else -> listOf(LOG_TRUNCATED)
        }

        val text = (header + logBody + missed).joinToString("\n")
        return if (text.length > MAX_BLOCK) cutAtLineBoundary(text) else text
    }

    private fun headerLines(snapshot: DiagnosticsSnapshot): List<String> = listOf(
        HEADER,
        "### Diagnostics",
        env("app", snapshot.appVersion),
        env("device", snapshot.device),
        env("method", snapshot.method),
        env("origin", snapshot.origin),
        env("zone", snapshot.zone),
        env("sound", snapshot.sound),
        env("volume", snapshot.volume),
        env("health", snapshot.health),
        env("scheduled", snapshot.scheduledDay),
        "log:"
    )

    private fun missedLines(missing: List<Pair<String, Prayer>>): List<String> {
        val lines = mutableListOf("missed:")
        if (missing.isEmpty()) {
            lines.add(NO_ENTRIES)
        } else {
            missing.forEach { (day, prayer) -> lines.add("$day ${prayer.name} no-record") }
        }
        return lines
    }

    /** Length of [lines] once joined by newlines; every separator costs one character. */
    private fun joinLength(lines: List<String>): Int = joinLength(lines, lines.size)

    /** Length of the first [count] lines of [lines] joined by newlines. */
    private fun joinLength(lines: List<String>, count: Int): Int {
        if (count <= 0) return 0
        var total = count - 1
        for (index in 0 until count) total += lines[index].length
        return total
    }

    /**
     * Last-resort guard for a snapshot whose env fields alone overrun the cap: the hard length
     * limit wins, so the text is shortened at a line break instead of mid-line.
     */
    private fun cutAtLineBoundary(text: String): String {
        val newline = text.lastIndexOf('\n', MAX_BLOCK)
        return if (newline <= 0) text.substring(0, MAX_BLOCK) else text.substring(0, newline)
    }

    /** "yyyy-MM-dd HH:mm" in [zoneId]; an unknown zone falls back to the device default. */
    fun stamp(atMillis: Long, zoneId: String): String {
        val zone = runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.systemDefault())
        return STAMP_FORMAT.format(Instant.ofEpochMilli(atMillis).atZone(zone))
    }

    /** "FAJR=bundled DHUHR=file ..." in alarm order, only [enabled] prayers that have a spec. */
    fun soundTokens(specs: Map<Prayer, String>, enabled: Set<Prayer>): String =
        Prayer.alarmOrder
            .filter { it in enabled }
            .mapNotNull { prayer -> specs[prayer]?.let { "${prayer.name}=$it" } }
            .joinToString(" ")

    /** A key the collector never supplied reads as "not granted": a missing line is worse than a false one. */
    fun healthTokens(green: Map<String, Boolean>, order: List<String>): String =
        order.joinToString(" ") { key -> "$key=${if (green[key] == true) 1 else 0}" }

    private fun env(key: String, value: String) = "env: $key=$value"

    private fun entryLine(entry: PrayerLogEntry, zoneId: String): String {
        val head = "${stamp(entry.at, zoneId)} ${entry.prayer} ${entry.outcome.name}"
        // A line break would forge a fake log line; a space keeps the words readable instead.
        val detail = entry.detail.replace("\r", " ").replace("\n", " ")
        return if (detail.isBlank()) head else "$head $detail"
    }
}
