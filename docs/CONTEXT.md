# Sunrex: project context for any Claude

Read this, `claude.md` and `docs/BRAND.md` before doing anything. Last updated Dec 22, 2026.
Latest status and open requests: the "Current state" section of `docs/HANDOFF.md`. The rest of that file is history.

## The owner and how he works

- Solo builder, Android phone only: no PC, no Android Studio.
- Claude Code writes the code in cloud sessions. Every push to `main` that isn't docs-only builds and publishes
  `sunrex.apk` to the GitHub Release "latest" (the one to install) and `sunrex-play.aab` to "play-bundle" (for Google Play).
- Claude may merge its own PRs once the gates are green (his words, 2026-12-17), and tells him after.
- His own test phone is a Vivo V2453A on Android 16. Other phones: BrowserStack through the connector (Pixel, Samsung,
  OnePlus, one Huawei; no Vivo, Xiaomi or Oppo).
- Images are made in ChatGPT from the prompts in `docs/BRAND.md`.
- Graphify holds notes too. Older Sunrex notes are filed under `ryqeun/shorts-render`; new ones go under `ryqeun/sunrex.`.

## Product

- Android mission alarm clock by the studio **Spry**. Store title "Sunrex: Mission Alarm Clock", tagline "The Alarm That
  Fights Back." Developer name on Google Play: Spry.
- Kotlin, Jetpack Compose, Material 3. applicationId `spry.sunrex` (final once on Play), code package `com.runes.sunrex`,
  minSdk 26, targetSdk 37.
- Why it exists: Alarmy's 1-star reviews complain about alarms not ringing, billing, ads, lag and paywalls. Sunrex wins on
  reliability, no ads, and a one-time unlock later.
- It must look clearly different from RUCKUS (iOS, grumpy-clock mascot) and from Snorlax.

## What the app does today

- Alarms with time (dial or typed), repeat days, label, sound (3 built in or a phone ringtone), snooze per alarm, skip next.
- Rings over the lock screen with a rising volume until three sums are solved. Back doesn't leave the mission. "Still up?"
  checks a few minutes later and rings again without an answer.
- Survives reboot, time and zone changes, app updates, the app being killed mid-ring (solved sums included), a full disk
  and a broken database. Every case is a row in `RELIABILITY.md` with its test.
- Settings: "What lets me ring" checklist, a setup guide per phone brand with shortcuts, a log to copy, Report a problem.
- No internet permission, no ads, no analytics.

## Milestones

| Milestone | State |
|---|---|
| Core alarm, mission, technical hardening | done |
| UI and dino redesign | done (PRs #21 to #27) |
| Store texts, graphics, policy texts | done, in `docs/` and `docs/store/` |
| Launch | waiting for the owner: `docs/RELEASE_CHECKLIST.md`, top to bottom |
| After launch | more missions, "Share my mission", themes, one-time unlock (Play Billing needs network: own decision) |

Launch gate: rings every morning on 4 different phones for a week. Google also wants a closed test with 12 testers for
14 days from new personal accounts.

## Accounts

- Never write his private Gmail anywhere in this repo: the repo is public.
- The Play developer account belongs under the public Spry studio Gmail. Not created yet. Ask him for addresses, don't guess.

## How it is tested

- `bash .github/local-ci.sh setup`, then `bash .github/local-ci.sh`: lint, unit tests, release APK, Play checks, size budget.
- `e2e.yml` drives the release build on emulators (API 26, 34, 37; weekly also 28 with 1 GB RAM and the Android 18 beta).
  The full run gates every app merge.
- `ui-shots.yml` renders every screen in minutes, for UI review.
- A check that fails and then passes is a bug to explain in `docs/FLAKES.md`, never something to re-run until green.

## Lessons learned the hard way

- On Vivo, swiping the app away force-stopped it, which erases alarms. Fix on the phone: Background power consumption →
  allow, and lock the app in recent apps.
- Vivo's "default alarm sound" played silence, so the app ships its own sounds.
- Opening the alarm screen straight from the background is blocked on Android 14+: use a full-screen intent.
- A new signing key means updates won't install, and uninstalling wipes alarms. Never change `app/debug.keystore`.
- A database migration that reached a phone can never be removed.
- After a kill, Android can bring the ring screen back before the ring itself: a screen without a ring must not save anything.
- Library updates change looks quietly (Material moved button borders to another colour): compare UI shots before merging.
- `[skip ci]` in a PR branch lands in the squash message and skips main's CI.

## Brand

`docs/BRAND.md` (mascot rules, STYLE LOCK prompt, image prompts) and `docs/brand/` (approved images). The exact maroon hex is
still the placeholder `#6B1E2E`: the owner picks it.
