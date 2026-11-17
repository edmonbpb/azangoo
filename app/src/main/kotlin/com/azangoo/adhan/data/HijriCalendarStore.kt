package com.azangoo.adhan.data

import android.content.Context
import com.azangoo.adhan.core.HijriCalendar

object HijriCalendarStore {
    private const val CSV = "hijri_calibration.csv"

    @Volatile
    private var loaded = false
    @Volatile
    private var calendar: HijriCalendar? = null

    fun get(context: Context): HijriCalendar? {
        if (loaded) return calendar
        return synchronized(this) {
            if (!loaded) {
                calendar = runCatching {
                    context.applicationContext.assets.open(CSV).bufferedReader().use { reader ->
                        HijriCalendar.fromCsv(reader.readText())
                    }
                }.getOrNull()
                loaded = true
            }
            calendar
        }
    }
}
