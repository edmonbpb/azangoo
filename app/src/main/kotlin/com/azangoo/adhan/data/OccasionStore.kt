package com.azangoo.adhan.data

import android.content.Context

/**
 * Reads `assets/events.csv` exactly once and hands the parsed occasions to every caller.
 *
 * The file lives in the APK, so a failure here means a broken package rather than a broken
 * download: there is nothing to retry and nothing to warn about. Any failure — asset missing,
 * unreadable, IO error — therefore yields an empty list instead of an exception, and the app
 * simply shows a calendar without holidays. A file whose rows are all garbage is not a
 * failure: [CalendarEvents.parse] already skips malformed rows and returns what it could read.
 */
object OccasionStore {
    private const val CSV = "events.csv"

    @Volatile
    private var loaded = false
    @Volatile
    private var occasions: List<Occasion> = emptyList()

    fun get(context: Context): List<Occasion> {
        if (loaded) return occasions
        return synchronized(this) {
            if (!loaded) {
                occasions = runCatching {
                    context.applicationContext.assets.open(CSV).bufferedReader().use { reader ->
                        CalendarEvents.parse(reader.readText())
                    }
                }.getOrDefault(emptyList())
                loaded = true
            }
            occasions
        }
    }
}
