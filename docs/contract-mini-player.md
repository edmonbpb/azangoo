# CONTRACT — mini-player and per-prayer alerts

Shared implementation contract for every subagent on the `mini-player-alert` branch of the Azangoo Android app at `C:\Users\edmon\Desktop\azangoo v2.1`. Read this before touching any code. The plan source is `PLAN-mini-player-and-alert.md`.

## Branch context
- We are on branch `mini-player-alert`. The main session owns 4 country files and may commit them to `master` while we work; DO NOT touch those four files:
  - `app/src/main/kotlin/com/azangoo/adhan/data/CityRepository.kt`
  - `app/src/main/kotlin/com/azangoo/adhan/data/CountryIndex.kt`
  - `app/src/main/kotlin/com/azangoo/adhan/ui/OnboardingActivity.kt`
  - `app/src/test/kotlin/com/azangoo/adhan/data/CountryIndexTest.kt`
- Every subagent works on ITS OWN set of files (assigned below). Never edit a file another agent owns. Never run Gradle. Never run `git` (no add/commit/checkout). The controller (main thread) builds, tests and commits.

## Goal
When the user taps the "Sound" row for one prayer in Settings, open a small mini-player instead of the current single-choice dialog. The mini-player plays the currently selected sound with play/pause, next/prev, progress bar, volume slider, a dismiss (X), a "save this sound" button, and an "all prayers" switch. Separately, each prayer gains per-prayer vibrate (with a choosable pattern), a "silent + vibrate" mode, and a torch (flashlight) blink every 3s while its adhan plays, plus a global kill: pressing the phone volume-down/power button during an adhan stops sound, vibrate and flash together.

## Existing, measured facts (do not re-derive)
- `app/src/main/kotlin/com/azangoo/adhan/audio/AdhanPlayer.kt` already has:
  - `preview(spec, seconds=8, volumeOverride, onError): Boolean`
  - `stopPreview()`
  - `isPlaying: Boolean`, `isPreviewing: Boolean`
  - `progress(): Float` (0..1 over the current preview/play length)
  - An internal `startedAt`/`maxSeconds` and `previewStopTask` that auto-stops the preview after N seconds.
- `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsPanelController.kt`:
  - `singleChoice(titleRes, items, current, onPick): Dialog` builds an `AlertDialog` with `setSingleChoiceItems` that calls `onPick(which)` then `dialog.dismiss()`.
  - `pickSound(prayer)` builds the options list from `SoundSpec.bundledOptions` plus `R.string.sound_ringtone_picker` (→null) and `R.string.sound_file_picker` (→null), shows it with `singleChoice`, and on a bundled pick calls `settings.setSoundFor(prayer, chosen)` and `player.preview(chosen, 5, settings.volume, onError=...)`.
  - Row builders: `valueRow`, `switchRow`, `sliderRow`, `section`, `textRow`, `stepperRow`.
  - There is already a `switchRow(R.string.pref_vibrate, settings.vibrate)` GLOBAL vibrate. The user decided: DO NOT add a new global vibrate switch; keep per-prayer manual vibrate. The existing `pref_vibrate` global switch stays as-is (background behavior), but the NEW feature is per-prayer.
- `app/src/main/kotlin/com/azangoo/adhan/data/SoundSpec.kt`:
  - `enum class Kind { BUNDLED, RINGTONE, FILE, SILENT }`, `fun encode()`, `val isSilent`, `companion` with `BUNDLED_ADHAN, AZAN_QATAR, AZAN_SURAIHI, AZAN_FOUAD, CHIME, BEEP, SILENT` and `bundledOptions` = the 7 items.
- `app/src/main/kotlin/com/azangoo/adhan/alarm/AdhanService.kt`:
  - `play(prayer, eventId)` reads `settings.soundFor(prayer)`; if `spec.isSilent` it records `PrayerOutcome.SILENT`, and if `settings.vibrate` calls `vibrateOnce()` (a 600ms one-shot), then `finishUp(false)`.
  - Otherwise it starts the player, and after start if `settings.vibrate` calls `vibrateOnce()`.
  - `vibrateOnce()` uses `getSystemService(VIBRATOR_SERVICE)`.
  - `stopPlaying()` stops player and calls `finishUp(true)`.
- `app/src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt`:
  - `fun soundFor(prayer)`, `fun setSoundFor(prayer, spec)`, `var defaultSound`, `var volume` (0..1 or -1), `var vibrate` (global). Private keys are `KEY_SOUND="sound_"`, `KEY_DEFAULT_SOUND`, `KEY_VOLUME`, `KEY_VIBRATE`.
- `app/src/main/kotlin/com/azangoo/adhan/core/CalculationParameters.kt`: `enum class Prayer(val order:Int) { ... }` with `companion val alarmOrder = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)`. `Prayer` has `name`.
- `app/src/main/kotlin/com/azangoo/adhan/ui/AdhanActivity.kt`: the full-screen adhan page; `stopEverything()` calls `AdhanService.stop`, marks dismissed, cancels notif, closes. `onBackPressed` → `stopEverything`. This is where a volume/power press could also map to kill-all.
- `AdhanDuration` has `playbackSeconds(reportedMs)` and `FAILSAFE_SLACK_SECONDS` in `com.azangoo.adhan.audio`.

## Design decisions locked (from the user)
1. NO new global vibrate switch. Per-prayer manual vibrate only.
2. "silent + vibrate" is NOT in the mini-player playlist. It is a separate per-prayer mode that means: no sound, vibrate only.
3. Vibrate pattern is chosen PER PRAYER, not globally.
4. Flash blinks every 3s from the start until the end of the adhan (default), not just a few blinks.
5. A volume-down or power button press during an adhan kills sound + vibrate + flash together.
6. Flash requires the `CAMERA` permission, requested when enabling flash for a prayer. Add `<uses-permission android:name="android.permission.CAMERA"/>` to the manifest.

## Implementation chunks (disjoint files — each agent owns exactly one line) — the controller assigns one to each subagent, coordinates with a single shared rearm()
- **A. Data layer** (owner of `SettingsStore.kt`, `SoundSpec.kt`): add per-prayer `vibrateOn`, `vibratePattern`, `flashOn` accessors + private keys (`vibrate_<Prayer>`, `vibrate_pattern_<Prayer>`, `flash_<Prayer>`), and to `SoundSpec` a new `Kind.VIBRATE_ONLY` ("be silent, vibrate only") that encodes as `vibrateonly` and decodes back, plus `isVibrateOnly`. Default pattern constants (e.g. SHORT/LONG/DOUBLE) as ints stored in prefs. Must not break `decode`.
- **B. Mini-player** (owner of `SettingsPanelController.kt` only): replace `pickSound`'s `singleChoice` with a mini-player. The mini-player is a `Dialog` built with a custom layout `R.layout.dialog_mini_player` (create the layout + any drawable this agent needs under `res/layout` and `res/drawable`; those extra res files are also this agent's). It needs the controller to expose play/pause, next/prev, progress, volume, close, "save this sound", "all prayers" switch. It needs a timer to refresh the progress bar (a `Handler` posting every ~200ms while preview is playing). It persists via `settings.setSoundFor` and, if "all prayers" is on, also sets the same sound for every prayer and clears per-prayer overrides (set each prayer's sound to the chosen one). It needs the `ActivityResultLauncher` for ringtone and document pickers registered via `activityResultRegistry` (the existing `soundPicker` launcher and its registration can be reused; the mini-player must pass the chosen ringtone/file back to `persistSound`).
- **C. Alerts at adhan time** (owner of `AdhanService.kt` only): honour `spec.isVibrateOnly` (record SILENT-ish, vibrate using the prayer's pattern, no sound, and DO flash if flashOn), plus vibrate+flash alongside normal sound. Implement a 3s torch blink (a `Handler` + `CameraManager`/`Camera2` setTorchMode on the back camera) that starts in `play()` and stops in `stopPlaying()`/`finishUp()`/`onDestroy()`. Guard tightly: no `CAMERA`-permission → no flash, log + skip, never crash. Add `flashPermission` helper. Do NOT touch the mini-player.
- **D. Kill on volume/power** (owner of `AdhanActivity.kt` only): make `stopEverything()` the handler for the volume-down and power key events during an active non-preview adhan (override `onKeyDown`; on `KEYCODE_VOLUME_DOWN` or `KEYCODE_POWER`, call `stopEverything()` and return true). This also cancels the flash because `AdhanService.stop` will stop it. Preview path: keep silent/manual behavior.
- **E. Strings + manifest** (owner of `strings.xml`, `values-fa/strings.xml`, `AndroidManifest.xml` only): add all new labels (play/pause, next/prev, "save this sound", "all prayers", vibrate pattern names, "silent + vibrate", flash, etc.) in English + Persian with parity, and add the `CAMERA` permission. Do NOT create/alter drawables or layouts.

## Contract among chunks
- The mini-player and the adhan-time alerts both read/write `SettingsStore` via the new accessors. **A must be done/merged first** so B, C and D compile against it. The controller will sequence A first (foreground), then B, C, D in parallel after A exists.
- The mini-player uses `player.preview(spec, seconds, volume, onError)` and `player.progress()`/`stopPreview()`; it must NOT use `player.start`. Preview length should be a comfortable loop/playback length; use `player.preview(spec, 8, settings.volume, onError)`. There is no need to play the full adhan in the picker.
- The `Kind.VIBRATE_ONLY` sound must be handled by `SettingsPanelController.soundLabel`/`soundName` too (it is a per-prayer mode, shown in the prayer row as its own label), and by the AdhanService. It is NOT in the mini-player playlist.

## Verification (the controller runs these; agents must make code consistent so they pass)
- `./gradlew :app:assembleDebug :app:testDebugUnitTest --offline` and `:app:lintRelease`.
- Unit tests for `SoundSpec` encode/decode of the new `VIBRATE_ONLY` kind, and `SettingsStore` round-trips of per-prayer dirty values if feasible (some are Context-based; follow existing patterns).

## Reporting
- Every agent returns: files changed (full paths), what each does, and how it meets the contract. Do not claim tests passed — say what you changed and that you did not run Gradle.

## Shared string keys (ALL chunks reference these exact R.string keys; chunk E creates them in both locales)
- `player_play` — play (پخش)
- `player_pause` — pause (توقف)
- `player_prev` — previous (قبلی)
- `player_next` — next (بعدی)
- `player_save_sound` — "Select & save this sound" (انتخاب و ذخیرهٔ همین صدا)
- `player_all_prayers` — "All prayers" (برای همهٔ اوقات)
- `player_sound_title` — mini-player title prefix / "Sound" (صدا)
- `vibrate_pattern` — "Vibrate pattern" (نوع ویبره)
- `vibrate_pattern_none` — None (بدون)
- `vibrate_pattern_short` — Short (کوتاه)
- `vibrate_pattern_long` — Long (بلند)
- `vibrate_pattern_pulse` — Pulse (پالس)
- `sound_vibrate_only` — "Silent + vibrate" (بی‌صدا + ویبره)
- `flash` — "Flash" (فلاش)
- `flash_explained` — "Flash the torch every 3s while the adhan plays" (هر ۳ ثانیه چراغ را چشمک بزن هنگام اذان)

## Res ownership
- Chunk B owns `res/layout/*`, `res/drawable/*` files it needs (add new ones with a `player_`/`mini_` prefix; do not modify existing ones).
- Chunk E owns only `res/values/strings.xml`, `res/values-fa/strings.xml`, `AndroidManifest.xml`.
