package com.azangoo.adhan.audio

/**
 * Turns the length the device reports for the chosen sound into the seconds playback is allowed.
 *
 * The Adhan is played to its real end; the numbers here exist only for the case where the stream
 * cannot report a length at all, and for the headroom that keeps a buggy stop from cutting the
 * file short. Kept free of Android types so it can be pinned by a plain unit test.
 */
object AdhanDuration {

    /** Used only when the device cannot report the file's length (0 or -1 ms). */
    const val UNKNOWN_SECONDS = 300

    /** Extra headroom on top of the real length before the failsafe stop fires. */
    const val FAILSAFE_SLACK_SECONDS = 3

    fun isKnown(durationMs: Int): Boolean = durationMs > 0

    fun playbackSeconds(durationMs: Int): Int =
        if (durationMs <= 0) UNKNOWN_SECONDS
        else ((durationMs + 999) / 1000).coerceAtLeast(1)
}
