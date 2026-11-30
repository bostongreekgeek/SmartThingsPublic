# Keep going

A fast, polished note-taking app for Android — everything you love about Google Keep, plus the
**location reminders** Google removed: "remind me when I get to the grocery store", "…when I leave work".

## Features

**Notes & lists**
- Text notes and checklists, with smooth Keep-style list editing: Enter adds an item, Backspace on an empty item removes it, pasted lines become separate items, and checked items move into a collapsible section
- Photos: take a picture or pick several from the gallery, with a pinch-to-zoom viewer
- 12 note colours, pin, archive, Trash (auto-emptied after 7 days, with Undo everywhere)
- Labels: create, rename and delete them; filter by label from the drawer; bulk-label notes
- Grid or list layout (adaptive columns on tablets and foldables)
- Multi-select: pin, colour, label, archive, copy or delete many notes at once
- Instant search across titles, bodies, list items, labels and places, plus filter chips (Reminders, Places, Lists, Images, colour, label)

**Reminders**
- Time reminders: quick picks (this afternoon, this evening, tomorrow morning, this weekend, next week) or a custom date and time; repeat daily, weekly, monthly or yearly
- **Location reminders**: trigger on arrive or leave, with a configurable radius (75 m – 1 km), and "remind me every time" for recurring errands
- Pick a place by search, by dropping a pin on a map, from your current location, or from your saved places (Home, Work, …)
- **Google Maps integration**: in Google Maps, tap *Share → Keep going* on any place and a note with a location reminder for that place is created. Notifications and notes have a *Directions* button that opens Google Maps navigation.
- Notification actions: Done, Snooze, *Next time* (re-arm a place reminder), Directions
- Reminders survive reboots and app updates

**Polish**
- Material 3 design with its own teal and amber look, full dark mode, and optional Material You dynamic colour
- Edge-to-edge layout, splash screen, themed (monochrome) icon, predictive back
- Launcher shortcuts: New note / New list / Photo note
- Share any text or image into the app
- JSON export and import of notes, lists, labels and places
- No account, no ads, no tracking: all data stays on your phone. The map uses OpenStreetMap and needs no API key.

## Install on your phone

### Option A – download the APK built by GitHub Actions
1. Open the repository on GitHub → **Actions** → **Keep going (Android)** → the latest green run.
2. Download the **KeepGoing-apk** artifact (a zip) and unzip it. Inside are `KeepGoing.apk` (optimised release build, recommended) and `KeepGoing-debug.apk`.
3. Install it on your phone in either of these ways:
   - **USB:** enable *Developer options → USB debugging* on the phone, connect it, then run `adb install -r KeepGoing.apk` on your laptop.
   - **No cable:** copy the APK to the phone (Drive, email, USB file transfer), tap it, and allow "Install unknown apps" when prompted.

### Option B – build it yourself with Android Studio
1. Install [Android Studio](https://developer.android.com/studio) (Ladybug or newer).
2. **File → Open…** and choose this `keep-going` folder. Let Gradle sync.
3. Plug in your phone (USB debugging on), select it in the device menu and press ▶ **Run**.

From a terminal: `./gradlew assembleRelease` builds `app/build/outputs/apk/release/app-release.apk`.

> Release builds are signed with the local debug key so they install directly. To publish on Google Play, create
> `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) next to `settings.gradle.kts`.

## First run: permissions for location reminders
Location reminders use Android geofencing, which needs:
1. **Location → Allow while using the app, Precise** (asked when you first choose a place)
2. **Location → Allow all the time** (Android sends you to Settings for this)
3. **Notifications**, and on Android 12+ **Alarms & reminders**, so time reminders fire exactly on time

The **Settings → Permissions** screen shows the status of each and links straight to the right system page.
For the most reliable place reminders, keep Location on and leave battery optimisation at its default ("Optimised") or set it to "Unrestricted".

## Tech
Kotlin · Jetpack Compose (Material 3) · Room · DataStore · Navigation Compose · AlarmManager ·
Google Play Services geofencing and fused location · osmdroid (OpenStreetMap) · Coil. Min SDK 26 (Android 8), target SDK 35.
