# Prayer log + diagnostics contract (2026-12-05)

> **Partly superseded (2026-12-13).** The `env: coords=` header line in the sample block below is
> gone: a report now carries `env: origin=gps|city|manual|other` instead, so no coordinate value
> leaves the phone. See [CONTRACT-2026-12-13-report-without-coordinates.md](CONTRACT-2026-12-13-report-without-coordinates.md).
> Everything else in this file — the log, the misses, the blocking and the 48-hour window — still
> describes the shipped build.

Two deliverables, one shared data layer:

1. **In-app daily report** — a screen listing, per day, which prayers played and which did not, with the reason.
2. **Silent attachment** — every in-app report carries the last 48 hours of that same log plus an
   environment snapshot, inside the GitHub issue body.

There is NO preview screen. The user rejected it. The privacy line under the form must, however,
describe what is actually sent.

## Ground truth in the code today

- Alarms: `alarm/AlarmScheduler.kt` arms one exact alarm + one inexact safety net.
- Delivery: `alarm/AlarmReceiver.kt` `onReceive` — dedup, dismissed-today check, disabled check,
  launch-mode plan, `AdhanService.start`, notification, optional direct `startActivity`.
- Sound: `alarm/AdhanService.kt` `play()` — disabled, silent spec, `player.start` false = no audio.
- User silence: `alarm/NotificationActionReceiver.kt` — STOP/DISMISS.
- Schedule: `ScheduleRepository.upcoming()` / `timesFor(day)`.
- Settings: `SettingsStore` — `methodId`, `latitude`, `longitude`, `elevationMeters`, `timezoneId`,
  `enabledPrayers`, `soundFor(prayer)`, `volume`, `vibrate`, `adhanDurationSeconds`.
- Health probes: `Notifier.canPostNotifications`, `OverlayAccess.canScheduleExactAlarms`,
  `OverlayAccess.isIgnoringBatteryOptimizations`, `LocationController.hasPermission`,
  `OverlayAccess.hasFullScreenIntentAccess`, `OverlayAccess.canDrawOverlays`.
- Existing period labels: `core/Prayer` via `R.string.fajr|sunrise|dhuhr|asr|maghrib|isha`.
- Calculation method labels: `core/CalculationMethod.labelRes(id)`.

## Testability constraint (read first)

The module has **only** `junit:junit:4.13.2`; there is no Robolectric and no
`unitTests.returnDefaultValues`. Any file that touches `android.*` (Context, SharedPreferences,
Build, PackageManager) **cannot** be unit-tested. Therefore every rule that must be tested lives in a
pure Kotlin object with no Android imports, and the Android-facing object is a thin wrapper over it.

## Data layer — pure core (file: `app/src/main/kotlin/com/azangoo/adhan/data/PrayerLogCodec.kt`)

No `android.*` import at all in this file. `Prayer` comes from `core/CalculationParameters.kt`
(pure Kotlin) and is allowed.

```kotlin
package com.azangoo.adhan.data

import com.azangoo.adhan.core.Prayer

enum class PrayerOutcome {
    PLAYED,      // sound actually started
    SILENT,      // user chose a silent sound for this prayer
    NO_AUDIO,    // the phone had no playable audio
    SHOWN_ONLY,  // notification only; no adhan sounded
    DISMISSED,   // the user stopped or silenced the call
    DISABLED     // the prayer was switched off when its alarm arrived
}

data class PrayerLogEntry(
    val at: Long,        // epoch millis
    val day: String,     // ISO yyyy-MM-dd in the schedule zone
    val prayer: String,  // Prayer.name, exactly
    val outcome: PrayerOutcome,
    val detail: String   // short ASCII label, max 60 chars, never user free text
)

object PrayerLogCodec {
    const val WINDOW_HOURS = 72
    const val MAX_ENTRIES = 600
    const val MAX_DETAIL = 60

    fun encode(entries: List<PrayerLogEntry>): String
    /** Never throws: a damaged or hostile string decodes to what it can, worst case emptyList(). */
    fun decode(raw: String?): List<PrayerLogEntry>
    /** Drop entries older than [windowHours], order oldest-first, keep the newest [maxEntries]. */
    fun trim(entries: List<PrayerLogEntry>, nowMillis: Long, windowHours: Int = WINDOW_HOURS, maxEntries: Int = MAX_ENTRIES): List<PrayerLogEntry>
    fun append(existing: List<PrayerLogEntry>, entry: PrayerLogEntry, nowMillis: Long): List<PrayerLogEntry>
    /** Last entry per Prayer for one ISO day. When a prayer has more than one entry the newest wins. */
    fun latestForDay(entries: List<PrayerLogEntry>, day: String): Map<Prayer, PrayerLogEntry>
    /** Enabled prayers whose scheduled instant has passed with no entry at or after it, oldest first. */
    fun missing(
        entries: List<PrayerLogEntry>,
        day: String,
        scheduled: Map<Prayer, Long>,
        enabled: Set<Prayer>,
        nowMillis: Long
    ): List<Prayer>
    /** Distinct ISO days present, newest first. */
    fun days(entries: List<PrayerLogEntry>, limit: Int = 7): List<String>
}
```

`encode` writes a JSON array via `org.json` — `org.json` exists in `android.jar` but unit tests on the
JVM resolve the real `org.json` only if it is on the test classpath. It is **not**. So `encode` and
`decode` must use a hand-rolled, unambiguous line format instead, one entry per line, tab-separated:

```
<at>\t<day>\t<prayer>\t<outcome>\t<detail>
```

Parse rules: split on `\n`; skip blank lines and any line whose first four fields are not
`Long`, ISO day, a valid `Prayer.name`, and a valid `PrayerOutcome.name`; clamp `detail` to
`MAX_DETAIL` and strip tabs and newlines out of it on encode. Round-trip must be exact for every
legal entry. This keeps the whole codec unit-testable with plain JUnit.

Storage rules:

- One `SharedPreferences` key holds the encoded string, written with `apply()`.
- Never store coordinates, free text, or anything outside the fields above.
- `day` and the zone come from `ScheduleRepository.get(context).zone()` at record time.
- Recording must never throw into an alarm or service path: wrap the body in `runCatching`.

## Data layer — Android wrapper (file: `app/src/main/kotlin/com/azangoo/adhan/data/PrayerLog.kt`)

Thin: reads and writes the preference, delegates every rule to `PrayerLogCodec`.

```kotlin
object PrayerLog {
    fun record(context: Context, prayer: Prayer, outcome: PrayerOutcome, detail: String = "", at: Long = System.currentTimeMillis())
    fun recent(context: Context, hours: Int = 48): List<PrayerLogEntry>
    fun forDay(context: Context, day: String): Map<Prayer, PrayerLogEntry>
    fun days(context: Context, limit: Int = 7): List<String>
    fun clear(context: Context)
}
```

`recent` filters to `at >= now - hours*3600_000` after `PrayerLogCodec.decode`. `record` derives `day`
as `Instant.ofEpochMilli(at).atZone(ScheduleRepository.get(context).zone()).toLocalDate().toString()`.

## Diagnostics — pure formatter (file: `app/src/main/kotlin/com/azangoo/adhan/data/DiagnosticsFormat.kt`)

No `android.*` import. All string assembly lives here so it is unit-testable.

```kotlin
package com.azangoo.adhan.data

import com.azangoo.adhan.core.Prayer

/** Everything the report needs, captured once, plain data only. */
data class DiagnosticsSnapshot(
    val appVersion: String,
    val device: String,          // "samsung SM-A155F / Android 16 (36)"
    val method: String,          // "TEHRAN" or "CUSTOM fajr=18.0 isha=17.0"
    val coords: String,          // "35.70,51.42 elev=1200" or "none"
    val zone: String,            // stored tz id or "device"
    val sound: String,           // "FAJR=bundled DHUHR=file ASR=silent ..." over enabled prayers
    val volume: String,
    val health: String,          // "notif=1 exact=1 battery=0 location=1 fullscreen=0 overlay=0"
    val scheduledDay: String,
    val entries: List<PrayerLogEntry>,
    val missing: List<Pair<String, Prayer>>,  // (ISO day, prayer) that never fired
    val nowMillis: Long
)

object DiagnosticsFormat {
    const val HEADER = "<!-- azangoo-diagnostics -->"
    const val MAX_BLOCK = 12000

    /** The whole block, exactly as it goes on the wire and into the issue body. */
    fun block(snapshot: DiagnosticsSnapshot): String
    /** "yyyy-MM-dd HH:mm" in [zoneId]; pure formatting, no android.time dependency. */
    fun stamp(atMillis: Long, zoneId: String): String
    /** "FAJR=bundled DHUHR=file ..." — deterministic order, only [enabled] prayers. */
    fun soundTokens(specs: Map<Prayer, String>, enabled: Set<Prayer>): String
    fun healthTokens(green: Map<String, Boolean>, order: List<String>): String
}
```

`block()` output shape (exact; the test asserts this):

```
<!-- azangoo-diagnostics -->
### Diagnostics
env: app=2.1.0
env: device=samsung SM-A155F / Android 16 (36)
env: method=TEHRAN
env: coords=35.70,51.42 elev=1200
env: zone=Asia/Tehran
env: sound=FAJR=bundled DHUHR=file ASR=silent MAGHRIB=bundled ISHA=bundled
env: volume=0.70
env: health=notif=1 exact=1 battery=0 location=1 fullscreen=0 overlay=0
env: scheduled=2026-12-05
log:
2026-12-04 05:27 FAJR PLAYED
2026-12-04 12:10 DHUHR SHOWN_ONLY mode=NOTIFICATION_ONLY
missed:
2026-12-04 ISHA no-record
```

Rules: one `env:` line per fact (never one long line, so a reader can scan); `log:` then one line per
entry oldest-first; `missed:` then one line per missing pair, or the single line `none`. Strip any
newline from `detail`. Cap the whole block at `MAX_BLOCK` characters, cutting from the end.
When `entries` is empty print `log:` followed by `none`.

## Diagnostics — Android collector (file: `app/src/main/kotlin/com/azangoo/adhan/data/Diagnostics.kt`)

```kotlin
object Diagnostics {
    /** Capture the device, format it, return the block. Never throws. */
    fun block(context: Context): String
    fun snapshot(context: Context): DiagnosticsSnapshot
}
```

`snapshot` fills the fields from: `BuildConfig.VERSION_NAME`; `Build.MANUFACTURER`/`MODEL`/
`VERSION.RELEASE`/`SDK_INT`; `SettingsStore.methodId` (+ `customFajrAngle`/`customIshaAngle` when
`CUSTOM`); `latitude`/`longitude` rounded to 2 decimals and `elevationMeters` to an int, from
`SettingsStore`, printed `none` when `!hasCoordinates`; `timezoneId` or `device`; `soundFor` per
enabled prayer mapped through the `SoundSpec.Kind` name; `volume` with 2 decimals, or the literal
`device` when the setting is negative (which means "use the phone's own volume"); the six probes
`Notifier.canPostNotifications`, `OverlayAccess.canScheduleExactAlarms`,
`OverlayAccess.isIgnoringBatteryOptimizations`, the location probe
(`locationMode != MODE_GPS || LocationController.hasPermission`), `OverlayAccess.hasFullScreenIntentAccess`,
`OverlayAccess.canDrawOverlays`; `lastScheduledDay`; `PrayerLog.recent(context, 48)`.

`missing` = for today and yesterday (schedule zone), each enabled prayer whose time has passed
(`ScheduleRepository.timesFor(day).timeOf(prayer)` earlier than now) and for which
`PrayerLogCodec.latestForDay` has no entry at or after that instant. Skip days where
`timesFor` gave no time (high latitude). Result ordered oldest day first, then `Prayer.order`.

## Recording hooks (do not change behaviour, only observe)

Every hook is `PrayerLog.record(...)` wrapped in `runCatching`, never on the main-thread critical path
of the alarm.

- `AlarmReceiver.onReceive`: after the `!settings.isEnabled(prayer)` branch is taken, record
  `DISABLED` with `detail="off"`. When `mode == AdhanDisplayMode.NOTIFICATION_ONLY`, record
  `SHOWN_ONLY` with `detail="mode=NOTIFICATION_ONLY"`. Do **not** record anything for a duplicate
  delivery or a dismissed-today skip (those are not misses the user needs explained). Place the
  `SHOWN_ONLY` record next to the `mode` decision, before `AdhanService.start`.
- `AdhanService.play()`: `SILENT` for a silent spec (before `finishUp`), `NO_AUDIO` when
  `player.start` returns false, `PLAYED` after a successful start. Do not record `DISABLED` here.
- `NotificationActionReceiver`: `DISMISSED` with `detail="stop"` for STOP/DISMISS in `silence()`.

A `SHOWN_ONLY` entry then being replaced by a `PLAYED` entry is expected: `latestForDay` keeps the
newest, so the day screen shows the truth (it sounded). This is why the screen uses the newest entry
per prayer, not "any entry means played".

## Report path

- `ReportClient.buildPayload(draft, appVersion, device, diagnostics)` gains a fifth key
  `diagnostics`. Overload kept for the existing tests:
  `buildPayload(draft, appVersion, device) = buildPayload(draft, appVersion, device, "")` and the
  empty string must **omit** the key, so `payloadCarriesExactlyTheFourWireKeys` keeps passing.
- Clip `diagnostics` to `DiagnosticsFormat.MAX_BLOCK` inside `buildPayload`.
- `ReportActivity.send()` calls `Diagnostics.block(this)` on a background-safe point: capture it in
  `send()` before posting (it is cheap; probes are synchronous) and pass it through.
- No new UI widget, no preview screen. The `report_privacy` line is updated to be true.

## Relay (`relay/worker.js`)

- Accept `body.diagnostics` (string). Clip to 12000.
- Raise `MAX_BODY` to 32768; keep `MAX_TEXT` at 4000 and the existing status codes.
- Issue body appends, **after** the machine facts:

```
<details><summary>Diagnostics</summary>

```text
<diagnostics block without its own first HTML-comment line>
```

</details>
```

- The `<!-- azangoo-report -->` first line stays first.

## UI (`ui/PrayerLogActivity.kt` + `res/layout/activity_prayer_log.xml`)

- Toolbar in the same shape as `activity_permission_health.xml` (back button + title, `azToolbarBand`).
- Body: for each recent day (newest first, at most 2 days shown), a section header with the date and
  then one row per obligatory prayer in `Prayer.alarmOrder` order.
- Each row: prayer name (localised), scheduled time, and a status line:
  played → `R.string.prayer_log_played`; otherwise the mapped reason; `no-record` →
  `R.string.prayer_log_no_record`.
- A footer line explaining the log is kept on this phone for 48 hours and nothing leaves the device
  until a report is sent.
- Entry point: a new row in `SettingsPanelController` directly under `pref_health`, text
  `R.string.prayer_log_row`, opening the activity through `Intents.prayerLog(context)`.
- Manifest entry mirrors `PermissionHealthActivity` (`configChanges`, `exported="false"`,
  `parentActivityName=".ui.MainActivity"`, label `@string/prayer_log_title`).
- Add `activity_prayer_log.xml` to the `BAND_LAYOUTS` list in `ContrastGuardTest`.

## Strings — both `res/values/strings.xml` and `res/values-fa/strings.xml`

Required keys (Persian text must be natural Persian, no machine translation, no Latin letters):

- `prayer_log_title`, `prayer_log_row`
- `prayer_log_played`
- `prayer_log_silent` — sound was set to silent for this prayer
- `prayer_log_no_audio` — the phone had no playable sound
- `prayer_log_shown_only` — only a notification appeared, no call to prayer sounded
- `prayer_log_dismissed` — you silenced it
- `prayer_log_disabled` — this prayer is switched off
- `prayer_log_no_record` — the app never woke up for this prayer
- `prayer_log_time` — format `%1$s`, the localised time
- `prayer_log_footer` — kept for 48 hours on this phone; sent only when you send a report
- `prayer_log_today`, `prayer_log_yesterday`

And update `report_privacy` in both files so it is true:

- EN: `Your report carries the app version, your phone model, and this app's prayer log for the last 48 hours. Nothing else is collected.`
- FA: `همراه گزارش، نسخهٔ برنامه، مدل گوشی و سابقهٔ ۴۸ ساعتهٔ اذان‌های همین برنامه می‌رود. چیز دیگری جمع نمی‌شود.`

## Verification — who runs what

**No agent runs Gradle.** Builds, tests and device installs belong to the controller alone, one at a
time. An agent's job ends at "the edit is in place and reads correctly".

What each agent must do instead:

- Re-read the files it edited and confirm the change is there and syntactically consistent
  (balanced braces, imports added, no leftover placeholder).
- For `values-fa/strings.xml`: run the codepoint check with the plain shell (not Gradle) and paste
  the counts: zero characters in U+0900–U+0DFF and U+3040–U+9FFF, and no Latin letters in the values.
- Relay agent: `node --check relay/worker.js`.
- Data-test agent: write the JUnit files only, then stop. The controller runs them.

## Deferred, not in this build

The recently-installed-apps list and the device-admin/accessibility/VPN probes are **out of scope**
until the user says yes. Nothing in this contract implements them. If asked later, they slot into
`DiagnosticsSnapshot` as two extra `env:` lines.
