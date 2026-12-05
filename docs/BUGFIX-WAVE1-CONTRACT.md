# Azangoo v2.1 — Bugfix Wave 1 Contract (Critical & High)

This contract defines two strictly disjoint work packages for Wave 1.
- Every engineer edits ONLY files listed in their own package.
- NO engineer may run Gradle or adb commands. The controller runs all builds, tests, lint, and device verification.
- Keep edits surgical, clean, and minimal. Follow existing Kotlin/XML conventions. No extra comments unless the WHY is non-obvious.

---

## Package A — Alarms, Playback, Notifications & Manifest Safety

**Owned files (ONLY these):**
- `app/src/main/kotlin/com/azangoo/adhan/alarm/AlarmReceiver.kt`
- `app/src/main/kotlin/com/azangoo/adhan/alarm/AlarmScheduler.kt`
- `app/src/main/kotlin/com/azangoo/adhan/alarm/AdhanService.kt`
- `app/src/main/kotlin/com/azangoo/adhan/alarm/NotificationActionReceiver.kt`
- `app/src/main/kotlin/com/azangoo/adhan/alarm/BootReceiver.kt`
- `app/src/main/kotlin/com/azangoo/adhan/audio/AdhanPlayer.kt`
- `app/src/main/kotlin/com/azangoo/adhan/notif/Notifier.kt`
- `app/src/main/AndroidManifest.xml`

**Required fixes:**
1. **Pre-reminder & disabled prayer chaining (`AlarmReceiver.kt`)**:
   - When `reminder == true`: after posting `Notifier.preReminder(...)`, call `AlarmScheduler.chainNext(appContext, LocalDateTime.now(zone))` (where `zone = ScheduleRepository.get(appContext).zone()`) before `pendingResult.finish(); return`. Also use `LocalDate.now(zone)` for `event.day`.
   - When `!settings.isEnabled(prayer)`: call `AlarmScheduler.chainNext(appContext, LocalDateTime.now(ScheduleRepository.get(appContext).zone()))` before `pendingResult.finish(); return`.
   - At line 108 (end of normal prayer delivery): pass `LocalDateTime.now(ScheduleRepository.get(appContext).zone())` instead of `LocalDateTime.now()`.
2. **Timezone-correct chaining on Stop/Dismiss (`NotificationActionReceiver.kt`)**:
   - Pass `LocalDateTime.now(ScheduleRepository.get(appContext).zone())` instead of `LocalDateTime.now()` to `AlarmScheduler.chainNext(...)`.
3. **No double audio in HEADS_UP & silent in NOTIFICATION_ONLY (`AlarmReceiver.kt`, `Notifier.kt`)**:
   - In `AlarmReceiver.kt`: compute `val mode = runCatching { AdhanLaunchPlanner.plan(appContext) }.getOrDefault(AdhanDisplayMode.HEADS_UP)` BEFORE starting `AdhanService`.
   - Start `AdhanService.start(appContext, prayer, eventId)` ONLY when `mode != AdhanDisplayMode.NOTIFICATION_ONLY`.
   - In `Notifier.kt` (`prayerAlert`): for `HEADS_UP`, use `CHANNEL_ADHAN` (HIGH importance, silent, because `AdhanService` plays the user's selected recording) and `setSound(null)` so there is no overlapping double audio. Keep `FULL_SCREEN_INTENT` on `CHANNEL_ADHAN` with `setFullScreenIntent(contentIntent, true)` and `NOTIFICATION_ONLY` on `CHANNEL_SILENT`.
4. **Fix Stop button on ongoing notification (`Notifier.kt`)**:
   - In `ongoingPlaying()`, `Intents.stopService(context)` targets `AdhanService` (a Service), so wrap it with `PendingIntent.getService(context, 91, Intents.stopService(context), pendingFlags())` instead of `pendingFor(...)` (which creates a broadcast PendingIntent).
5. **Exact-alarm SecurityException guard & permission-change receiver (`AlarmScheduler.kt`, `BootReceiver.kt`, `AndroidManifest.xml`)**:
   - In `AlarmScheduler.scheduleEvent()`: wrap `manager.setExactAndAllowWhileIdle(...)` in `try { ... } catch (_: SecurityException) { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending) }`.
   - In `AndroidManifest.xml`: add `<action android:name="android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" />` to `BootReceiver`'s intent-filter, and ensure `BootReceiver.kt` handles it by rescheduling alarms.
   - In `AndroidManifest.xml`: remove `android:stateNotNeeded="true"` from `.ui.MainActivity` so tab state and pending activity results survive background process death.
6. **Playback WakeLock, AudioFocus loss, and Handler cleanup (`AdhanPlayer.kt`, `AdhanService.kt`)**:
   - In `AdhanPlayer.kt`: call `setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)` on `MediaPlayer` before prepare/start (inside `runCatching`).
   - In `AdhanPlayer.kt`: on API 26+, pass a real `OnAudioFocusChangeListener` to `AudioFocusRequest.Builder` that calls `stop()` on `AudioManager.AUDIOFOCUS_LOSS` and `AudioManager.AUDIOFOCUS_LOSS_TRANSIENT` (so incoming calls silence the Adhan).
   - In `AdhanPlayer.kt` & `AdhanService.kt`: track any delayed fade/safety-timeout `Runnable`s and remove them (`removeCallbacks(...)`) on `stop()`, `finishUp()`, and `onDestroy()` so an old timer cannot kill a newly started playback.
   - In `AdhanService.kt`: if `settings.soundFor(prayer)` is `SoundSpec.Silent` (or `AdhanPlayer` deliberately plays silence without error), do NOT show the `R.string.audio_error` Toast.

---

## Package B — UI Tab Sync, Manual Coords, Online Search Safety, Cities Timezone & ClockNotice FA

**Owned files (ONLY these):**
- `app/src/main/kotlin/com/azangoo/adhan/ui/MainActivity.kt`
- `app/src/main/kotlin/com/azangoo/adhan/ui/ManualCoordsActivity.kt`
- `app/src/main/kotlin/com/azangoo/adhan/data/CitySearchOnline.kt`
- `app/src/main/kotlin/com/azangoo/adhan/ui/CityPickerActivity.kt`
- `app/src/main/assets/cities.csv`
- `app/src/main/res/values-fa/strings.xml`

**Required fixes:**
1. **Refresh Times & Qibla tabs on inline tab switch (`MainActivity.kt`)**:
   - In `selectTab(tab, initial, savedInstanceState)`: when switching to `TAB_TIMES` (when `!initial`), call `renderAll(force = true)`, `renderHealth()`, and `renderClockNotice()` so any change made in the Settings tab (method, Asr factor, 12h/24h, Sunrise visibility, Hijri, city/GPS) reflects immediately.
   - Guard `runOnUiThread` in `refreshLocation()` with `if (isFinishing || isDestroyed) return@runOnUiThread`.
2. **Manual coordinates reschedule alarms & mark onboarding (`ManualCoordsActivity.kt`)**:
   - After saving coordinates to `SettingsStore`, set `settings.onboardingDone = true` and call `AlarmScheduler.rescheduleAll(this, "manual_coords")` before `finish()`.
   - Use `getString(R.string.location_manual)` (or existing localized label if present, otherwise keep a clean string resource or `"Manual"` only if no string exists — check `strings.xml` first without editing `values/strings.xml`).
3. **Validate online city search coordinates (`CitySearchOnline.kt`) & clean up CityPickerActivity (`CityPickerActivity.kt`)**:
   - In `CitySearchOnline.parse()`: read `lat = row.optDouble("latitude")`, `lon = row.optDouble("longitude")`, `elev = row.optDouble("elevation", 0.0)`. Skip any row where `!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0`. Sanitize `elev = if (elev.isFinite()) elev else 0.0`.
   - In `CityPickerActivity.kt`: remove pending `handler.removeCallbacksAndMessages(null)` and shut down the `CitySearchOnline` executor in `onDestroy()` (add a `close()` / `shutdown()` method on `CitySearchOnline` and call it in `CityPickerActivity.onDestroy()`).
4. **Fix incompatible tzdata 2025a zone in `cities.csv`**:
   - On lines 13370 (`Coyhaique`) and 31265 (`Puerto Aysen`), replace `America/Coyhaique` with `America/Santiago` (valid on Android 10–16 and JDK 17/21/25, same historical Chile timezone). Do not modify any other line in `cities.csv`.
5. **Fix inverted Persian ClockNotice direction (`values-fa/strings.xml`)**:
   - Lines 465-466 (`clock_notice_body_zone_ahead` and `clock_notice_body_zone_behind`):
     - When the phone's timezone is AHEAD of the city's official time (`clock_notice_body_zone_ahead`), prayer times in the city's official zone appear **earlier** («زودتر») compared to the phone clock, NOT «جلوتر».
     - When the phone's timezone is BEHIND the city's official time (`clock_notice_body_zone_behind`), prayer times appear **later** («دیرتر») compared to the phone clock, NOT «عقب‌تر».
     - Keep all format specifiers (`%1$s`, `%2$s`, `%3$s`, `%4$s`) exact and preserve proper Persian ZWNJ and punctuation.
