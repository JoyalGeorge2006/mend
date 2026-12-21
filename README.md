# Mend

A medicine reminder for one phone, with no account and no internet. Exact alarms, one
notification per dose with Taken and Snooze on the lock screen, a daily checklist that
turns over at midnight, and a dose history that stays on the device.

Built for Android 8.0 and up (minSdk 26), targeting Android 15 (targetSdk 35). Kotlin and
Jetpack Compose, Material 3 with wallpaper dynamic colour and a fixed teal fallback.

## What it does

- **Three medicines seeded on first launch**, read from a handwritten prescription. Every
  name, time and food rule is editable, because the handwriting was read with some guesswork:
  - Taxim, morning and night, after food. No strength is recorded anywhere in the app.
  - Colospa 135, morning and night, before food.
  - Kabvie 20, morning, before food.
- **One exact alarm per dose.** `setExactAndAllowWhileIdle`, not an inexact alarm, so 8:00
  means 8:00. Android 12+ needs the Alarms & reminders special access; the app checks it and
  falls back to an inexact alarm rather than failing silently.
- **One notification per dose**, alarm-category channel with an alarm sound, visible on the
  lock screen with Taken and Snooze actions. Snooze is 10 minutes by default, configurable to
  5, 10, 15, 30 or 60 in Settings.
- **A day that rolls over at midnight.** The Today checklist clears, yesterday moves into
  History, and anything still unticked becomes missed.
- **One tap ticks a dose taken** with the exact time recorded. Each dose row also has a small
  menu for Mark taken, Mark skipped and Snooze, so the log can show skipped as well as taken
  and missed.
- **History** for the last 30 days, grouped by day, with taken, skipped and missed and their
  times.
- **Stop a medicine** and every future alarm for it is cancelled. Its history stays.

## Alarms survive a reboot and an update

Every dose is a row in a local SQLite database. `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`,
`TIME_SET` and `TIMEZONE_CHANGED` all land in one receiver that calls `Alarms.resync()`:
the database is reconciled for the current day, every future alarm is rebuilt from it, and
the midnight rollover alarm is re-armed. Nothing depends on an alarm or a process surviving
a restart. The app also resyncs on every open.

## Decisions made inside the spec

- Taxim carries no strength. Only the numbers written on the note (Colospa 135, Kabvie 20) appear.
- A dose left unticked is shown as Missed two hours after its time (`Logic.MISSED_AFTER_MINUTES`),
  so the word means something the same day. Anything still pending at midnight becomes missed
  for good. The window is one constant if midnight-only is preferred.
- Missing permissions never fail silently: Today shows a red banner with a Fix button that
  opens the exact Settings page for notifications or for Alarms & reminders.
- The app declares no INTERNET permission, so it cannot send anything anywhere even by accident.

## Screens

Eleven screens, light and dark, in `docs/mockups/`. The app follows the same layout:
Today, Medicines, Medicine detail, Add or edit medicine with a time picker, History, Settings,
first-run permissions, the lock-screen notification and the stop-medicine confirmation.

## Building a release APK

Requires JDK 17, Android SDK platform 35 and build-tools 35.0.0, and Gradle 8.9.

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
gradle assembleRelease
```

The APK lands at `app/build/outputs/apk/release/app-release.apk`.

Release signing is read from `keystore/mend.jks` when that file exists (see `app/build.gradle.kts`); without it the release APK builds unsigned, which is what a fresh clone does. That keystore
is deliberately not in this repository: it is kept outside the repo so anyone rebuilding
from a clone either drops in their own key or builds unsigned. The key used for the first
build is kept in the owner's Google Drive as `mend-release-key.jks`, outside this repository.
Installing over an existing Mend build requires the same key.

Unit tests for the date, rollover and alarm logic:

```bash
gradle testReleaseUnitTest
```

## Layout

```
app/src/main/java/app/mend/
  Model.kt       data types and the pure date/scheduling maths
  Store.kt       SQLite storage, seeding, reconcile, settings
  Alarms.kt      exact alarm scheduling, resync, midnight rollover
  Notifier.kt    alarm-category channel and the per-dose notification
  MendReceiver.kt boot, update, time change, dose alarm and notification actions
  Theme.kt       Material 3 colour, dynamic with a teal fallback
  Screens.kt     Today and shared components
  Screens2.kt    Medicines, detail, editor, history, settings, setup
  MainActivity.kt navigation
app/src/test/java/app/mend/LogicTest.kt
```
