# In-app report form + About screen — implementation contract

Two deliverables, written by two agents over disjoint files, on top of the already-working transport
(`relay/worker.js` → `https://azangoo-reports.sbedmon13379.workers.dev/`). The transport is verified; do not
change it and do not touch `relay/`.

## Shared facts (both agents)

- App: Kotlin, Android views + ViewBinding, `minSdk 29`, `versionName "2.1.0"`, `versionCode 2`.
- Locales: `values/strings.xml` (English) and `values-fa/strings.xml` (Persian). Every new string needs both.
- Base class for screens: `com.azangoo.adhan.ui.LocalizedActivity` (handles theme, locale, font).
- Cross-component intents live in `com.azangoo.adhan.Intents`; add factory functions there.
- Manifest: every activity needs `android:configChanges="keyboardHidden|orientation|screenSize|locale|layoutDirection|uiMode|density|fontScale"`, `android:exported="false"`, `android:parentActivityName=".ui.MainActivity"`.
- Row styling: reuse `?attr/azRow` + `?attr/azRowElevation` backgrounds, `@dimen/screen_margin`, `@dimen/text_body` / `text_title` / `text_caption`, `?attr/azButton`, `?attr/azToolbarBand`, `?attr/azToolbarInk`. Do not invent colours.
- Keystore/BuildConfig: `buildConfig = true`; use `BuildConfig.VERSION_NAME` for the version line. Never hardcode "2.1.0" in Kotlin.
- No new dependencies. Use `HttpURLConnection` like `data/CitySearchOnline.kt` does.
- No comments unless the reason is not obvious. Keep each file small.

## Agent A — About screen

Files: `ui/AboutActivity.kt`, `res/layout/activity_about.xml`, manifest entry, `Intents.about()`, strings.

Content, top to bottom:
1. Toolbar with Back button + title `section_about`.
2. App name (large) and `Azangoo` logo text row; version from `BuildConfig.VERSION_NAME` formatted with a string
   `about_version` = `Version %1$s` / `نسخه %1$s` — use Persian digits in the Persian string the same way the
   rest of the app does (`data/PersianText.kt` — check the helper and reuse it, do not write your own).
3. `about_license` — free & MIT (reuse existing `app_license` text if it fits; otherwise a new string).
4. Two tappable rows, styled like `item_setting_value`:
   - **Send a report or suggestion** → opens `ReportActivity` (Agent B's class). Declare the dependency as
     `Intents.report(context)`; if Agent B has not merged yet, the intent factory simply exists in `Intents.kt`
     only once. Coordinate by adding your own factory names only.
   - **GitHub** → `https://github.com/edmonbpb/azangoo` in the browser (`Intent.ACTION_VIEW`).
5. A footer line `about_made_with` — one short sentence, no personal data.

Do not put an email address in the About screen in this delivery. The user has not chosen the support address yet;
leave a single `TODO`-free placeholder by simply omitting the row. Report that you omitted it and why.

## Agent B — Report form

Files: `data/ReportClient.kt`, `ui/ReportActivity.kt`, `res/layout/activity_report.xml`, manifest entry,
`Intents.report()`, strings, and one unit test `test/.../data/ReportClientTest.kt`.

### `ReportClient`

- `data class Draft(val type: Type, val text: String)` with `enum class Type(val wire: String) { BUG("bug"), SUGGESTION("suggestion") }`.
- `fun buildPayload(draft: Draft, appVersion: String, device: String): String` — returns compact JSON with exactly
  `type`, `text`, `app_version`, `device`. Build it with `JSONObject` so escaping is not hand-rolled.
- `fun deviceLabel(): String` — `"${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}"`, collapsed
  whitespace, max 120 chars. Truncate in the same function.
- `fun trimText(raw: String): String` — trims, collapses runs of blank lines to one, caps at 4000 chars (the Worker
  accepts 8000; 4000 leaves room and matches the form's counter).
- `fun post(payload: String, callback: (Result) -> Unit)` where `sealed class Result { object Ok; object TooLong;
  object RateLimited; object Rejected; object Offline; object ServerError }`.
  - POST to `https://azangoo-reports.sbedmon13379.workers.dev/`, `Content-Type: application/json`, 8 s connect/read
    timeout, daemon single-thread executor like `CitySearchOnline`.
  - Map status: 200 → `Ok`; 413 → `TooLong`; 429 → `RateLimited`; 400 → `Rejected`; `IOException`/no network →
    `Offline`; anything else → `ServerError`.
  - Cancel the previous request when a new one starts; expose `shutdown()`.

### `ReportActivity`

- Two selectable type buttons (bug / suggestion) — use `?attr/azButton` for the selected one and plain text row for
  the other. Default `SUGGESTION`.
- One multiline `EditText` with a live counter `n / 4000` (`report_counter`), hint `report_hint`.
- One send button, disabled while text is blank or a request is in flight; while in flight show `report_sending`.
- On each result show a Persian/English message and keep the text so nothing is lost except on `Ok`, where the field
  clears and a `report_sent` confirmation appears:
  - `Ok` → `report_sent`
  - `TooLong` → `report_too_long`
  - `RateLimited` → `report_rate_limited` ("Wait a few minutes and try again")
  - `Rejected` → `report_rejected`
  - `Offline` → `report_offline` + a second button `report_send_email` that opens a `mailto:` intent with subject and
    body prefilled from the draft. The address comes from a single string resource `support_email`
    (`sbedmon1@gmail.com`, the owner's own address, set 2026-12-05). The fallback always reads the text currently on
    screen, so an edit made after a failed send still opens in the mail app.
  - `ServerError` → `report_server_error`
- Never block the main thread; post results back with a `Handler(Looper.getMainLooper())`.
- Persist the draft text across rotation via `onSaveInstanceState` (the activity declares `configChanges` for
  orientation, so also implement `onRetainCustomNonConfigurationInstance` or simply rely on `onSaveInstanceState`
  being called — verify which one applies and say which you used).

## Verification each agent must run and report

- `node --check` is irrelevant for Kotlin; instead report the exact Gradle command you did NOT run and why
  (the controller owns builds). Do not run Gradle at all.
- Unit test for `ReportClient`: payload JSON keys and escaping, trimming/capping, device label truncation, and the
  status→Result mapping through an injectable fake. Make the mapping testable without network by extracting a pure
  `fun mapStatus(code: Int): Result` and testing that directly. State clearly if anything could not be tested offline.

## Out of scope for both

Gradle builds, device installs, Git commits, changes under `relay/`, translations into any language other than
`values/` and `values-fa/`.
