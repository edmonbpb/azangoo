package com.azangoo.adhan.data

import com.azangoo.adhan.core.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The one-shot mute is keyed on the prayer's own instant, not on the delivery's.
 *
 * An early reminder is armed at `at - lead`, and the safety net is armed after the adhan. Both must
 * still answer the same [ScheduleRepository.Event.prayerEpochMillis] as the adhan itself, otherwise
 * silencing the adhan leaves its reminder ringing a few minutes sooner (or worse, a late net escapes
 * the silence). This is the pure part of that contract; the receiver compares the stored value
 * against it.
 */
class EventPrayerInstantTest {

    private val zone = ZoneId.of("Asia/Tehran")
    private val day: LocalDate = LocalDate.of(2026, 12, 9)
    private val at: LocalDateTime = LocalDateTime.of(2026, 12, 9, 17, 42)

    private fun event(reminder: Boolean, leadMinutes: Int) = ScheduleRepository.Event(
        prayer = Prayer.MAGHRIB,
        day = day,
        at = if (reminder) at.minusMinutes(leadMinutes.toLong()) else at,
        leadMinutes = leadMinutes,
        reminder = reminder,
        zone = zone
    )

    @Test
    fun the_adhan_itself_is_keyed_on_its_own_instant() {
        assertEquals(at.atZone(zone).toInstant().toEpochMilli(), event(reminder = false, leadMinutes = 0).prayerEpochMillis)
    }

    @Test
    fun an_early_reminder_is_keyed_on_the_adhan_not_on_its_own_earlier_time() {
        val reminder = event(reminder = true, leadMinutes = 15)
        val adhan = event(reminder = false, leadMinutes = 15)
        assertEquals(
            "the reminder must share the adhan's mute key, or silencing one leaves the other ringing",
            adhan.prayerEpochMillis,
            reminder.prayerEpochMillis
        )
        assertNotEquals(
            "the reminder's own armed instant is deliberately different from the mute key",
            reminder.epochMillis,
            reminder.prayerEpochMillis
        )
    }

    @Test
    fun the_mute_key_does_not_move_with_the_lead_minutes() {
        val oneReminder = event(reminder = true, leadMinutes = 5)
        val another = event(reminder = true, leadMinutes = 30)
        assertEquals(oneReminder.prayerEpochMillis, another.prayerEpochMillis)
    }
}
