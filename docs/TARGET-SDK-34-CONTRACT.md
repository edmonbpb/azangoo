# targetSdk 29 -> 34 migration — frozen contract

Why: Cafe Bazaar refuses releases whose targetSdkVersion is below 32 (its own guide, updated
1403-10-18: "برنامه‌هایی که targetSdkVersion آن‌ها رقمی کم‌تر از ۳۲ باشد از ابتدای مهرماه ۱۴۰۳ در بازار
قابل انتشار نخواهند بود"). The shipped app targets 29, so it can be neither published nor updated
through Bazaar, and the BazaarUpdater SDK we just added can never answer.

`minSdk` stays 29. Nothing about installation or on-device behaviour for Android 10/11/12 users changes:
targetSdk only alters how NEWER platforms treat the app.

## Decisions (do not re-litigate)

| Item | Value | Reason |
|---|---|---|
| `targetSdk` | 34 | equals `compileSdk`, no toolchain bump needed |
| `minSdk` | 29 (unchanged) | Android 10 Go is still the floor |
| `SCHEDULE_EXACT_ALARM` | keep | the only exact-alarm path on API 31/32 |
| `USE_EXACT_ALARM` | ADD | API 33+ grants it automatically and cannot be revoked; a call-to-prayer alarm is an alarm-clock use case. This also preserves Google's "invokes an exact alarm" exemption, which is what lets us start the playback foreground service from a broadcast on Android 12+ |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | ADD | mandatory from target 34 for a `mediaPlayback` foreground service |
| `POST_NOTIFICATIONS` flow | unchanged code | `OnboardingActivity.manualNotifCardNeeded()` already reads `applicationInfo.targetSdkVersion` at runtime, so the real system dialog returns by itself once the target reaches 33 |
| Play policy on `USE_EXACT_ALARM` | accepted | the app ships through Bazaar/Myket/website, never Play |

## Files and owners

Agent A (build + manifest + docs):
1. `app/build.gradle.kts` — `targetSdk = 34`; update the one-line comment above it.
2. `app/src/main/AndroidManifest.xml` — add the two permissions above, rewrite the comment block that
   explains why `USE_EXACT_ALARM` was omitted (it is now wrong), change `tools:targetApi="29"` on
   `<application>` to `"34"`.
3. `app/lint.xml` — the `ExpiredTargetSdkVersion` suppression and its long comment must go: at 34 the
   warning cannot fire, and keeping the ignore would hide a future expiry.
4. `README.md` — retitle "## Why targetSdk 29" to "## Why targetSdk 34", keep the honest history in two
   or three sentences (29 was chosen for background activity starts and FSI access; Bazaar's floor of 32
   ended that trade), state that `minSdk 29` is what keeps Android 10 Go support, and that on Android 14+
   the user grants full-screen-intent access once, with the loud heads-up as the fallback.
5. Update the header line that reads `minSdk 26 · targetSdk 29 · compileSdk 34` to the real values
   (`minSdk 29 · targetSdk 34 · compileSdk 34`).

Agent B (updater fixes found by review):
1. `AppUpdateChecker.kt` — pass `context.applicationContext` into all three SDK calls (the SDK's service
   connection captures the Context; an Activity there leaks a destroyed settings screen). Add a watchdog:
   if no answer arrives within 8 s, answer `UNAVAILABLE` and cancel the watchdog when the real answer
   posts (1.2.0 has no timeout, and a null binder produces no callback at all).
2. `SettingsPanelController.kt` — clear `updateCheckInFlight` in `onResume()` so a hung query cannot
   leave the row permanently dead.
3. `strings.xml` + `values-fa/strings.xml` — `update_unavailable` must not claim Bazaar is missing (the
   row is only drawn when it is installed). Reword to "could not get an answer from Bazaar; try again".
4. `proguard-rules.pro` — the comment's claim about reflection is untrue; say the rule is insurance
   because the AAR ships none.

## Out of scope

Version bump for the store upload, Play Store work, changing `BuildChannel`, touching donation code,
rewriting historical `docs/*CONTRACT*.md` files (they describe past phases and stay as written).

## Verification the controller will run

`:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:assembleRelease`, then `aapt2 dump badging` to
confirm `targetSdkVersion:'34'`, `sdkVersion:'29'`, and that both new permissions are present.
