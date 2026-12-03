# Azangoo privacy policy

Applies to the Android app **Azangoo — آذان** (`com.azangoo.adhan`), version 2.1.0.
Effective 2026-12-03. Contact: **sbedmon1@gmail.com**. There is no account system, so there
is nothing to sign in to, and there is no website.

The app has no accounts, no analytics, no advertising, no crash reporting and no
third-party SDKs beyond AndroidX. Nearly everything it knows stays on the phone.

## The short version

| What | Where it lives | Leaves the phone? |
|---|---|---|
| Coordinates, elevation, timezone, city name, fix time | app-private storage on this phone | no |
| A city name produced by reverse geocoding | app-private storage on this phone | only if this device's own geocoder is a network one |
| The text you type into the city search box | `geocoding-api.open-meteo.com` over HTTPS | yes, only when you type 2+ characters and the bundled list has no match |
| Prayer times, alarms, chosen sound, font, theme | app-private storage on this phone | no |
| Usage analytics, advertising ID, crash reports | — | none exist |

## Location

Location is optional. The app is fully usable from the bundled 34,000-row city list
or from coordinates typed by hand, and it never asks for location on first launch.

- **What is read.** With a location permission granted and the location mode set to
  GPS, the app asks the platform `LocationManager` for one fix: latitude, longitude,
  altitude (0 when absent) and the device timezone. It also asks the platform
  geocoder for a city name.
- **Where it goes.** Nowhere. The coordinates are written into the app's private
  `SharedPreferences` on this phone so the prayer times survive a restart. They are
  not uploaded to any server, and the developer never sees them.
- **Reverse geocoding.** The city name comes from the platform `Geocoder`, and only
  when `Geocoder.isPresent()`; on many Android 10 Go builds it is absent and the
  app uses the nearest row of the bundled city list instead. On ROMs where the
  platform geocoder is a network service (for example a build with Google
  services), that system component - not this app - may send the coordinates to
  its provider to answer the lookup. Choosing a city from the list or typing
  coordinates by hand avoids it entirely.
- **Accuracy.** The app asks for one coarse fix, does not track movement in the
  background, and stops listening after the first result or after 25 seconds.
  Background location is not requested and not used.
- **Turning it off.** Settings → location mode → *city* or *manual* stops all
  location reads; revoking the permission in Android settings does the same.

## City search over the network

This is the only network path in the app. It exists because the bundled list is
Latin-only: a Persian speaker searching for a village spelled differently, or a town
whose row is missing, would otherwise get an empty list.

- **What is sent.** One HTTPS `GET` to `geocoding-api.open-meteo.com`: the text you
  typed, `count=12`, `language=fa`, `format=json`. That is the whole request. No
  device identifier, no advertising ID, no account, no coordinates, no cookies, no
  app history.
- **When.** Only after the offline search has already answered an empty list, and
  only for 2 or more characters. The search box is optional: picking from the
  bundled list or typing coordinates never touches the network.
- **What comes back.** Up to 12 rows (name, country, coordinates, elevation,
  timezone). A row is used only if you tap it, and then it is stored on the phone
  like any other city.
- **Failure.** No network, a captive portal, a 5xx or malformed JSON all end in an
  empty list; the offline results stay on screen. A failed lookup never blocks the
  app.
- Open-Meteo is a separate service and applies its own privacy policy to the
  requests it receives.

## Alarms, notifications and the Adhan screen

All alarm work is local. The app schedules exact alarms with the platform
`AlarmManager`, posts notifications through `NotificationManagerCompat`, and plays
the call to prayer with its own bundled audio.

- **Exact alarms.** `SCHEDULE_EXACT_ALARM` keeps a prayer alarm on time when the
  phone is idle. Android 12+ users can revoke it in system settings; the app then
  falls back to inexact alarms and says so. Nothing about the alarm is sent
  anywhere.
- **Notifications.** `POST_NOTIFICATIONS` is only used to show the prayer alert. If
  it is denied, the app skips the alert and logs it; no data is collected either
  way.
- **Full-screen Adhan screen.** `USE_FULL_SCREEN_INTENT` opens the dim Adhan screen
  over the lock screen at prayer time, which is the whole point of a call to prayer.
  It shows the prayer name and time and nothing else.
- **Overlay ticker (optional).** `SYSTEM_ALERT_WINDOW` is only used for the
  optional next-prayer ticker. Every feature works without it, and the app never
  sends the user to the restricted-settings screen to ask for it.
- **Battery optimisation.** `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` is offered, not
  forced, so that an alarm is not delayed by doze. Declining changes nothing else.

## Backup

`android:allowBackup` is on and the backup rules include the app's preferences
(`sharedpref`). That means the operating system - not this app, and not the
developer - may copy the settings, including the stored coordinates and city, into
the user's own Android backup (for example Google Drive), encrypted with the user's
account. The developer never receives that copy. To keep the data off the backup,
turn off *Back up to Google Drive* in Android settings; the app keeps working.

## What is never collected

No name, email, phone number, contacts, calendar, messages, photos, files, health
or financial data. No advertising ID, no analytics events, no crash reports, no
device identifiers and no location history. There is no account and no purchase
flow in this version.

## Children

The app is a prayer-time tool for general audiences and is not directed to children
under 13. It collects nothing from anyone, so it collects nothing from a child.

## Keeping and deleting data

Everything the app stores is on the phone, in its private storage, and is removed
when you uninstall the app or use Android settings → Apps → Azangoo → Storage →
*Clear storage*. Because nothing is stored on a server, there is no server-side copy
to delete and no deletion request to file. Settings → reset restores the defaults
without uninstalling.

## Changes

If a future version adds analytics, ads, accounts or any new network call, this
policy and the store's Data safety form will be updated before that version ships.

## Contact

Questions or a deletion request: write to **sbedmon1@gmail.com**. Because no server holds user
data, the answer will usually be that there is nothing to delete beyond the phone's own storage.
