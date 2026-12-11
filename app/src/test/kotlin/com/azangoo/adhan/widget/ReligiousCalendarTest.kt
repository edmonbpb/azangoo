package com.azangoo.adhan.widget

import com.azangoo.adhan.core.HijriDate
import com.azangoo.adhan.core.JalaliDate
import com.azangoo.adhan.core.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReligiousCalendarTest {

    @Test
    fun shamsiWeek_always_starts_on_saturday_and_marks_today() {
        val thursday = LocalDate.of(2026, 12, 10)
        val week = ReligiousCalendar.shamsiWeek(thursday) { HijriDate.of(it) }
        assertEquals(7, week.size)
        assertEquals(0, week.first().weekdayIndex)
        assertEquals(6, week.last().weekdayIndex)
        assertEquals(1, week.count { it.isToday })
        assertEquals(thursday, week.first { it.isToday }.date)
    }

    @Test
    fun nearestReligiousOccasion_returns_zero_days_when_today_is_occasion() {
        val today = LocalDate.of(2026, 12, 10)
        val nearest = ReligiousCalendar.nearestReligiousOccasion(today) {
            // Force 1 Rajab on today
            if (it == today) HijriDate(1448, 7, 1) else HijriDate(1448, 7, 2)
        }
        assertNotNull(nearest)
        assertEquals(0, nearest!!.daysLeft)
    }

    @Test
    fun nearestReligiousOccasion_counts_days_until_muharram() {
        val today = LocalDate.of(2026, 6, 15)
        val nearest = ReligiousCalendar.nearestReligiousOccasion(today) { date ->
            when (date) {
                today -> HijriDate(1447, 12, 28)
                today.plusDays(1) -> HijriDate(1447, 12, 29)
                else -> HijriDate(1448, 1, 1)
            }
        }
        assertNotNull(nearest)
        assertEquals(2, nearest!!.daysLeft)
        assertTrue(nearest.titleFa.contains("محرم"))
    }

    @Test
    fun taqibForPrayer_provides_valid_targets_for_five_daily_prayers() {
        for (prayer in listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)) {
            val taqib = ReligiousCalendar.taqibForPrayer(prayer)
            assertTrue(taqib.arabic.isNotBlank())
            assertTrue(taqib.targetCount > 0)
        }
        assertEquals(10, ReligiousCalendar.taqibForPrayer(Prayer.FAJR).targetCount)
        assertEquals(70, ReligiousCalendar.taqibForPrayer(Prayer.ASR).targetCount)
        assertEquals(3, ReligiousCalendar.taqibForPrayer(Prayer.MAGHRIB).targetCount)
    }

    @Test
    fun shamsiOccasion_detects_nowruz_and_doctors_day() {
        val nowruz = JalaliDate(1405, 1, 1)
        val occ = ReligiousCalendar.shamsiOccasion(nowruz)
        assertNotNull(occ)
        assertTrue(occ!!.titleFa.contains("نوروز"))
        val doctorsDay = ReligiousCalendar.shamsiOccasion(JalaliDate(1405, 6, 1))
        assertNotNull(doctorsDay)
        assertEquals("روز پزشک", doctorsDay!!.titleFa)
        assertEquals("روز دانشجو", ReligiousCalendar.stripDateSuffix("روز دانشجو (۱۶ آذر)"))
    }
}
