# Data safety — answers for the store form

Companion to [PRIVACY-POLICY.md](PRIVACY-POLICY.md). Every answer below is
checked against the code; the file that proves it is named next to it. This is the
form for the version that ships the optional online city lookup
(`CitySearchOnline`).

## 1. Collection and sharing

**Does your app collect or share any of the required user data types? — Yes.**
Only one type is transmitted off the device: the text typed into the city search
box (§2). Location, alarms, prayer times and settings never leave the phone.

| Data type | Collected | Shared | Optional | Purpose | Evidence |
|---|---|---|---|---|---|
| Location → Approximate / precise location | **No** | **No** | — | app functionality, on device only | `LocationController` writes to `SharedPreferences`; no HTTP client touches coordinates |
| App activity → In-app search history | **Yes** | **Yes** (Open-Meteo, service provider) | **Yes** | app functionality | `CitySearchOnline.request()` sends the typed text; the offline list answers first |
| Personal info, financial info, health, messages, photos, files, contacts, calendar, web browsing, app info and performance, device or other IDs | No | No | — | — | no such API in the app |

The search text is not linked to any account or device identifier: there is no
account, and the request carries only the text, `count=12`, `language=fa` and
`format=json`. It is not used for advertising, profiling or analytics.

## 2. Location — why the answer is "not collected"

Play means *transmitted off the device* by the app. The app reads location only
through the platform `LocationManager` and stores latitude, longitude, elevation,
timezone, city name and fix time in its own `SharedPreferences`
(`SettingsStore`). No socket is opened with those values anywhere in the code, and
the only `HttpURLConnection` in the project is `CitySearchOnline`.

Two platform paths can still move the values off the phone, and both are described
in the policy:

1. The platform `Geocoder` used for the city name. On a ROM whose geocoder is a
   network service, that system component may send the coordinates to its provider.
   The app only calls it when `Geocoder.isPresent()`, and picking a city from the
   list or typing coordinates avoids it.
2. Android backup (`allowBackup`, `backup_rules.xml` includes `sharedpref`). The
   operating system, not the app, may copy the settings into the user's own backup.

If either path is treated as collection by the reviewer, change the Location row to
**Collected → Approximate and precise location, Shared with the platform provider
or Google backup, Optional, Purpose: app functionality, Encrypted in transit** —
and keep the policy's §Location wording unchanged, since it already states both.

## 3. Alarms and permissions — the Play declarations

Play asks for a written declaration for each of these, separate from Data safety.
The justification must match the manifest and the code, not just the store copy.

| Permission / feature | Declared | Justification | Where it is used |
|---|---|---|---|
| Exact alarms (`SCHEDULE_EXACT_ALARM`) | Yes | a prayer alarm must fire at the minute it was announced, even in doze | `alarm/` scheduler; falls back to inexact when revoked |
| Exact alarms, automatic route (`USE_EXACT_ALARM`) | Yes | API 33+ alternative to the revocable grant above; a call-to-prayer alarm is an alarm-clock use case | `alarm/` scheduler |
| Media-playback foreground service (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`) | Yes | plays the Adhan from a started foreground service, which cannot be blocked by background-start limits | `alarm/AdhanService` |
| Full-screen intent (`USE_FULL_SCREEN_INTENT`) | Yes | the call to prayer is the app's core function and has to reach a locked screen | `ui/AdhanActivity`, `AdhanLaunchPlanner` |
| Display over other apps (`SYSTEM_ALERT_WINDOW`) | Yes, optional | the optional next-prayer ticker; every feature works without it | `overlay/OverlayController` |
| Ignore battery optimisation (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) | Yes, optional | keeps an alarm from being delayed by doze; offered, never forced | settings screen |
| Notifications (`POST_NOTIFICATIONS`) | Yes | shows the prayer alert | `notif/Notifier` |
| Location (`ACCESS_FINE/COARSE_LOCATION`) | Yes, optional | computes prayer times for where the user is; also answered in Data safety §2 | `data/LocationController` |

Both exact-alarm permissions are declared together on purpose: `SCHEDULE_EXACT_ALARM`
is the grant the user can revoke, and `USE_EXACT_ALARM` is the API 33+ route that is
granted automatically and keeps Google's "invokes an exact alarm" foreground-service
exemption intact. Declaring only the first would leave the app at the mercy of a
revocation on newer releases.

## 4. Security practices

- **Encryption in transit:** Yes. The one request is HTTPS to
  `geocoding-api.open-meteo.com`; `HttpURLConnection` performs the platform TLS
  handshake, and no cleartext traffic is configured.
- **Account creation:** No. There is no login, so the follow-up questions about
  account deletion do not apply.
- **Data deletion request URL:** not required, because the app stores nothing on a
  server. Deletion is uninstall or *Clear storage* on the phone (policy §Keeping
  and deleting data).
- **Ads:** No. **App access:** all features are available without a login.
- **Content rating / target audience:** answered in the store listing, not here.

## 5. Ground truth checklist before submitting

1. Re-read `app/src/main/AndroidManifest.xml` and confirm the permission list in §3
   matches exactly — one added or removed permission invalidates the form.
2. Confirm `CitySearchOnline` is still the only `HttpURLConnection`/`java.net` use:
   `grep -rn "openConnection\|HttpURLConnection" app/src/main`.
3. Confirm the policy text still says what §1 and §2 say (same optionality, same
   recipient).
4. Keep `docs/PRIVACY-POLICY.md` at a public URL and paste that URL into Play
   Console → App content → Privacy policy. There is no website yet, so this file is the
   source of that page: publish it (a GitHub Gist or Pages, or a store's own policy field)
   before pasting the URL. Until then the policy still applies through the app itself, and
   the contact address in it (`sbedmon1@gmail.com`) is what users write to.

## 6. Play submission status

Play needs a new app to target API 33 or higher; this app now targets 34, so that
floor is met (README §Why targetSdk 34). What still stands between the app and a Play
listing is policy paperwork and the exact-alarm use-case declaration that `USE_EXACT_ALARM`
requires, not the target level. Bazaar, Myket and the website are served by the same build.
