# Azangoo — آذان for Android 10 Go Edition

An offline-first call-to-prayer app for the lowest-spec devices: 1–2 GB RAM, Android 10 (Go),
no Google Play Services, no accounts. Prayer times, location and alarms never leave the phone;
the only network call is the optional city lookup in `CitySearchOnline`, which sends just the text
typed into the search box. See [docs/PRIVACY-POLICY.md](docs/PRIVACY-POLICY.md) and
[docs/DATA-SAFETY.md](docs/DATA-SAFETY.md).

`minSdk 26 · targetSdk 29 · compileSdk 34 · Kotlin · Views (no Compose) · no Play Services`

## Why targetSdk 29

Targeting 29 is not an accident of the requested device, and it is load-bearing for two features:

- **Background Activity starts.** Android 10 introduced them, and Android 12 tightened them again.
  An app that *targets* 29 keeps the behaviour of the platform it was designed for, so the
  full-screen Adhan path chosen here is the one that actually works on the target hardware.
- **Full-screen intent access.** From Android 14 the user can revoke
  `USE_FULL_SCREEN_INTENT` per app, but only for apps targeting 34+. Targeting 29 keeps that
  channel available while [AdhanLaunchPlanner] still probes for it, because budget ROMs revoke it
  themselves.

`minSdk 26` means `java.time` is available natively, so the build skips core-library desugaring —
roughly a megabyte not spent, on a device where that megabyte is the difference between keeping the
prayer list in memory or not.

## The Android 10 "display over other apps" problem, and what replaced it

Android 10 blocks Activity starts from the background and restricts what a
`SYSTEM_ALERT_WINDOW` window may contain. A conventional Adhan app — *alarm fires, launcher-style
overlay appears* — therefore silently stops working on exactly the devices this project targets.

The answer here is not a trick that re-enables that design. It is a design that does not need it:

| Layer | Mechanism | Needs "display over other apps"? |
|---|---|---|
| Sound | `AdhanService`, a started **foreground** service (`mediaPlayback`), owning the only `MediaPlayer` | No — foreground services are exempt from background-start limits |
| Screen | `CATEGORY_ALARM` notification + `setFullScreenIntent()`, on an Activity with `showWhenLocked` / `turnScreenOn` | No — this is the sanctioned background-launch path |
| Fallback | Loud heads-up notification on its own channel, if full-screen intents are refused | No |
| Enhancement | Small draggable next-prayer ticker drawn over other apps | **Yes — and only this** |

`AlarmReceiver` starts the service *before* it chooses a display mode, and that ordering is the
whole workaround: with every visual path denied, the Adhan is still audible and still on time.
`SYSTEM_ALERT_WINDOW` is declared in the manifest with a comment saying so, is only ever read by
`OverlayService`, and its absence never disables a prayer alert. The user-visible explanation of the
same thing is `R.string.overlay_explained`, shown on the Adhan screen when the user has chosen a
non-full-screen mode and translated into English and Persian.

## Accuracy

Prayer times are computed from solar position, not from a lookup table:

- solar declination and equation of time, Julian date, hour angle for a given altitude
- horizon dip `-0.833°`, plus `0.0347·√elevation` when the elevation is known
- Asr from the shadow factor (standard or Hanafi), Isha from angle or from the Makkah interval rule
- high-latitude night-portion rules, including the `angle/60`-of-the-night reading the reference
  implementations use
- a **continuous-time** solver: `transit` and each event are found by fixed-point iteration on
  apparent solar time, so half-hour and 45-minute zones (`+05:45` Kathmandu, `+03:30` Tehran),
  daylight-saving transitions and date-line cases come out exact rather than corrected afterwards

The engine is checked against 47 real-world fixtures captured from the free Aladhan API
(`app/src/test/resources/fixtures/prayer_times.tsv`, regenerable with
`tools/fetch_prayer_fixtures.py`), covering Tehran, Makkah, Reykjavík, Tromsø, Kathmandu, Auckland,
Dhaka and DST-boundary dates. Running the tests needs no network: the fixture file is committed.

```
./gradlew :app:testDebugUnitTest     # prayer maths, Hijri calendar, Qibla, high-latitude rules
./gradlew :app:assembleDebug
```

## Build and dependencies

Everything is Google's or Maven Central's, under Apache-2.0 or similar: AndroidX (core, appcompat,
preference, recyclerview, localbroadcastmanager, lifecycle) and Material. Nothing is fetched at
runtime, and the release build is `minifyEnabled` + `shrinkResources` signed with the debug key so a
size check is reproducible without a keystore.

`gradle.properties` sets `-Xmx1536m` and enables the build cache: this project is meant to be
buildable on the same class of machine that runs the app.

## Building and verifying

```
./gradlew :app:testDebugUnitTest     # 197 tests, incl. the 47-row published-times fixture
./gradlew :app:assembleDebug
```

`dl.google.com` is unreachable from some build sandboxes (it answers 404 for poms and aars). Rather
than commit a mirror into the project — `google()` is the canonical source for every artifact used
here — `gradle/sandbox-mirror.init.gradle` reorders the repositories Gradle already declares, and is
opt-in:

```
./gradlew -I gradle/sandbox-mirror.init.gradle :app:assembleDebug
```

Without `-I` the build talks to `google()` and `mavenCentral()` as normal.

Verified on an Android 10 (API 29) emulator with the app's process stopped and the screen asleep: an
`AlarmReceiver` broadcast brought up `AdhanService`, requested exclusive audio focus, posted the
`CATEGORY_ALARM` notification and ran `AdhanActivity` over the keyguard through its full-screen
intent. Release APK: 3.59 MB, of which 1.44 MB is the bundled Adhan audio (six Ogg/Vorbis tracks,
stored uncompressed) and 714 KB the city gazetteer. The per-track ownership and encoding notes are in
`ASSETS.md` §1.6.

`:app:testDebugUnitTest` is 197 tests, including a comparison against 47 rows of published timetables.
`lintVitalRelease` reports one error, `ExpiredTargetSdkVersion`, which is the point of `## Why
targetSdk 29` above rather than something to fix; the app is built for sideloading onto Android 10 Go
handsets, not for Play.

The same flows were re-checked on an LDPlayer 9 instance running Android 14 (API 34) as a
forward-compatibility pass: install, timetable, full-screen Adhan with exclusive alarm audio focus,
STOP teardown, ticker overlay and the language switch all behave there too.

A third pass on a Samsung Galaxy A15 5G (SM-A155F) running Android 16 (API 36) found six defects that
neither emulator exposed, all since fixed: the service could be torn down before it had gone
foreground, which Android kills as `ForegroundServiceDidNotStartInTimeException`; granting GPS from
the main screen never recorded onboarding, so nothing re-armed the alarm on the next launch; two
competing locale mechanisms left the visible screen in the old language; every "open settings" link
on the health screen was rejected for carrying a redundant `package:` data URI; the health rows
wrapped their titles mid-word on a wide display; and the toolbar's back control was labelled
"Cancel". Exact alarms still register with `window=0` on API 36 through the `compat` exemption that
`targetSdk 29` buys, and the release APK installs and runs unmodified.

## Free assets

See [`ASSETS.md`](ASSETS.md) for provenance, licence and the exact commands used. In short:

- `res/raw/adhan.ogg` — recording of the Adhan by Nasser al-Qatami, Public Domain Mark 1.0
  (source read from the item's own metadata)
- `res/raw/chime.ogg`, `beep.ogg` — synthesised for this project with ffmpeg
- `assets/cities.csv` — 34 148 cities from GeoNames `cities15000` (CC-BY 4.0), with IANA zones and
  SRTM elevation where GeoNames had none

The code is MIT (see [`LICENSE`](LICENSE)); asset ownership is recorded per file in `ASSETS.md`
§1.6.

## Layout of the source

```
core/      astronomy, prayer-time solver, calculation methods, Hijri calendar, Qibla
data/      settings (the single source of user intent), city gazetteer, schedule, sound specs, GPS
alarm/     exact-alarm scheduling, the receiver that Android wakes, boot re-arming, the audio service
notif/     channels and the launch planner that decides how the screen appears
overlay/   the optional ticker, and the permission probes
ui/        main, Adhan screen, settings, city picker, health check
```

## Diagnostic screen

`PermissionHealthActivity` exists because on Xiaomi/Huawei/Oppo/Vivo Go firmware the failure mode of
a prayer app is not an error — it is that Fajr never arrives. It shows one line per capability the
app can lose, separates "blocked" from "off but optional", and links to the right system page.

## Languages

English and Persian (فارسی), the only two languages the app ships; Persian is right-to-left. The
strings live in `res/values{,-fa}/strings.xml`; the in-app language choice is applied without a
restart.
