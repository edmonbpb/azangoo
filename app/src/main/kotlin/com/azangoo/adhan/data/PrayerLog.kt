package com.azangoo.adhan.data

import android.content.Context
import android.content.SharedPreferences
import com.azangoo.adhan.core.Prayer
import java.time.Instant

/**
 * The on-phone record of what happened at each prayer, kept so a report can explain a silent
 * morning without the user having to remember it.
 *
 * Every rule lives in [PrayerLogCodec], which is plain Kotlin and unit-tested; this object only
 * moves the encoded string in and out of one preference. Kept to a 72-hour window because that
 * answers "why did it not ring last night" and nothing older is worth the storage.
 *
 * Recording is called from the alarm broadcast and from the playback service, which can arrive on
 * different threads, so writes are serialised here: a half-written log would decode to fewer
 * entries than were recorded and make a working alarm look like a miss.
 */
object PrayerLog {

    private const val PREFS = "prayer_log"
    private const val KEY_ENTRIES = "entries"

    private val lock = Any()

    fun record(
        context: Context,
        prayer: Prayer,
        outcome: PrayerOutcome,
        detail: String = "",
        at: Long = System.currentTimeMillis()
    ) {
        synchronized(lock) {
            val store = prefs(context)
            val day = Instant.ofEpochMilli(at)
                .atZone(ScheduleRepository.get(context).zone())
                .toLocalDate()
                .toString()
            val entry = PrayerLogEntry(
                at = at,
                day = day,
                prayer = prayer.name,
                outcome = outcome,
                detail = detail
            )
            val next = PrayerLogCodec.append(read(context), entry, System.currentTimeMillis())
            store.edit().putString(KEY_ENTRIES, PrayerLogCodec.encode(next)).apply()
        }
    }

    /** Entries newer than [hours] ago, oldest first. */
    fun recent(context: Context, hours: Int = 48): List<PrayerLogEntry> {
        val since = System.currentTimeMillis() - hours * HOUR_MS
        return read(context).filter { it.at >= since }.sortedBy { it.at }
    }

    fun forDay(context: Context, day: String): Map<Prayer, PrayerLogEntry> =
        PrayerLogCodec.latestForDay(read(context), day)

    fun days(context: Context, limit: Int = 7): List<String> =
        PrayerLogCodec.days(read(context), limit)

    fun clear(context: Context) {
        synchronized(lock) { prefs(context).edit().remove(KEY_ENTRIES).apply() }
    }

    private fun read(context: Context): List<PrayerLogEntry> =
        PrayerLogCodec.decode(prefs(context).getString(KEY_ENTRIES, null))

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val HOUR_MS = 3_600_000L
}
