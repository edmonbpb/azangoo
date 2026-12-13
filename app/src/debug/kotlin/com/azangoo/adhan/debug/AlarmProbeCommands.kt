package com.azangoo.adhan.debug

/**
 * The probe's wire format. The `adb` commands the tester types and [AlarmProbeReceiver] read these
 * names from one place, so the two can never drift apart.
 */
object AlarmProbeCommands {

    const val ACTION_PROBE = "com.azangoo.adhan.debug.PROBE"

    const val EXTRA_COMMAND = "command"
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_SECONDS = "seconds"
    const val EXTRA_EVENT_ID = "event_id"
}
