package com.azangoo.adhan.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.azangoo.adhan.Intents
import com.azangoo.adhan.alarm.AlarmScheduler
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.ScheduleRepository
import java.time.LocalDateTime

/**
 * Debug-only relay that makes [com.azangoo.adhan.alarm.AlarmReceiver] reachable from `adb`.
 *
 * The production receiver is `exported="false"`, so `am broadcast` cannot reach it on a non-rooted
 * phone. This receiver accepts an exported probe broadcast and re-sends the *real*, explicitly
 * addressed alarm intent from inside the app's own UID, which the platform allows. Production code
 * is untouched; the class only exists in the `debug` source set.
 *
 * Commands: `play` delivers immediately (delivery test), `schedule` arms a real exact alarm
 * `seconds` from now (on-time test).
 */
class AlarmProbeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // A crashing probe would look like a product bug in the test report, so nothing escapes.
        runCatching { handle(context.applicationContext, intent) }
            .onFailure { Log.i(TAG, "probe failed: $it") }
    }

    private fun handle(context: Context, intent: Intent) {
        val command = intent.getStringExtra(AlarmProbeCommands.EXTRA_COMMAND)
        when (command) {
            "play" -> play(context, intent)
            "schedule" -> schedule(context, intent)
            else -> Log.i(TAG, "unknown command '$command'; nothing to do")
        }
    }

    /** Re-send the real alarm intent now; a fresh id keeps the delivery ledger from swallowing it. */
    private fun play(context: Context, intent: Intent) {
        val zone = ScheduleRepository.get(context).zone()
        val now = LocalDateTime.now(zone)
        val event = ScheduleRepository.Event(prayer(intent), now.toLocalDate(), now, 0, false, zone)
        val id = intent.getIntExtra(
            AlarmProbeCommands.EXTRA_EVENT_ID,
            System.currentTimeMillis().toInt()
        )
        val alarm = Intents.alarm(context, event).apply { putExtra(Intents.EXTRA_EVENT_ID, id) }
        context.sendBroadcast(alarm)
        Log.i(TAG, "play ${event.prayer} id=$id at $now")
    }

    /** Arm a real exact alarm through the production scheduler and let the OS deliver it. */
    private fun schedule(context: Context, intent: Intent) {
        val zone = ScheduleRepository.get(context).zone()
        val seconds = intent.getIntExtra(AlarmProbeCommands.EXTRA_SECONDS, DEFAULT_SECONDS)
            .coerceIn(MIN_SECONDS, MAX_SECONDS)
        val at = LocalDateTime.now(zone).plusSeconds(seconds.toLong())
        val event = ScheduleRepository.Event(prayer(intent), at.toLocalDate(), at, 0, false, zone)
        val armed = AlarmScheduler.scheduleEvent(context, event)
        Log.i(TAG, "schedule ${event.prayer} at $at (${event.epochMillis} ms) armed=$armed")
    }

    private fun prayer(intent: Intent): Prayer =
        runCatching {
            Prayer.valueOf(intent.getStringExtra(AlarmProbeCommands.EXTRA_PRAYER) ?: Prayer.FAJR.name)
        }.getOrDefault(Prayer.FAJR)

    private companion object {
        const val TAG = "AlarmProbe"
        const val DEFAULT_SECONDS = 120
        const val MIN_SECONDS = 5
        const val MAX_SECONDS = 3600
    }
}
