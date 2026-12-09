package com.azangoo.adhan.data

import android.content.Context
import com.azangoo.adhan.core.Coordinates
import com.azangoo.adhan.core.PrayerTimeCalculator
import com.azangoo.adhan.core.PrayerTimes
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Turns settings into concrete prayer instants and, from those, the ordered list of things the
 * alarm layer has to wake up for. Both the UI and the scheduler go through here so the countdown
 * the user sees can never drift from the alarm that actually fires.
 */
class ScheduleRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val settings = SettingsStore.get(appContext)

    fun zone(): ZoneId {
        val id = settings.timezoneId
        if (id.isNotEmpty()) runCatching { ZoneId.of(id) }.getOrNull()?.let { return it }
        return ZoneId.systemDefault()
    }

    fun coordinates(): Coordinates =
        Coordinates(settings.latitude, settings.longitude, settings.elevationMeters)

    fun timesFor(date: LocalDate): PrayerTimes = PrayerTimeCalculator.calculate(
        date = date,
        coordinates = coordinates(),
        zone = zone(),
        params = settings.calculationParams,
        imsakMinutes = settings.imsakMinutes
    )

    fun today(): PrayerTimes = timesFor(LocalDate.now(zone()))

    fun atMoment(moment: LocalDateTime): PrayerTimes = timesFor(moment.toLocalDate())

    /**
     * A scheduled wake-up: either the prayer itself (play Adhan) or the early reminder.
     *
     * [id] is stable across recomputes for a given prayer+instant, which is what lets
     * AlarmManager cancel-and-replace without duplicating alarms.
     */
    data class Event(
        val prayer: com.azangoo.adhan.core.Prayer,
        val day: LocalDate,
        val at: LocalDateTime,
        val leadMinutes: Int,
        val reminder: Boolean,
        /** The civil zone [at] is expressed in; the selected city's zone, not the device's. */
        val zone: ZoneId = ZoneId.systemDefault()
    ) {
        val epochMillis: Long
            get() = at.atZone(zone).toInstant().toEpochMilli()

        /**
         * The prayer's own instant. A reminder fires [leadMinutes] before it, so it adds that back;
         * the one-shot mute is keyed on this so silencing an adhan also silences its reminder.
         */
        val prayerAt: LocalDateTime
            get() = if (reminder) at.plusMinutes(leadMinutes.toLong()) else at

        val prayerEpochMillis: Long
            get() = prayerAt.atZone(zone).toInstant().toEpochMilli()

        val id: Int
            get() = (prayer.name + day + leadMinutes + (if (reminder) "r" else "a")).hashCode()
    }

    /**
     * Events from [from] up to [days] days ahead, in chronological order, skipping prayers the
     * user disabled and reminders they did not ask for.
     */
    fun upcoming(from: LocalDateTime, days: Int = 2): List<Event> {
        val enabled = settings.enabledPrayers
        if (enabled.isEmpty()) return emptyList()
        val zone = zone()
        val after = from.atZone(zone).toInstant().toEpochMilli()
        val out = ArrayList<Event>(days * 10)
        val start = from.toLocalDate()
        for (offset in 0..days) {
            val day = start.plusDays(offset.toLong())
            val times = timesFor(day)
            for (prayer in enabled) {
                val at = times.timeOf(prayer) ?: continue
                val event = Event(prayer, day, at, 0, false, zone)
                if (event.epochMillis > after) out += event
                val lead = settings.preReminderMinutes(prayer)
                if (lead > 0) {
                    val reminder = event.copy(
                        at = at.minusMinutes(lead.toLong()),
                        leadMinutes = lead,
                        reminder = true
                    )
                    if (reminder.epochMillis > after) out += reminder
                }
            }
        }
        return out.sortedBy { it.epochMillis }
    }

    fun next(from: LocalDateTime = LocalDateTime.now(zone())): Event? = upcoming(from, 2).firstOrNull()

    /**
     * The next prayer, the civil instant it falls on (which can be tomorrow's), and what is left
     * from the moment it was computed. The instant travels with the duration so a UI that prints
     * "at 4:29" cannot print today's already-past one.
     */
    data class NextPrayer(
        val prayer: com.azangoo.adhan.core.Prayer,
        val at: LocalDateTime,
        val duration: Duration
    )

    /**
     * Next prayer from [now] on. Returns null only when every prayer is disabled.
     */
    fun countdown(now: LocalDateTime = LocalDateTime.now(zone())): NextPrayer? {
        val enabled = settings.enabledPrayers
        val zone = zone()
        val nowZoned = now.atZone(zone)
        timesFor(now.toLocalDate()).timeForNext(now, enabled)?.let { (prayer, at) ->
            return NextPrayer(prayer, at, Duration.between(nowZoned, at.atZone(zone)))
        }
        val tomorrow = timesFor(now.toLocalDate().plusDays(1))
        for (prayer in com.azangoo.adhan.core.Prayer.alarmOrder) {
            if (prayer !in enabled) continue
            val at = tomorrow.timeOf(prayer) ?: continue
            return NextPrayer(prayer, at, Duration.between(nowZoned, at.atZone(zone)))
        }
        return null
    }

    /**
     * Where the position came from, for the label under the city name.
     *
     * The strings are resolved from the caller's [context], never from the cached
     * applicationContext: this instance outlives any single language choice, so a cached context
     * would keep resolving them in whatever language was current when the singleton was created.
     */
    fun positionLabel(context: Context): String {
        val city = settings.cityName
        return when {
            city.isNotEmpty() -> city
            settings.locationMode == SettingsStore.MODE_GPS -> context.getString(
                com.azangoo.adhan.R.string.current_location
            )
            else -> context.getString(com.azangoo.adhan.R.string.not_set)
        }
    }

    companion object {
        @Volatile
        private var instance: ScheduleRepository? = null

        fun get(context: Context): ScheduleRepository =
            instance ?: synchronized(this) {
                instance ?: ScheduleRepository(context.applicationContext).also { instance = it }
            }
    }
}
