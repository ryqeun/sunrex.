# Sunrex: project context for any Claude

Read this, `claude.md` and `docs/BRAND.md` before doing anything. Last updated Dec 2, 2026.
For the latest status and open requests between chat Claude and Claude Code, see `docs/HANDOFF.md`.

## The owner and how he works

- Builds from an Android phone only: no PC, no Android Studio.
- Code is written by Claude Code in cloud sessions in this repo. GitHub Actions builds the APK;
  every push to `main` publishes `sunrex.apk` (R8 release build, the one to install) and `sunrex-debug.apk` to the GitHub Release called "latest".
- Tests on a Vivo V2453A running Android 16.
- Images (mascot, banner, memes) are made in ChatGPT from the prompts in `docs/BRAND.md`.
- Wants decisions and notes kept in Graphify too (workspace "coin animation.", repo ryqeun/shorts-render).
  This file is the copy for Claudes that don't have Graphify yet.

## Product

- Android mission alarm clock. Studio: **Spry** (renamed from Runes on Dec 2, 2026: "Runes" was crowded and every Gmail with it was taken;
  spry = lively, full of energy). Store title "Sunrex: Mission Alarm Clock". The developer name on Google Play should be Spry.
  Tagline "The Alarm That Fights Back."
- Kotlin, Jetpack Compose, Material 3, applicationId `spry.sunrex` (final, 2026-12-03), code package `com.runes.sunrex`, minSdk 26.
- Why it exists: Alarmy's 1-star reviews complain most about alarms not ringing, subscription and billing problems,
  intrusive ads, lag, and paywalled features. Sunrex wins on reliability, no ads, and a one-time unlock.
- Name history: Riser and RiseRunes were dropped (crowded names). "Sunrex" was chosen Nov 29, 2026.
  RUCKUS (an iOS mission alarm with a grumpy-clock mascot) exists, so Sunrex must look clearly different.

## Accounts

- Private login Gmail: the owner knows it (owns the Play Console and logins). Never write it in this repo: the repo is public for a while.
- Public studio Gmail: a Spry-based address, being created Dec 2, 2026.
- applicationId switched to `spry.sunrex` on 2026-12-03 (owner's choice; final once on Play). The first build with
  it installs as a new app next to the old `com.runes.sunrex` one: alarms are re-entered, then the old app removed.

## Milestones

**Milestone 1, done and tested on the Vivo**
- Alarms with time, repeat days and label, in Room. Scheduled with setAlarmClock; re-armed after reboot, time change,
  time-zone change and app update.
- Ringing: foreground service, loud built-in sound with volume ramp, vibration, full-screen screen over the lock screen.
  Backup ring 60 s later if ringing never started. "Test alarm in 1 minute" button.
- Settings checks: battery optimisation, notifications, full-screen and exact alarm.
- Event log with Copy log: phone model, background status, why the app last stopped, how late each alarm fired, sound start time.
- Detects force-close (which erases alarms), shows a warning banner and re-arms.
- Quiet "Next alarm" notification (systemExempted foreground service) so phones kill the app less.

**Milestone 2, built, in CI, not yet published as tested**
- Math mission (3 two-digit sums, big keypad; Back can't skip; no Stop button in the notification).
- "Still up?" check 3 min after dismissal; no tap within 60 s means it rings again, mission included.
- Sound per alarm: 3 built-in sounds (beeps, siren, chimes) with preview, or a phone ringtone with fallback. DB v1→v2 migration.
- Brand setup guide (Vivo, Xiaomi, Samsung, Oppo/Realme/OnePlus, Tecno/Infinix/itel, Huawei/Honor) with shortcuts, plus a main-screen banner until done.
- Follows the 12/24-hour setting; shows "Rings in X h Y min" after saving.

**Milestone 3, in progress (Dec 2, 2026): technical hardening**
The owner decided: all technical and reliability work comes before design and new features.
It was sent to Claude Code as three prompts in a row:
1. Signing with a fixed key + versionCode from the run number, CI unit tests, ringing fail-safes, missed-alarm notice.
   (The first prompt also asked for snooze, skip-next-ring and first-run setup. The owner said: if they got built, keep them.)
2. Lint and R8 release build in CI, direct boot (rings after a reboot before unlock), a watchdog comparing with
   AlarmManager.getNextAlarmClock(), call/headphone edge cases, a crash log in the event log.
3. Deep hardening: emulator end-to-end tests (manual or nightly only, to save private-repo Actions minutes), 365-day
   scheduling simulation, time edge cases, overlapping alarms, audio/DND/battery saver, an Android 15/16 compliance audit,
   a CI check that fails if an INTERNET permission appears, manifest/PendingIntent audit, DB backup before migration,
   Auto Backup rules, StrictMode, LeakCanary (debug), baseline profile, accessibility, strings.xml, detekt/ktlint,
   ARCHITECTURE.md, RELIABILITY.md and REPORT.md.

**After that (owner's order):** design pass (real app icon, exact maroon, Sunrex art in the app), then additions:
more missions (shake, typing, photo, QR, mini-maze), a "Share my mission" clip, themes and a one-time unlock, the store page.
Launch gate from the plan: rings every morning on 4 different phones.

## Lessons learned the hard way

- On Vivo, swiping the app away caused a force-stop, which erased alarms. Fix for the owner's phone: Battery →
  Background power consumption → Allow, and lock the app in recent apps.
- Vivo's "default alarm sound" played silence, so the app ships its own built-in sounds.
- Opening the alarm screen directly from the background is blocked on Android 14+ (use a full-screen intent).
- If CI ever signs with a new debug key, an update won't install over the old app; uninstalling wipes alarms.
- A database migration that reached the owner's phone must never be removed (a database can't go backwards).

## Brand

See `docs/BRAND.md` (mascot rules, style modes, the STYLE LOCK prompt, every image prompt, known fixes)
and `docs/brand/` (approved images).
