# azangoo privacy policy

Applies to the Android app **azangoo — اذان‌گو** (`com.azangoo.adhan`), version 2.1.2.
Effective 2026-12-09. Contact: **sbedmon1@gmail.com**. There is no account system, so there
is nothing to sign in to, and there is no website.

The app has no accounts, no analytics, no advertising and no crash reporting. Three things can
touch the internet, each only when the user starts it: the optional city lookup while typing, the
Cafe Bazaar update check on tap, and the report form the user sends. It bundles one third-party
component, the Cafe Bazaar in-app updater, used only when the user taps "Check for updates" on a
phone that has Cafe Bazaar installed. Nearly everything it knows stays on the phone.

> The in-app screen under **About › Privacy policy** loads `assets/privacy/privacy_*.txt`. That
> asset is the single source of truth shown to users; keep this document and the asset in step.

## The short version

| What | Where it lives | Leaves the phone? |
|---|---|---|
| Coordinates, elevation, timezone, city name, fix time | app-private storage on this phone | no |
| A city name produced by reverse geocoding | app-private storage on this phone | only if this device's own geocoder is a network one |
| The text you type into the city search box | `geocoding-api.open-meteo.com` over HTTPS | yes, only when you type 2+ characters and the bundled list has no match |
| Prayer times, alarms, chosen sound, font, theme | app-private storage on this phone | no |
| Update check on tap (via Cafe Bazaar) | nothing stored; the answer is shown and discarded | the installed package id only, and only when you tap Check for updates with Bazaar installed |
| A report or suggestion you send from the report form | nothing stored on success | the text you typed, bug/suggestion flag, app version, phone model, Android version, and a short diagnostic block (see below), only when you tap send |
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
  not uploaded to any server — the report form does not include them either; it
  records only whether the times came from GPS, a chosen city or typed coordinates —
  and the developer never sees them.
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

This is one of three network paths in the app (the others are the update check and the report
form below). It exists because the bundled list is Latin-only: a Persian speaker searching for a
village spelled differently, or a town whose row is missing, would otherwise get an empty list.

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

## Update check (Cafe Bazaar)

The app bundles the Cafe Bazaar in-app updater. It runs only when you tap **Check for
updates** on the settings screen, and only on a phone that has Cafe Bazaar installed; if
the store is absent the row is not shown at all.

- **What is sent.** Nothing from the app beyond the installed package id. The updater asks
  the Cafe Bazaar app on the same phone whether a newer build of this package exists; that
  answer travels through Bazaar's own SDK and its servers, not through code written here.
- **What comes back.** The store's answer: either "you are on the newest version" or a
  prompt to download and install the update through Bazaar.
- **No tracking.** The app stores no result of this check and sends no device identifier,
  no account and no location with it.
- If a future version adds any other third-party component or network call, this policy and
  the store's data-safety form are updated before that version ships.

## Sending a report or suggestion

The report form is optional and only runs when the user taps send.

- **What is sent.** The text you typed, whether you marked it a bug or a suggestion, the app
  version, your phone model and Android version, and a short diagnostic block about this app's
  own state: the calculation method, how your times were set (by GPS, by city, or by coordinates
  you typed — the source only, never the values), the timezone, the chosen recitation sound, the
  notification permission state, the last two days of this app's own prayer log, and any prayer
  time that passed without an alert.
- **Where it goes.** One HTTPS `POST` to a small relay run for this project. It is not an
  analytics service and it holds no account for you.
- **When it does not.** Nothing is sent when the form is empty. If there is no connection the
  report is never retried in the background; the screen instead offers to hand the same text to
  your email app.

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
when you uninstall the app or use Android settings → Apps → azangoo → Storage →
*Clear storage*. Because nothing is stored on a server, there is no server-side copy
to delete and no deletion request to file. Settings → reset restores the defaults
without uninstalling.

## Changes

If a future version adds analytics, ads, accounts or any new network call, this
policy and the store's Data safety form will be updated before that version ships.

## Contact

Questions or a deletion request: write to **sbedmon1@gmail.com**. Because no server holds user
data, the answer will usually be that there is nothing to delete beyond the phone's own storage.
