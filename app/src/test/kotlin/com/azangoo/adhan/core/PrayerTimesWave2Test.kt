package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PrayerTimesWave2Test {

    @Test
    fun previousBeforeReturnsIshaAfterIshaTime() {
        val zone = ZoneId.of("Asia/Tehran")
        val date = LocalDate.of(2026, 6, 15)
        val times = PrayerTimeCalculator.calculate(
            date = date,
            coordinates = Coordinates(35.6892, 51.3890, 1189.0),
            zone = zone,
            params = CalculationMethod.MUSLIM_WORLD_LEAGUE
        )

        val isha = times.isha
        assertNotNull("Expected non-null Isha for Tehran", isha)

        val afterIsha = isha!!.plusMinutes(20)
        assertEquals(isha, times.previousBefore(afterIsha))
        assertEquals(isha, times.previousBefore(isha))

        val betweenMaghribAndIsha = times.maghrib.plusMinutes(5)
        assertEquals(times.maghrib, times.previousBefore(betweenMaghribAndIsha))
    }

    @Test
    fun previousBeforeFallsBackToMaghribWhenIshaIsNull() {
        val zone = ZoneId.of("Asia/Tehran")
        val date = LocalDate.of(2026, 6, 15)
        val calculated = PrayerTimeCalculator.calculate(
            date = date,
            coordinates = Coordinates(35.6892, 51.3890, 1189.0),
            zone = zone,
            params = CalculationMethod.MUSLIM_WORLD_LEAGUE
        )
        val withoutIsha = calculated.copy(isha = null)

        assertEquals(withoutIsha.maghrib, withoutIsha.previousBefore(withoutIsha.maghrib.plusHours(2)))
    }
}
