# Contract — debug-only alarm probe for on-device testing (2026-12-13)

Shared contract. Read this file; do not re-derive the requirement from a prompt summary.

## Why

`AlarmReceiver` is `android:exported="false"`, so `adb shell am broadcast` cannot reach it on a
non-rooted phone. Testing the real delivery path on a Samsung SM-A155F (Android 16, API 36) needs a
trigger that is reachable from `adb` and that still runs the *unmodified* production code.

The probe is a thin relay: it receives an exported debug broadcast, then re-sends the real,
explicitly-addressed alarm `Intent` to `AlarmReceiver` **from inside the app's own UID**, which the
platform permits for a non-exported receiver. Production code is not touched.

## Hard constraints

- **Nothing under `app/src/main/` may change.** Not the manifest, not `AlarmReceiver`, not
  `AlarmScheduler`, not `Intents`. Every file you add lives under `app/src/debug/`.
- No new dependency, no new build config, no ProGuard change.
- The probe must be impossible to ship: it exists only in the `debug` source set.
- No Gradle run, no install, no device work. The controller builds and runs the device tests.
- Do not commit.

## Items

1. **`app/src/debug/AndroidManifest.xml`** (new file)

   ```xml
   <?xml version="1.0" encoding="utf-8"?>
   <manifest xmlns:android="http://schemas.android.com/apk/res/android">
       <application>
           <receiver
               android:name=".debug.AlarmProbeReceiver"
               android:exported="true">
               <intent-filter>
                   <action android:name="com.azangoo.adhan.debug.PROBE" />
               </intent-filter>
           </receiver>
       </application>
   </manifest>
   ```

   No `package` attribute, no `tools:` namespace: the manifest merger adds this receiver to the
   debug build only.

2. **`app/src/debug/kotlin/com/azangoo/adhan/debug/AlarmProbeReceiver.kt`** (new file)

   A `BroadcastReceiver` in package `com.azangoo.adhan.debug`. It reads a string extra
   `command` and handles exactly these:

   - `"play"` — the delivery test. Build the real alarm intent with
     `Intents.alarm(context, event)` and then override the id so that consecutive runs are not
     swallowed as duplicates, then `context.sendBroadcast(intent)`:
     - `zone = ScheduleRepository.get(context).zone()`
     - `prayer` from extra `prayer`, parsed with `runCatching { Prayer.valueOf(...) }
       .getOrDefault(Prayer.FAJR)`
     - `event = ScheduleRepository.Event(prayer, LocalDate.now(zone), LocalDateTime.now(zone),
       0, false, zone)`
     - after `Intents.alarm(context, event)`, call
       `intent.putExtra(Intents.EXTRA_EVENT_ID, extraInt("event_id", System.currentTimeMillis().toInt()))`
       so the `DeliveryLedger` key is unique per probe run.
     - log one line at `Log.i("AlarmProbe", ...)` naming the prayer and the id, so the run is
       visible in `logcat`.

   - `"schedule"` — the on-time test. Arm a **real** exact alarm through the production scheduler
     and let the OS deliver it:
     - `seconds` extra (default 120), clamped to `5..3600`
     - `at = LocalDateTime.now(zone).plusSeconds(seconds)`
     - `AlarmScheduler.scheduleEvent(context, ScheduleRepository.Event(prayer, at.toLocalDate(), at,
       0, false, zone))`
     - log the armed instant as both `LocalDateTime` and epoch millis, so the controller can diff
       it against `dumpsys alarm`.

   - any other command: log and do nothing. Never throw: wrap the body in `runCatching` and log the
     failure, because a crashing probe would look like a product bug in the test report.

3. **`app/src/debug/kotlin/com/azangoo/adhan/debug/AlarmProbeCommands.kt`** (new file, small)

   The action constant `const val ACTION_PROBE = "com.azangoo.adhan.debug.PROBE"` and the extra key
   names (`command`, `prayer`, `seconds`, `event_id`) in one object, referenced by the receiver, so
   the controller's `adb` commands and the code cannot drift apart. Keep both files short.

## How the controller will use it

```
adb shell am broadcast -a com.azangoo.adhan.debug.PROBE -p com.azangoo.adhan \
  --es command play --es prayer DHUHR --ei event_id 9001
adb shell am broadcast -a com.azangoo.adhan.debug.PROBE -p com.azangoo.adhan \
  --es command schedule --es prayer FAJR --ei seconds 90
```

Then `logcat -s AlarmProbe AlarmReceiver AdhanService`, `dumpsys alarm`, `dumpsys activity services`.

## Verification (you run 1 and 2 only)

1. `./gradlew :app:assembleDebug` builds. (One attempt. The controller may rebuild; if it fails for
   an environment reason, report the exact error.)
2. `rg -n "debug|AlarmProbe" app/src/main app/src/debug -g '*.xml' -g '*.kt'` shows the probe only
   under `app/src/debug/`, and `git status --short app/src/main` prints nothing.
3. `./gradlew :app:testDebugUnitTest` still passes (the debug manifest merges into the test build).

## Done means

Three new files under `app/src/debug/`, zero changes under `app/src/main/`, debug build and unit
suite green, and a report naming any deviation.
