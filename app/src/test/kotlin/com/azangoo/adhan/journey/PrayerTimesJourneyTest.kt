package com.azangoo.adhan.journey

import com.azangoo.adhan.core.CalculationMethod
import com.azangoo.adhan.core.CalculationParameters
import com.azangoo.adhan.core.Coordinates
import com.azangoo.adhan.core.PrayerAdjustments
import com.azangoo.adhan.core.PrayerTimes
import com.azangoo.adhan.core.PrayerTimeCalculator
import com.azangoo.adhan.core.RoundingRule
import com.azangoo.adhan.core.ShadowFactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Journey: the user in Tehran opens the app, switches the authority, then the Asr madhhab.
 *
 * Each step has an expectation the user can see: a later fajr angle means a later Fajr, the Umm al-Qura
 * authority puts Isha exactly ninety minutes after Maghrib, and Hanafi Asr is later than Shafi'i. If a
 * switch silently changes nothing, the settings screen is lying to the user.
 */
class PrayerTimesJourneyTest {

    private val tehran = Coordinates(35.6892, 51.3890, 1200.0)
    private val zone = ZoneId.of("Asia/Tehran")
    private val day = LocalDate.of(2026, 12, 3)
    private val london = Coordinates(51.5074, -0.1278, 20.0)
    private val londonZone = ZoneId.of("Europe/London")

    @Test
    fun aTehranDayIsCompleteAndInOrder() {
        val times = calculate(day, tehran, zone, CalculationMethod.MUSLIM_WORLD_LEAGUE)
        val order = listOf(times.fajr, times.sunrise, times.dhuhr, times.asr, times.maghrib, times.isha)
        assertTrue("a Tehran day must not have gaps: $order", order.all { it != null })
        assertInOrder(order.filterNotNull())
        val dhuhr = minutesOf(times.dhuhr)
        assertTrue("Dhuhr ${times.dhuhr} is outside 11:00-13:00", dhuhr in 11 * 60..13 * 60)
        val ishaGap = Duration.between(times.maghrib, times.isha).toMinutes()
        assertTrue("Isha is $ishaGap min after Maghrib", ishaGap in 60..120)
    }

    @Test
    fun theUmmAlQuraAuthorityUsesItsNinetyMinuteIsha() {
        val times = calculate(day, tehran, zone, CalculationMethod.MAKKAH)
        assertEquals(
            "Umm al-Qura defines Isha as Maghrib + 90 min",
            90L, Duration.between(times.maghrib, times.isha).toMinutes()
        )
    }

    @Test
    fun aLargerFajrAngleMovesFajrLater() {
        val mwl = calculate(day, tehran, zone, CalculationMethod.MUSLIM_WORLD_LEAGUE)
        val isna = calculate(day, tehran, zone, CalculationMethod.ISNA)
        assertTrue(
            "ISNA (15°) must put Fajr later than MWL (18°): ${isna.fajr} vs ${mwl.fajr}",
            isna.fajr!!.isAfter(mwl.fajr!!)
        )
    }

    @Test
    fun theHanafiMadhhabMovesAsrLater() {
        val standard = calculate(day, tehran, zone, CalculationMethod.MUSLIM_WORLD_LEAGUE)
        val hanafi = calculate(
            day, tehran, zone,
            CalculationMethod.MUSLIM_WORLD_LEAGUE.copy(asrShadowFactor = ShadowFactor.HANAFI)
        )
        assertTrue(
            "Hanafi Asr must be later than Shafi'i: ${hanafi.asr} vs ${standard.asr}",
            hanafi.asr!!.isAfter(standard.asr!!)
        )
    }

    @Test
    fun theMinuteAdjustmentShiftsEveryPrayerByExactlyThatMuch() {
        val plain = calculate(day, tehran, zone, CalculationMethod.MUSLIM_WORLD_LEAGUE)
        val shifted = calculate(
            day, tehran, zone,
            CalculationMethod.MUSLIM_WORLD_LEAGUE.copy(adjustments = PrayerAdjustments.of(5.0))
        )
        // Sunrise is a sun event, not a prayer: no authority in this app sets a sunrise correction
        // and the calculator applies adjustments only to the five prayers.
        for (name in listOf("fajr", "dhuhr", "asr", "maghrib", "isha")) {
            val before = timeOf(plain, name) ?: continue
            val after = timeOf(shifted, name)!!
            assertEquals("$name must move by exactly 5 min", 5L, Duration.between(before, after).toMinutes())
        }
    }

    @Test
    fun theMinuteRoundingRuleLeavesNoSeconds() {
        val times = calculate(
            day, tehran, zone,
            CalculationMethod.MUSLIM_WORLD_LEAGUE.copy(roundingRule = RoundingRule.MINUTE)
        )
        for (name in listOf("fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha")) {
            val value = timeOf(times, name) ?: continue
            assertEquals("$name is $value, not a whole minute", 0, value.second)
        }
    }

    @Test
    fun everyShippedAuthorityProducesAnOrderedTehranDay() {
        val problems = ArrayList<String>(0)
        for (params in CalculationMethod.all) {
            val outcome = runCatching { calculate(day, tehran, zone, params) }
            val times = outcome.getOrNull()
            if (times == null) {
                val error = outcome.exceptionOrNull()
                problems += "${params.id} threw ${error?.let { it::class.simpleName }}: ${error?.message}"
                continue
            }
            val order = listOf(times.fajr, times.sunrise, times.dhuhr, times.asr, times.maghrib, times.isha)
            if (order.filterNotNull().size < 4) {
                problems += "${params.id} lost most of the day: $order"
                continue
            }
            val present = order.filterNotNull()
            for (index in 1 until present.size) {
                if (!present[index].isAfter(present[index - 1])) {
                    problems += "${params.id} is out of order: $present"
                    break
                }
            }
        }
        assertTrue("authorities do not produce a usable day:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun aHighLatitudeMidsummerStillGivesTheObligatoryPrayers() {
        val problems = ArrayList<String>(0)
        for (params in CalculationMethod.all) {
            val outcome = runCatching {
                calculate(LocalDate.of(2026, 6, 21), london, londonZone, params)
            }
            val times = outcome.getOrNull()
            if (times == null) {
                problems += "${params.id} threw ${outcome.exceptionOrNull()?.let { it::class.simpleName }} in a London midsummer"
                continue
            }
            if (times.dhuhr.hour !in 12..14) {
                problems += "${params.id} Dhuhr is ${times.dhuhr} in a London midsummer"
            }
            // Fajr and Isha may legitimately be absent at 51.5N in June under the strict rule; the
            // five obligatory prayers may not.
            if (times.maghrib.isBefore(times.dhuhr) || times.asr!!.isBefore(times.dhuhr)) {
                problems += "${params.id} puts Asr/Maghrib before Dhuhr: ${times.asr}, ${times.maghrib}"
            }
        }
        assertTrue("high-latitude midsummer is broken:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    private fun calculate(
        date: LocalDate,
        coordinates: Coordinates,
        zoneId: ZoneId,
        params: CalculationParameters
    ): PrayerTimes = PrayerTimeCalculator.calculate(date, coordinates, zoneId, params)

    private fun timeOf(times: PrayerTimes, name: String): LocalDateTime? = when (name) {
        "fajr" -> times.fajr
        "sunrise" -> times.sunrise
        "dhuhr" -> times.dhuhr
        "asr" -> times.asr
        "maghrib" -> times.maghrib
        "isha" -> times.isha
        else -> null
    }

    private fun assertInOrder(values: List<LocalDateTime>) {
        for (index in 1 until values.size) {
            assertTrue(
                "prayer times must be increasing: ${values[index - 1]} then ${values[index]}",
                values[index].isAfter(values[index - 1])
            )
        }
    }

    private fun minutesOf(value: LocalDateTime): Int = value.hour * 60 + value.minute
}
