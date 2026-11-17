package com.azangoo.adhan.core

import java.time.LocalDate

/**
 * The Solar Hijri (Jalali) calendar Iran actually lives in.
 *
 * The app already carries a tabular Islamic calendar, but nothing that answers "what is today in
 * the calendar on the wall", which is what a Persian reader expects above the prayer times.
 *
 * The algorithm is the well-known arithmetic one (Borkowski / jalaali-js): a 33-year leap cycle
 * corrected by a table of break years, because the simple `year % 4` rule is wrong for this
 * calendar. Every branch below is pinned by [JalaliDateTest] on dates that can be checked against
 * a printed calendar, so a "cleaner" rewrite that breaks them fails the build instead of shipping
 * a date one day off.
 *
 * Deliberately free of `Context` and `Locale`: month names and digits belong to the screen, and
 * this stays a pure function so the 30-odd cases can run as plain JUnit.
 */
data class JalaliDate(val year: Int, val month: Int, val day: Int) {

    /** 1..7 are the 31-day months, 8..11 are 30 days, and month 12 is 29 or 30 by leap year. */
    companion object {
        private val BREAK_YEARS = intArrayOf(
            -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210,
            1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178
        )

        /**
         * Like the JDK's `%` but never negative, and like `/` but truncating towards zero.
         *
         * The algorithm below was published against C-style integer division, which truncates. Kotlin's
         * `/` floors for negatives, and year zero of this calendar sits at Julian day 1948320, so a
         * negative intermediate is reachable; using the JDK's operator would move the leap-year
         * correction by one and shift dates near a year boundary.
         */
        private fun div(a: Int, b: Int): Int {
            val q = Math.abs(a) / Math.abs(b)
            return if ((a >= 0) == (b >= 0)) q else -q
        }

        private fun mod(a: Int, b: Int): Int = a - div(a, b) * b

        /** Julian Day Number of the Gregorian date, counted the way the algorithm expects. */
        private fun toJdn(date: LocalDate): Long = date.toEpochDay() + 2_440_588L

        private fun fromJdn(jdn: Long): LocalDate = LocalDate.ofEpochDay(jdn - 2_440_588L)

        /**
         * The leap-year correction for [jy]: how many days the Jalali year starts after 20 March,
         * relative to the Gregorian new year. Also answers whether the year has 366 days.
         */
        private class Cal(val leap: Int, val gy: Int, val march: Int)

        private fun jalCal(jy: Int, withoutLeap: Boolean = false): Cal {
            val gy = jy + 621
            var leapJ = -14
            var jp = BREAK_YEARS[0]
            var jump = 0
            for (index in 1 until BREAK_YEARS.size) {
                val jm = BREAK_YEARS[index]
                jump = jm - jp
                if (jy < jm) break
                leapJ += div(jump, 33) * 8 + div(mod(jump, 33), 4)
                jp = jm
            }
            var n = jy - jp
            leapJ += div(n, 33) * 8 + div(mod(n, 33) + 3, 4)
            if (mod(jump, 33) == 4 && jump - n == 4) leapJ++
            val leapG = div(gy, 4) - div((div(gy, 100) + 1) * 3, 4) - 150
            val march = 20 + leapJ - leapG
            if (withoutLeap) return Cal(0, gy, march)
            if (jump - n < 6) n = n - jump + div(jump + 4, 33) * 33
            var leap = mod(mod(n + 1, 33) - 1, 4)
            if (leap == -1) leap = 4
            return Cal(leap, gy, march)
        }

        /** Gregorian -> Julian Day Number, straight from the published algorithm. */
        private fun g2d(gy: Int, gm: Int, gd: Int): Long {
            var d = div((gy + div(gm - 8, 6) + 100_100) * 1_461, 4).toLong() +
                div(153 * mod(gm + 9, 12) + 2, 5) + gd - 34_840_408L
            d -= div(div(gy + 100_100 + div(gm - 8, 6), 100) * 3, 4)
            return d + 752L
        }

        private fun d2g(jdn: Long): Triple<Int, Int, Int> {
            var j = 4 * jdn + 139_361_631L
            j += div((div(4 * jdn + 183_187_720L, 146_097L) * 3).toInt(), 4).toLong() * 4 - 3_908L
            val i = div((mod(j, 1_461L)).toInt(), 4) * 5 + 308
            val gd = div(mod(i.toLong(), 153L).toInt(), 5) + 1
            val gm = mod(div(i.toLong(), 153L).toInt(), 12) + 1
            val gy = div(j, 1_461L).toInt() - 100_100 + div(8 - gm, 6)
            return Triple(gy, gm, gd)
        }

        private fun mod(a: Long, b: Long): Long = a - (a / b) * b

        private fun div(a: Long, b: Long): Long = a / b

        /** True when the Jalali year has 366 days. */
        fun isLeapYear(year: Int): Boolean = jalCal(year).leap == 0

        /** 31 for months 1-6, 30 for 7-11, and 29 or 30 for Esfand. */
        fun lengthOfMonth(year: Int, month: Int): Int = when {
            month <= 6 -> 31
            month <= 11 -> 30
            isLeapYear(year) -> 30
            else -> 29
        }

        fun of(date: LocalDate): JalaliDate = ofJdn(toJdn(date))

        fun ofJdn(jdn: Long): JalaliDate {
            val gy = d2g(jdn).first
            var jy = gy - 621
            val cal = jalCal(jy)
            val jdn1f = g2d(cal.gy, 3, cal.march)
            var k = (jdn - jdn1f).toInt()
            if (k >= 0) {
                if (k <= 185) return JalaliDate(jy, 1 + div(k, 31), mod(k, 31) + 1)
                k -= 186
            } else {
                jy -= 1
                k += 179
                if (cal.leap == 1) k += 1
            }
            return JalaliDate(jy, 7 + div(k, 30), mod(k, 30) + 1)
        }

        fun toLocalDate(date: JalaliDate): LocalDate = fromJdn(toJdn(date))

        fun toJdn(date: JalaliDate): Long {
            val cal = jalCal(date.year, withoutLeap = true)
            return g2d(cal.gy, 3, cal.march) +
                (date.month - 1) * 31L - div(date.month, 7) * (date.month - 7) + date.day - 1
        }

        /** Day of the Jalali year, 1-based: what "the 60th day" style dates need. */
        fun dayOfYear(date: JalaliDate): Int {
            var total = date.day
            for (month in 1 until date.month) total += lengthOfMonth(date.year, month)
            return total
        }

        /** How many days until [target], counting today as 0 and a past target as negative. */
        fun daysUntil(today: LocalDate, target: JalaliDate): Int =
            (toLocalDate(target).toEpochDay() - today.toEpochDay()).toInt()
    }
}
