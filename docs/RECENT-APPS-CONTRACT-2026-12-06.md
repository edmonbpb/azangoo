# Recently-installed apps in the report diagnostics — contract and handoff (2026-12-06)

This file is both the handoff brief and the implementation contract. Read it in full before
touching code. Section 0 is a **decision brief that must be shown to the user and answered**
before any implementation, because the user has not yet approved this feature.

---

## 0. Decision brief — present this, then wait

**Recommendation (mine): option 1 — add the app list only, as one extra `env:` line, silently.**

Why: the single most common cause of a silent adhan on a 1 GB Go handset is a battery cleaner,
"phone booster", task killer or another prayer app installed around the same time. A report today
says "it did not ring" and nothing about what changed on the phone yesterday. The app list answers
that in one line, needs no new permission, and the relay needs no change. The device-admin,
accessibility and VPN probes are a second step: each one is a narrower signal, and accessibility
in particular exposes which services can read the screen — higher sensitivity for less payoff. Do
one thing, measure whether real reports become diagnosable, then decide.

Alternatives:

1. **(Recommended) App list only** — one `env: recent=` line, 48-hour window, capped, silent.
2. **Probes only** — device admin / accessibility / VPN booleans, no app names. Less invasive, but
   it cannot tell the developer *what* was installed, which is the question being asked.
3. **Both at once** — more signal, one bigger diff, more privacy text to write, harder to tell
   which part was useful.
4. **Neither — do nothing.** The existing six probes plus the prayer log may already be enough;
   wait for a real report that cannot be diagnosed.

What the user must decide: whether the app list is acceptable at all (it reveals installed
applications, which Google Play treats as personal and sensitive data), and whether to include the
probes now or later. Everything else below is implementation detail that follows from that answer.

Measured facts behind the recommendation:

- `targetSdk` is **29** (`app/build.gradle.kts:34`), so Android's package-visibility filtering does
  **not** apply — filtering starts at apps targeting API 30. `getInstalledApplications(0)` therefore
  returns every installed app without `QUERY_ALL_PACKAGES`. Verified in the official docs:
  <https://developer.android.com/training/package-visibility> ("When an app targets Android 11
  (API level 30) or higher and queries for information about the other apps… the system filters this
  information by default.").
  **Consequence:** do **not** add `QUERY_ALL_PACKAGES` (not needed), and do **not** raise `targetSdk`
  to fix this — raising it would both break the Android 10 alarm behaviour the app is built around
  and turn this feature into a Play approval question.
- The relay needs **no** change: it clips diagnostics at `MAX_DIAGNOSTICS = 12000` characters
  (`relay/worker.js:12`) and the app already keeps the block under `MAX_BLOCK = 12000`
  (`DiagnosticsFormat.kt:42`), then shrinks it by whole lines to stay under 30000 UTF-8 bytes
  (`ReportClient.buildPayload`).

---

## 1. Verified state — do not rebuild any of this

Commit `e15e462` on branch `master`, clean tree except three unrelated untracked `design/*.html`
demo files (leave them alone). Release APK: 3,829,366 bytes, built and installed on the Samsung
`R58X30GS9QJ` (SM-A155F, Android 16 / SDK 36), one user profile, one package instance.

Existing feature that this extends:

- `data/PrayerLogCodec.kt` — pure codec, no `android.*` imports; **all logic that can be tested
  lives in pure objects**, because the module has only `junit:junit:4.13.2` (plus `org.json` for
  one test class) and **no Robolectric and no `unitTests.returnDefaultValues`**. Anything touching
  `android.*` cannot be unit-tested.
- `data/PrayerLog.kt` — thin Android wrapper around one SharedPreferences key.
- `data/DiagnosticsFormat.kt` — pure formatter: `HEADER`, `MAX_BLOCK = 12000`,
  `block(snapshot)`, `headerLines(snapshot)` (line ~110), `soundTokens`, `healthTokens`, `env()`.
  Truncation keeps the header and the `missed:` section and drops the oldest log lines.
- `data/Diagnostics.kt` — thin Android collector: `block(context)`, `snapshot(context)`,
  `health()` (six probes), `missing()`, `recordingSince()`, `installedAt()`, `probe {}`.
- `data/ReportClient.kt` — `buildPayload(draft, version, device, diagnostics)`; drops diagnostics
  when blank, shrinks by halving at a line boundary, caps the wire body at `MAX_WIRE_BYTES = 30000`.
- `ui/ReportActivity.kt` — `send()` captures `Diagnostics.block(this)`; no preview screen (the user
  rejected one).
- `ui/PrayerLogActivity.kt` — the in-app screen; hides the status line for a prayer that is still
  ahead of us, switched off, or earlier than recording started.
- Privacy line, both locales: `report_privacy` at `res/values/strings.xml:579` and
  `res/values-fa/strings.xml:540`.

Current `env:` lines, in this exact order: `app, device, method, coords, zone, sound, volume,
health, scheduled`. The new line goes **after `health`** and before `scheduled`.

Test baseline: **288 tests, 0 failures, 0 errors**. Run `./gradlew :app:testDebugUnitTest`; the
XML under `app/build/test-results/testDebugUnitTest/` is the evidence.

---

## 2. Implementation, if the user chooses option 1 (app list only)

### 2.1 Keep the pure/Android split

Add the formatting rule to the pure side, so it can be tested:

```kotlin
// in DiagnosticsFormat.kt, next to soundTokens / healthTokens
/**
 * "com.foo.bar:new com.baz:upd +2more", newest first, or "none".
 * A negative/zero timestamp means the ROM did not record one and the app is skipped.
 */
fun recentAppTokens(
    apps: List<RecentApp>,        // (packageName, firstInstallAt, updatedAt) — plain data, no android.*
    nowMillis: Long,
    windowHours: Int = 48,
    maxEntries: Int = 20
): String
```

`RecentApp` belongs in the pure file (a `data class` is fine; no `android.*` import). Rules the
tests must pin down:

- An app is included when `firstInstallAt` **or** `updatedAt` falls inside the window. Mark which:
  `:new` when installed inside the window, `:upd` otherwise. Both inside the window → `:new`.
- Newest first (by the later of the two timestamps), stable for equal timestamps.
- `firstInstallAt <= 0` or `updatedAt <= 0` → skip (OEM preloads and ROM image apps often carry
  a zero or a ROM-build timestamp; a bad number must never appear as a "new app").
- More than `maxEntries` → keep the first `maxEntries` and append `+Nmore` so truncation is
  visible; never silently drop.
- Empty result → `none`.
- System apps: **include** them but prefix `sys/` (e.g. `sys/com.samsung.android.foo:upd`).
  A Go ROM sometimes ships the battery cleaner as a system app; hiding those would hide exactly the
  suspect. Say so in the line's contract comment.
- The Android collector excludes its own `packageName`.

### 2.2 Collector (thin, untested)

In `Diagnostics.snapshot()`, build the raw list and pass it through the pure formatter:

```kotlin
private fun recentApps(context: Context, now: Long): String = runCatching {
    val pm = context.packageManager
    val apps = pm.getInstalledApplications(0)
        .asSequence()
        .filter { it.packageName != context.packageName }
        .map {
            RecentApp(
                packageName = it.packageName,
                firstInstallAt = it.firstInstallTime,
                updatedAt = it.lastUpdateTime,
                system = (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            )
        }
        .toList()
    DiagnosticsFormat.recentAppTokens(apps, now)
}.getOrDefault("none")
```

Wrap in `runCatching` like `probe {}` — a ROM that throws must read as `none`, never lose the
report.

Add `recentApps: String` to `DiagnosticsSnapshot` and emit `env("recent", snapshot.recentApps)`
between `health` and `scheduled` in `headerLines()`.

### 2.3 Privacy text must name it

The form's disclosure is the user's only notice. Extend `report_privacy` in **both** locales to say
the list of apps installed or updated in the last 48 hours is included. Persian must be natural
prose (no literal translation of "diagnostics"), and must keep the same claim pattern as the
existing sentence: what is sent, and that nothing else is collected.

### 2.4 Tests

Extend `data/DiagnosticsFormatTest.kt` (pure JUnit 4 only):

- Installed inside the window → `:new`; updated inside → `:upd`; both inside → `:new`.
- Nothing inside → `none`.
- A zero timestamp is skipped.
- More than the cap → exactly `maxEntries` tokens plus a `+Nmore` marker.
- Newest first.
- `sys/` prefix applied.

**The exact-block test `blockMatchesTheContractSampleExactly` will fail by design** — update its
expected text to include the new line in the right position. Do not relax it to a substring check;
its whole value is pinning the shape.

### 2.5 Acceptance

- `./gradlew :app:testDebugUnitTest` green, with the exact-block test still asserting the full text.
- `./gradlew :app:assembleRelease` green; signed with the existing keystore.
- On the phone: install an app (or update one), open **تنظیمات → دربارهٔ آذان‌گو → گزارش یا پیشنهاد
  بفرست**, send one report, then read the issue with `gh issue view <n> --repo edmonbpb/azangoo`
  and confirm `env: recent=` lists that package with `:new` or `:upd`. Delete the test issue
  afterwards with `gh issue delete <n> --yes`.
- One package instance, one user profile after install (`pm list packages --user 0`,
  `pm list packages --user 95`; `pm remove-user` is forbidden).

---

## 3. Optional step 2 — probes (only if the user picks option 2 or 3)

Each is one `env:` line next to `recent`, each a thin collector call wrapped in `runCatching`:

- `guards=admin=1 a11y=0 vpn=1` — `DevicePolicyManager.getActiveAdmins()` non-empty;
  `AccessibilityManager.getEnabledAccessibilityServiceList(...)` non-empty;
  `NetworkCapabilities.hasTransport(TRANSPORT_VPN)`. None of these needs a permission.
- Do **not** print the names of admin apps or accessibility services in this step; booleans only.
  Names are a separate decision because they identify other apps the user trusts.
- Same test rule: the token builder is pure and tested; the collector is thin.

---

## 4. Working rules for the fresh session

- Multi-file code goes through a team of subagents over disjoint file sets with this file as the
  shared contract; one read-only reviewer per delivery; builds, tests and every device run belong
  to the controller alone, one at a time; verify each agent's claim against the diff instead of
  trusting its report. A change under twenty lines in one file may be done inline.
- Only `emulator-5554` for ARTEMIS-style tooling; `6517e41c` is the UFI 4G modem and must never be
  installed on, tapped or locked. The phone `R58X30GS9QJ` is the verification device; if it drops
  off USB, say so instead of installing anywhere else.
- Never ask for or print a credential. The relay's `GH_TOKEN` lives in Cloudflare as a Worker
  secret; it expires **2027-01-04** and is not in this repository.
- Keep the module's constraints: `minSdk 29`, `targetSdk 34` (raised from 29 for Bazaar's
  32 floor; `minSdk 29` is what still covers Android 10 Go), classic views, no Compose, no
  Material Components, no new dependencies unless the user asks.
- Report in plain Persian, one point per line, each with my own recommendation.
- Do not commit unless the user asks. If asked, keep the calendar/design work separate from this
  feature, as was done for `e15e462`.
