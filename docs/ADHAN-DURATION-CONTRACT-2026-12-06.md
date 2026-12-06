# CONTRACT — Adhan plays to the real end of the chosen file (2026-12-06)

Read this whole file before editing. It is the only source of truth. Do not invent extra scope.

## Goal

Remove the user-facing "Adhan length" setting. Playback, the progress bar, the countdown text,
the auto-close of the Adhan screen and the lifetime of the alert notification must all follow the
**real duration of the selected sound file**, with one small failsafe when the device cannot report
a length. A 10-minute ceiling is explicitly NOT wanted.

## Hard rules for every agent

- Touch ONLY the files listed in your own section. Another agent owns the rest; a file you were not
  given is someone else's work.
- Do NOT run Gradle, do NOT install on a device, do NOT commit, do NOT edit docs or relay files.
- No new dependencies. Kotlin only, same style as the surrounding code (short WHY comments only).
- Keep every existing public behaviour that this contract does not explicitly change.
- When done, report: files changed, and any place where the contract was ambiguous or contradicted
  the real code — do not silently improvise.

## Shared API (defined by Agent A, used by Agent B)

New object `com.azangoo.adhan.audio.AdhanDuration`:

```kotlin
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
```

`AdhanPlayer` gains `val lastPlaybackSeconds: Int` (public read, private set) holding the resolved
length of the current real playback in seconds; 0 before/after a playback. `AdhanPlayer.start()`
loses its `maxSeconds` parameter.

New intent key in `com.azangoo.adhan.Intents`: `const val EXTRA_TOTAL_SECONDS = "total_seconds"`.

---

## Agent A — audio package

Files (only these):
- NEW `app/src/main/kotlin/com/azangoo/adhan/audio/AdhanDuration.kt`
- EDIT `app/src/main/kotlin/com/azangoo/adhan/audio/AdhanPlayer.kt`
- NEW `app/src/test/kotlin/com/azangoo/adhan/audio/AdhanDurationTest.kt`

1. Create `AdhanDuration.kt` exactly as in the Shared API section above (same package, no Android
   imports).
2. Edit `AdhanPlayer.kt`:
   - `start()` signature becomes `start(spec: SoundSpec, volumeOverride: Float = -1f,
     fadeSeconds: Int = FADE_SECONDS, onFinished: () -> Unit): Boolean` — the `maxSeconds`
     parameter is gone. Add `var lastPlaybackSeconds: Int = 0; private set` near `maxSeconds`.
   - At the very top of `start()` (right after `stop()`), set `lastPlaybackSeconds = 0`.
   - Delete `this.maxSeconds = maxSeconds.coerceAtLeast(5)`.
   - Immediately after `media.prepare()` and before the completion/error listeners:
     ```kotlin
     val reported = runCatching { media.duration }.getOrDefault(0)
     maxSeconds = AdhanDuration.playbackSeconds(reported)
     lastPlaybackSeconds = maxSeconds
     ```
   - The delayed stop becomes
     `mainHandler.postDelayed(realStopTask, (maxSeconds + AdhanDuration.FAILSAFE_SLACK_SECONDS) * 1000L)`.
   - First line of `finishAfterFade()`: `mainHandler.removeCallbacks(realStopTask)`.
   - `preview()` and `progress()` stay exactly as they are (preview still sets `maxSeconds = seconds`).
3. Create `AdhanDurationTest.kt` (plain JUnit4, no Robolectric): assert `playbackSeconds(0) == 300`,
   `playbackSeconds(-1) == 300`, `playbackSeconds(64_000) == 64`, `playbackSeconds(131_000) == 131`,
   `playbackSeconds(500) == 1`, `playbackSeconds(1_000) == 1`, `playbackSeconds(1_001) == 2`, and
   `isKnown` true only for `> 0`.

---

## Agent B — alarm, notification, Adhan screen

Files (only these):
- EDIT `app/src/main/kotlin/com/azangoo/adhan/Intents.kt`
- EDIT `app/src/main/kotlin/com/azangoo/adhan/notif/Notifier.kt`
- EDIT `app/src/main/kotlin/com/azangoo/adhan/alarm/AdhanService.kt`
- EDIT `app/src/main/kotlin/com/azangoo/adhan/ui/AdhanActivity.kt`

1. `Intents.kt`: add `const val EXTRA_TOTAL_SECONDS = "total_seconds"` next to `EXTRA_PLAYING`.
   `Notifier.kt`: replace `.setTimeoutAfter(settings.adhanDurationSeconds * 1000L + 60_000L)` with
   `.setTimeoutAfter(ALERT_TIMEOUT_MS)` and add `private const val ALERT_TIMEOUT_MS = 5 * 60_000L`
   inside `object Notifier`. Leave everything else in both files alone.
2. `AdhanService.kt`:
   - Add `import com.azangoo.adhan.audio.AdhanDuration` and
     `private var currentEventId: Int = 0`.
   - In `play(prayer, eventId)`: after the `isEnabled` early return, set `currentPrayer = prayer`
     and `currentEventId = eventId` (delete the later `currentPrayer = prayer`).
   - Remove `maxSeconds = settings.adhanDurationSeconds,` from the `player.start(...)` call.
   - Replace the final safety-stop block (the `settings.adhanDurationSeconds * 1000L + 8_000L`
     one) with:
     ```kotlin
     val total = player.lastPlaybackSeconds
     mainHandler.removeCallbacks(safetyStopTask)
     mainHandler.postDelayed(
         safetyStopTask,
         (total + AdhanDuration.FAILSAFE_SLACK_SECONDS + 10) * 1000L
     )
     publish(prayer, true, total)
     ```
     (the +10 keeps the service stop strictly after the player's own failsafe, so it never cuts the
     fade short; keep the earlier `publish(prayer, true)` where it is.)
   - `finishUp` becomes `finishUp(cancelAlert: Boolean)`: read `currentPrayer ?: Prayer.FAJR` and
     `currentEventId` into locals, reset both to null/0, and additionally call
     `Notifier.cancel(this, Notifier.notificationIdFor(eventId))` when `cancelAlert`. Call it with
     `true` from `stopPlaying()` and the player's `onFinished` callback, and with `false` from the
     silent branch and the `!started` branch (those must not remove a visual alert that never
     depended on sound).
   - `publish(prayer: Prayer, playing: Boolean, totalSeconds: Int = 0)`: pass `totalSeconds` into
     `Playing.publish`, and in the broadcast add `if (totalSeconds > 0)
     putExtra(Intents.EXTRA_TOTAL_SECONDS, totalSeconds)`.
   - `object Playing`: add `var totalSeconds: Int = 0; private set` and change `publish` to
     `fun publish(value: Prayer?, playing: Boolean, total: Int = 0)`.
   - `onDestroy` keeps publishing `false` (call `publish(it, false)`).
3. `AdhanActivity.kt`:
   - Delete the `TimeUnit` import and the `adhan_auto_close` line.
   - Add `private var totalSeconds = 0` and `private var autoCloseScheduled = false`.
   - `stoppedReceiver`: if `EXTRA_PLAYING` is false → `close()`; otherwise read
     `EXTRA_TOTAL_SECONDS` and call `syncTotal(total)` when it is `> 0`.
   - In `onCreate`, the non-preview branch becomes: start the service if not active, call
     `syncTotal(AdhanService.Playing.totalSeconds)`, then `startProgressPulse()`. Delete the
     `autoClose()` call and the whole `autoClose()` function. Preview branch unchanged.
   - In `onResume`, after registering the receiver, call
     `syncTotal(AdhanService.Playing.totalSeconds)` (cold start can raise the flag before we listen).
   - New `private fun syncTotal(seconds: Int)`: return if `preview`, if already
     `autoCloseScheduled`, or if `seconds <= 0`; otherwise set `totalSeconds`, set
     `autoCloseScheduled = true`, and if `settings.autoDismissAdhanScreen` post
     `{ if (!isFinishing) close() }` at `(seconds + 15) * 1_000L`.
   - `pulse`: first line `if (totalSeconds <= 0) syncTotal(AdhanService.Playing.totalSeconds)`; then
     if `totalSeconds > 0`, compute `remaining = (totalSeconds - elapsed).coerceAtLeast(0)`, set
     `progressAdhan.progress = 1000 - remaining * 1000 / totalSeconds` and
     `textRemain.text = getString(R.string.adhan_seconds_left, remaining)`; keep `elapsed++` and the
     existing continue/close decision.

---

## Agent C — settings and strings

Files (only these):
- EDIT `app/src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt`
- EDIT `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsPanelController.kt`
- EDIT `app/src/main/res/values/strings.xml`
- EDIT `app/src/main/res/values-fa/strings.xml`

1. `SettingsStore.kt`: delete the `adhanDurationSeconds` property (getter and setter) and the
   `KEY_ADHAN_DURATION` constant. Nothing else in the file changes.
2. `SettingsPanelController.kt`: delete the two-line `valueRow(R.string.pref_adhan_length, ...)`
   call under `section(R.string.section_sound)` and the whole `pickDuration()` function. The
   section keeps `pref_stop_preview`, volume, vibrate and quiet mode. Do not touch
   `minutes_value` usages.
3. In BOTH `values/strings.xml` and `values-fa/strings.xml` delete exactly these three keys:
   `pref_adhan_length`, `seconds_value`, `adhan_auto_close`.
   KEEP `minutes_value` and `adhan_seconds_left` — both are still used elsewhere. Leave the rest of
   each file byte-identical, including ordering.

## Verification done by the controller

`./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`, then reading the test XML.
