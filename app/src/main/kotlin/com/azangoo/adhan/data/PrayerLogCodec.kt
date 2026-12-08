package com.azangoo.adhan.data

import com.azangoo.adhan.core.Prayer

/** What actually happened when one prayer's time arrived. */
enum class PrayerOutcome {
    /** Sound actually started. */
    PLAYED,

    /** The user chose a silent sound for this prayer. */
    SILENT,

    /** The phone had no playable audio. */
    NO_AUDIO,

    /** Notification only; no adhan sounded. */
    SHOWN_ONLY,

    /** The user stopped or silenced the call. */
    DISMISSED,

    /** The prayer was switched off when its alarm arrived. */
    DISABLED,

    /**
     * A delivery was ignored because the exact alarm and its safety net both fired for the same
     * event. A bookkeeping entry: it must never overshadow a real outcome.
     */
    DUPLICATE_IGNORED,

    /**
     * The alarm could not even be scheduled (a permission was refused, or there was no position to
     * schedule against). A bookkeeping entry: it must never mask a real outcome.
     */
    NOT_SCHEDULED
}

data class PrayerLogEntry(
    /** Epoch millis. */
    val at: Long,
    /** ISO yyyy-MM-dd in the schedule zone. */
    val day: String,
    /** [Prayer.name], exactly. */
    val prayer: String,
    val outcome: PrayerOutcome,
    /** Short ASCII label, at most [PrayerLogCodec.MAX_DETAIL] chars, never user free text. */
    val detail: String
)

/**
 * Line-oriented storage and every query the daily report needs.
 *
 * JSON libraries are not on the JVM unit-test classpath here, so the on-disk form is
 * tab-separated text: `<at>\t<day>\t<prayer>\t<outcome>\t<detail>`, one entry per line.
 * Tabs and newlines are stripped from [PrayerLogEntry.detail] on write, which keeps the
 * format unambiguous. Nothing platform-dependent is used, so every rule is unit-testable.
 */
object PrayerLogCodec {
    const val WINDOW_HOURS = 72
    const val MAX_ENTRIES = 600
    const val MAX_DETAIL = 60

    private const val HOUR_MILLIS = 3600_000L
    private const val SEPARATOR = '\t'
    private const val FIELD_COUNT = 5
    private const val MIN_FIELDS = 4

    private val DAY_PATTERN = Regex("""\d{4}-\d{2}-\d{2}""")

    /** One entry per line, no trailing newline. Detail is sanitised and clipped first. */
    fun encode(entries: List<PrayerLogEntry>): String = entries.joinToString("\n") { entry ->
        listOf(
            entry.at.toString(),
            entry.day,
            entry.prayer,
            entry.outcome.name,
            oneLine(entry.detail).take(MAX_DETAIL)
        ).joinToString(SEPARATOR.toString())
    }

    /** Never throws: a damaged or hostile string decodes to what it can, worst case emptyList(). */
    fun decode(raw: String?): List<PrayerLogEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('\n')
            .mapNotNull { parseLine(it.trimEnd('\r')) }
            .sortedBy { it.at }
    }

    /** Drop entries older than [windowHours], order oldest-first, keep the newest [maxEntries]. */
    fun trim(
        entries: List<PrayerLogEntry>,
        nowMillis: Long,
        windowHours: Int = WINDOW_HOURS,
        maxEntries: Int = MAX_ENTRIES
    ): List<PrayerLogEntry> {
        if (maxEntries <= 0) return emptyList()
        val cutoff = nowMillis - windowHours * HOUR_MILLIS
        val kept = entries.filter { it.at > cutoff }.sortedBy { it.at }
        return if (kept.size > maxEntries) kept.takeLast(maxEntries) else kept
    }

    fun append(existing: List<PrayerLogEntry>, entry: PrayerLogEntry, nowMillis: Long): List<PrayerLogEntry> =
        trim(existing + entry, nowMillis)

    /**
     * The outcomes that say something real happened at the prayer: a delivery, a deliberate silence,
     * or a failure. [DUPLICATE_IGNORED] and [NOT_SCHEDULED] are bookkeeping - they explain a quiet
     * moment but carry no information about a real event.
     */
    private val SUBSTANTIVE = setOf(
        PrayerOutcome.PLAYED,
        PrayerOutcome.SILENT,
        PrayerOutcome.NO_AUDIO,
        PrayerOutcome.SHOWN_ONLY,
        PrayerOutcome.DISMISSED,
        PrayerOutcome.DISABLED
    )

    /**
     * Last entry per Prayer for one ISO day. When a prayer has more than one entry the newest wins -
     * except that a weak bookkeeping entry ([DUPLICATE_IGNORED], [NOT_SCHEDULED]) never replaces a
     * real outcome, so a duplicate that fired after the adhan played still reports "played". If only
     * weak or duplicate entries exist, the newest of them wins.
     *
     * Strength is decided *before* timestamps: a weak entry can never mask a substantive one even
     * when the weak entry carries a newer clock timestamp (unsorted input, or a device clock that
     * jumped). A substantive entry displaces a weak one no matter how they are ordered.
     */
    fun latestForDay(entries: List<PrayerLogEntry>, day: String): Map<Prayer, PrayerLogEntry> {
        val latest = LinkedHashMap<Prayer, PrayerLogEntry>()
        for (entry in entries) {
            if (entry.day != day) continue
            val prayer = prayerOf(entry.prayer) ?: continue
            val previous = latest[prayer]
            val replace = when {
                previous == null -> true
                // Strength first: a real outcome always outranks bookkeeping regardless of timestamp.
                entry.outcome in SUBSTANTIVE && previous.outcome !in SUBSTANTIVE -> true
                entry.outcome !in SUBSTANTIVE && previous.outcome in SUBSTANTIVE -> false
                // Same strength: the usual newest-wins tie-break applies.
                previous.at > entry.at -> false
                previous.at < entry.at -> true
                // Same timestamp: the later element wins, matching the newest-order rule.
                else -> true
            }
            if (replace) latest[prayer] = entry
        }
        return latest
    }

    /**
     * Enabled prayers whose scheduled instant has passed with no entry at or after it.
     * An entry logged a moment before the scheduled instant does not count as a delivery.
     */
    fun missing(
        entries: List<PrayerLogEntry>,
        day: String,
        scheduled: Map<Prayer, Long>,
        enabled: Set<Prayer>,
        nowMillis: Long
    ): List<Prayer> {
        val firedAt = HashMap<Prayer, Long>()
        for (entry in entries) {
            if (entry.day != day) continue
            val prayer = prayerOf(entry.prayer) ?: continue
            firedAt[prayer] = maxOf(firedAt[prayer] ?: Long.MIN_VALUE, entry.at)
        }
        return enabled.sortedBy { it.order }.filter { prayer ->
            val due = scheduled[prayer] ?: return@filter false
            if (due > nowMillis) return@filter false
            val fired = firedAt[prayer] ?: return@filter true
            fired < due
        }
    }

    /** Distinct ISO days present, newest first. ISO strings sort chronologically as plain text. */
    fun days(entries: List<PrayerLogEntry>, limit: Int = 7): List<String> {
        if (limit <= 0) return emptyList()
        return entries.map { it.day }.distinct().sortedDescending().take(limit)
    }

    private fun parseLine(line: String): PrayerLogEntry? {
        if (line.isBlank()) return null
        val fields = line.split(SEPARATOR)
        if (fields.size < MIN_FIELDS || fields.size > FIELD_COUNT) return null
        val at = fields[0].toLongOrNull() ?: return null
        val day = fields[1]
        if (!DAY_PATTERN.matches(day)) return null
        val prayer = prayerOf(fields[2]) ?: return null
        val outcome = outcomeOf(fields[3]) ?: return null
        val detail = if (fields.size == FIELD_COUNT) oneLine(fields[4]) else ""
        return PrayerLogEntry(at, day, prayer.name, outcome, detail.take(MAX_DETAIL))
    }

    private fun prayerOf(name: String): Prayer? =
        Prayer.values().firstOrNull { it.name == name }

    private fun outcomeOf(name: String): PrayerOutcome? =
        PrayerOutcome.values().firstOrNull { it.name == name }

    private fun oneLine(value: String): String =
        value.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ')
}
