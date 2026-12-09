package com.azangoo.adhan.alarm

/**
 * Remembers which armed prayer instants have already sounded.
 *
 * The exact alarm and its inexact safety net fire the same event id, and from API 31 the net's
 * window is stretched to 10 minutes, so a plain time window cannot separate them from a genuine
 * re-arm. Keying on the instant the alarm was armed for does: the net shares the exact alarm's
 * instant and is refused, while a snooze or a city correction arms a new instant and is allowed.
 */
internal class DeliveryLedger(private val capacity: Int = CAPACITY) {

    private val seen = LinkedHashMap<String, Long>()

    /** True only the first time this [key] is claimed. */
    @Synchronized
    fun claim(key: String, now: Long): Boolean {
        if (seen.containsKey(key)) return false
        // Evict the oldest record, never the one a fresh claim is about to occupy: a live event
        // holds its key for as long as its stretched safety net can still arrive (~11 minutes).
        if (seen.size >= capacity) {
            seen.entries.minByOrNull { it.value }?.let { seen.remove(it.key) }
        }
        seen[key] = now
        return true
    }

    @Synchronized
    fun clear() = seen.clear()

    companion object {
        const val CAPACITY = 64

        /** Event id plus the instant it was armed for; the same id at a new instant is a new key. */
        fun keyFor(eventId: Int, triggerAt: Long, prayerName: String): String =
            if (triggerAt > 0L) "$eventId@$triggerAt" else "$eventId@$prayerName"
    }
}
