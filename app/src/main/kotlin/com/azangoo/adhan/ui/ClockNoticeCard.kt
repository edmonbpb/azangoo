package com.azangoo.adhan.ui

import android.content.Context
import android.provider.Settings
import com.azangoo.adhan.R
import com.azangoo.adhan.core.ClockCheck
import com.azangoo.adhan.core.ClockLabels
import com.azangoo.adhan.core.ClockNotice
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.util.TimeFormat
import java.time.Instant
import java.time.ZoneId

/**
 * The text of the clock-notice card, built once and shared verbatim between the main screen and the
 * onboarding clock step. The main screen used to build all of this inline; extracting it keeps the
 * wizard's clock step from duplicating an ~80-line block whose wording, argument order and
 * digit/direction handling are load-bearing.
 *
 * The holder carries strings, not `View` updates, precisely so the main screen and the wizard can
 * each apply it to their own views without duplicating the text-building.
 */
data class ClockNoticeCard(
    /** Whether the warning card should be shown at all (a zone mismatch or a manual clock). */
    val visible: Boolean,
    val title: String,
    val body: String,
    /** The numbered "open settings / turn on" steps, or null when there are no steps. */
    val steps: String?,
    /** The label of the "open Date & time" button. */
    val buttonLabel: String
)

object ClockNoticeCardBuilder {

    /**
     * Reads the clock the same way the main screen did, and returns the fully-built card (or the
     * "not visible" default when there is no warning). The caller only has to assign these values to
     * its own views.
     */
    fun build(
        context: Context,
        schedule: ScheduleRepository,
        settings: SettingsStore
    ): ClockNoticeCard {
        val officialZone = runCatching { schedule.zone() }.getOrNull()
        val autoTime = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 1) != 0
        }.getOrDefault(true)
        val autoZone = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME_ZONE, 1) != 0
        }.getOrDefault(true)
        val notice = officialZone?.let {
            ClockCheck.at(Instant.now(), ZoneId.systemDefault(), it, autoTime, autoZone)
        }
        if (notice == null || !notice.isWarning) return hidden()

        val locale = context.resources.configuration.locales[0]
        val bidi = androidx.core.text.BidiFormatter.getInstance(locale)
        val labels = ClockLabels.forSystem()
        val rawDateTime = ClockSettings.screenLabel(context) ?: labels.dateAndTime

        // Wrap injected system labels and terms with BidiFormatter to isolate English/LTR spans within Persian/RTL sentences.
        val dateTime = bidi.unicodeWrap(rawDateTime)
        val autoTimeLabel = bidi.unicodeWrap(labels.automaticDateAndTime)
        val autoZoneLabel = bidi.unicodeWrap(labels.automaticTimeZone)
        val minutesStr = TimeFormat.number(notice.minutesAway.toInt(), locale)
        val rawPlace = if (settings.cityName.isBlank()) schedule.positionLabel(context) else settings.cityName
        val place = bidi.unicodeWrap(rawPlace)
        val devOffset = bidi.unicodeWrap(notice.formattedDeviceOffset)
        val offOffset = bidi.unicodeWrap(notice.formattedOfficialOffset)

        val title = when (notice.kind) {
            ClockNotice.Kind.ZONE_MISMATCH -> context.getString(R.string.clock_notice_title_zone, place)
            else -> context.getString(R.string.clock_notice_title_manual)
        }

        val body = when (notice.kind) {
            ClockNotice.Kind.ZONE_MISMATCH -> {
                val mainBody = when {
                    notice.isAhead -> context.getString(
                        R.string.clock_notice_body_zone_ahead, devOffset, minutesStr, place, offOffset
                    )
                    notice.isBehind -> context.getString(
                        R.string.clock_notice_body_zone_behind, devOffset, minutesStr, place, offOffset
                    )
                    else -> context.getString(
                        R.string.clock_notice_body_zone, devOffset, place, offOffset, minutesStr
                    )
                }
                if (autoTime && autoZone) {
                    mainBody + "\n\n" + context.getString(R.string.clock_notice_hint_wrong_city)
                } else {
                    mainBody
                }
            }
            else -> when {
                !autoTime && !autoZone -> context.getString(
                    R.string.clock_notice_body_manual_both, autoTimeLabel, autoZoneLabel
                )
                !autoTime -> context.getString(R.string.clock_notice_body_manual, autoTimeLabel)
                else -> context.getString(R.string.clock_notice_body_manual_zone, autoZoneLabel)
            }
        }

        val steps = notice.steps
        val stepsText = if (steps.isEmpty()) {
            null
        } else {
            steps.mapIndexed { index, step ->
                val action = when (step) {
                    ClockNotice.Step.OPEN_SETTINGS -> context.getString(
                        R.string.clock_notice_step_open_screen, dateTime
                    )
                    ClockNotice.Step.ENABLE_AUTO_TIME -> context.getString(
                        R.string.clock_notice_step_turn_on, autoTimeLabel
                    )
                    ClockNotice.Step.ENABLE_AUTO_ZONE -> context.getString(
                        R.string.clock_notice_step_turn_on, autoZoneLabel
                    )
                }
                context.getString(R.string.clock_notice_step, TimeFormat.number(index + 1, locale), action)
            }.joinToString("\n")
        }

        val buttonLabel = context.getString(R.string.clock_notice_open, dateTime)

        return ClockNoticeCard(
            visible = true,
            title = title,
            body = body,
            steps = stepsText,
            buttonLabel = buttonLabel
        )
    }

    private fun hidden(): ClockNoticeCard = ClockNoticeCard(
        visible = false, title = "", body = "", steps = null, buttonLabel = ""
    )
}
