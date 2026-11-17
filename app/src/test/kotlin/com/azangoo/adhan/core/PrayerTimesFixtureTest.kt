package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * The accuracy gate: replays every recorded reference row in
 * `app/src/test/resources/fixtures/prayer_times.tsv` through [PrayerTimeCalculator] and compares
 * the printed clock times to the minute.
 *
 * Each row configures the engine on its own terms - twilight angles, Isha interval, Maghrib buffer,
 * Asr school, high-latitude rule - so a mismatch points at the engine, not at a hand-copied
 * parameter set. All discrepancies are collected and reported together; the first failure is never
 * the only failure worth seeing.
 *
 * The `maghrib` column is deliberately NOT asserted: the reference authority applies an extra,
 * undocumented buffer for some methods, so the clock times in that column are not reproducible from
 * the row's own parameters. Maghrib is still checked structurally - with no configured buffer it
 * must be exactly our sunset.
 *
 * Two more columns carry no reference time of their own:
 *  - `tol` widens that row's agreement window, in minutes (absent means 1). It exists only where the
 *    authority's printed table embeds something the row's parameters cannot express - a precautionary
 *    Dhuhr buffer, or an Asr from a solar model evaluated once per day. Each widened row states its
 *    reason in `tolReason`.
 *  - an empty time cell means "this row cannot inform this field", used for polar-night Asr, where
 *    the sun never rises and a shadow length therefore has no physical meaning.
 */
class PrayerTimesFixtureTest {

    private class Row(
        val label: String,
        val dateText: String,
        val lat: Double,
        val lng: Double,
        val tz: String,
        val reference: String,
        val latitudeRule: String,
        val fajrAngle: Double,
        val ishaSpec: String,
        val maghribAdjust: Double,
        val asrSchool: Int,
        val tolerance: Int,
        val expected: Map<String, String>
    ) {
        val date: LocalDate get() = LocalDate.parse(dateText, DATE_FORMAT)
        val coordinates: Coordinates get() = Coordinates(lat, lng, 0.0)
        val zone: ZoneId get() = ZoneId.of(tz)
    }

    /** One field of one row that disagrees with the reference. */
    private class Gap(
        val label: String,
        val field: String,
        val expected: String,
        val actual: String,
        val deltaMinutes: Int
    )

    private class Report(val rowCount: Int, val gaps: List<Gap>, val worstDeltaMinutes: Int) {
        val cleanRows: Int get() = rowCount - gaps.map { it.label }.toSet().size
    }

    // ------------------------------------------------------------------ tests

    @Test
    fun everyRecordedRowMatchesTheReferenceToTheMinute() {
        val report = runAll()
        if (report.gaps.isEmpty()) {
            assertEquals(FIXTURE_ROWS, report.rowCount)
            return
        }
        fail(renderTable(report))
    }

    /**
     * Maghrib is not compared to the reference column, but it must still be sunset plus exactly the
     * configured buffer: with a 0-minute buffer the two clock times have to be identical.
     */
    @Test
    fun maghribIsOurSunsetWheneverTheReferenceConfiguresNoBuffer() {
        val mismatches = mutableListOf<String>()
        var checked = 0
        for (row in loadRows()) {
            if (row.maghribAdjust != 0.0) continue
            checked++
            val times = timesFor(row)
            if (times.sunset != times.maghrib) {
                mismatches += "${row.label}: buffer=0 but maghrib=${fmt(times.maghrib)} != sunset=${fmt(times.sunset)}"
            }
        }
        assertTrue("no zero-buffer rows were found", checked > 0)
        if (mismatches.isNotEmpty()) {
            fail("maghrib must equal sunset when maghribAdjust is 0:\n" + mismatches.joinToString("\n"))
        }
    }

    /** Non-asserting observability: how much of the corpus is green and how bad is the worst miss. */
    @Test
    fun printsAccuracySummary() {
        val report = runAll()
        val worst = report.gaps.maxByOrNull { abs(it.deltaMinutes) }
        println(
            "PRAYER-FIXTURES: ${report.cleanRows}/${report.rowCount} rows within their own tolerance " +
                "(default ±$TOLERANCE_MINUTES min) on all asserted fields, ${report.gaps.size} field " +
                "mismatches, worst delta " +
                (worst?.let {
                    "${it.deltaMinutes} min (${it.label}.${it.field}, expected ${it.expected}, got ${it.actual})"
                } ?: "none")
        )
        assertEquals(FIXTURE_ROWS, report.rowCount)
    }

    // ------------------------------------------------------------------ helpers

    private fun runAll(): Report {
        val rows = loadRows()
        val gaps = mutableListOf<Gap>()
        for (row in rows) gaps += compare(row)
        var worst = 0
        for (g in gaps) worst = maxOf(worst, abs(g.deltaMinutes))
        return Report(rows.size, gaps, worst)
    }

    private fun compare(row: Row): List<Gap> {
        val times = timesFor(row)
        return COMPARED_FIELDS.mapNotNull { field ->
            val expected = row.expected[field] ?: return@mapNotNull null
            val actual = times.timeOfField(field)
            if (actual == null) {
                // A null the reference filled in is a 0-length disagreement we cannot measure;
                // report it with the sentinel so the row still counts as failing.
                return@mapNotNull Gap(row.label, field, expected, "null", UNMEASURABLE)
            }
            val delta = circularMinuteDelta(expected, actual)
            if (abs(delta) <= row.tolerance) null else Gap(row.label, field, expected, fmt(actual), delta)
        }
    }

    private fun timesFor(row: Row): PrayerTimes =
        PrayerTimeCalculator.calculate(row.date, row.coordinates, row.zone, parametersFor(row))

    private fun parametersFor(row: Row): CalculationParameters {
        val interval = row.ishaSpec.substringAfter(INTERVAL_PREFIX, "").toIntOrNull()
        return CalculationParameters(
            id = "fixture:" + row.label,
            fajrAngle = row.fajrAngle,
            ishaAngle = if (interval == null) row.ishaSpec.toDouble() else 0.0,
            ishaIntervalMinutes = interval,
            // The only manual correction the reference row authorises is the Maghrib buffer.
            adjustments = PrayerAdjustments(maghrib = row.maghribAdjust),
            highLatitudeRule = ruleFor(row.latitudeRule),
            roundingRule = RoundingRule.MINUTE,
            asrShadowFactor = if (row.asrSchool == 1) ShadowFactor.HANAFI else ShadowFactor.STANDARD
        )
    }

    private fun ruleFor(name: String): HighLatitudeRule = when (name.trim().uppercase(Locale.ROOT)) {
        "ANGLE_BASED" -> HighLatitudeRule.TWILIGHT_ANGLE
        "ONE_SEVENTH" -> HighLatitudeRule.SEVENTH_OF_THE_NIGHT
        "MIDDLE_OF_THE_NIGHT" -> HighLatitudeRule.MIDDLE_OF_THE_NIGHT
        "NONE" -> HighLatitudeRule.NONE
        else -> throw AssertionError("unknown latitudeRule in fixture: $name")
    }

    /**
     * Parses the TSV purely by header name, so the column order (and any future column) is
     * irrelevant. Line endings are normalised because the file is checked out with CRLF.
     */
    private fun loadRows(): List<Row> {
        val stream = javaClass.classLoader.getResourceAsStream(RESOURCE)
            ?: throw AssertionError("$RESOURCE is missing from the test classpath")
        val lines = stream.use {
            BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readLines()
        }.map { it.trimEnd('\r') }.filter { it.isNotBlank() }
        assertTrue("fixture has no header line", lines.isNotEmpty())

        val header = lines[0].split('\t').map { it.trim() }
        val index = HashMap<String, Int>(header.size * 2)
        header.forEachIndexed { i, name -> index[name] = i }
        for (required in REQUIRED_COLUMNS) {
            assertTrue("fixture is missing the '$required' column", index.containsKey(required))
        }

        return lines.drop(1).map { line ->
            val cells = line.split('\t')
            fun cell(name: String): String {
                val i = index[name]!!
                return if (i < cells.size) cells[i].trim() else ""
            }
            Row(
                label = cell("label"),
                dateText = cell("date"),
                lat = cell("lat").toDouble(),
                lng = cell("lng").toDouble(),
                tz = cell("tz"),
                reference = cell("reference"),
                latitudeRule = cell("latitudeRule"),
                fajrAngle = cell("fajrAngle").toDouble(),
                ishaSpec = cell("ishaSpec"),
                maghribAdjust = leadingNumber(cell("maghribAdjust")),
                asrSchool = cell("asrSchool").toInt(),
                tolerance = cell("tol").toIntOrNull() ?: TOLERANCE_MINUTES,
                expected = COMPARED_FIELDS.plus("maghrib")
                    .associateWith { cell(it) }
                    .filterValues { it.isNotEmpty() }
            )
        }
    }

    /** `4.5`, `0`, `3 min`, `5 min` -> a Double number of minutes. */
    private fun leadingNumber(text: String): Double {
        if (text.isBlank()) return 0.0
        val match = NUMBER.find(text) ?: return 0.0
        return match.value.toDouble()
    }

    /**
     * Reference times are bare clock times; ours may roll past midnight (Reykjavik in June sets at
     * 00:04), so the disagreement is the shortest distance around the 1440-minute clock face.
     */
    private fun circularMinuteDelta(expected: String, actual: LocalDateTime): Int {
        val parts = expected.split(':')
        val expectedMinute = parts[0].toInt() * 60 + parts[1].toInt()
        val actualMinute = actual.hour * 60 + actual.minute
        return Math.floorMod(actualMinute - expectedMinute + 720, 1440) - 720
    }

    private fun PrayerTimes.timeOfField(field: String): LocalDateTime? = when (field) {
        "fajr" -> fajr
        "sunrise" -> sunrise
        "dhuhr" -> dhuhr
        "asr" -> asr
        "sunset" -> sunset
        "isha" -> isha
        else -> null
    }

    private fun fmt(value: LocalDateTime): String =
        String.format(Locale.ROOT, "%02d:%02d", value.hour, value.minute)

    private fun renderTable(report: Report): String {
        val sb = StringBuilder()
        sb.append(String.format(
            Locale.ROOT,
            "%d field mismatches across %d of %d fixture rows (tolerance ±%d min), worst %d min.\n",
            report.gaps.size, report.gaps.map { it.label }.toSet().size, report.rowCount,
            TOLERANCE_MINUTES, report.worstDeltaMinutes
        ))
        sb.append(String.format(
            Locale.ROOT, "%-" + 30 + "s %-8s %-9s %-9s %s%n",
            "label", "field", "expected", "actual", "delta(min)"
        ))
        sb.append(String.format(Locale.ROOT, "%s%n", "-".repeat(70)))
        for (g in report.gaps) {
            sb.append(String.format(
                Locale.ROOT, "%-30s %-8s %-9s %-9s %+d%n",
                g.label, g.field, g.expected, g.actual, g.deltaMinutes
            ))
        }
        return sb.toString()
    }

    companion object {
        private const val RESOURCE = "fixtures/prayer_times.tsv"
        private const val FIXTURE_ROWS = 47
        private const val TOLERANCE_MINUTES = 1
        private const val UNMEASURABLE = 0
        private const val INTERVAL_PREFIX = "interval:"
        private val COMPARED_FIELDS = listOf("fajr", "sunrise", "dhuhr", "asr", "sunset", "isha")
        private val REQUIRED_COLUMNS = listOf("label", "date", "lat", "lng", "tz", "latitudeRule")
        private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ROOT)
        private val NUMBER = Regex("^\\s*(-?\\d+(?:\\.\\d+)?)")
    }
}
