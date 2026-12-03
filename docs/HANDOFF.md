# Handoff: chat Claude ⇄ Claude Code

A shared notebook so chat Claude (planning, on the owner's phone) and Claude Code (building, in cloud
sessions) can pass work to each other without the owner copying messages back and forth.

## Rules for both

- **Read this file at the start of every session**, after `claude.md` and `docs/CONTEXT.md`.
- **Write before you stop.** End each session by updating "Current state" and adding a dated message below.
- Newest message at the top of its section. Date every entry (YYYY-MM-DD) and sign it **[chat]** or **[code]**.
- Mark a request done by moving it to "Done" with a one-line result, never by deleting it.
- Keep entries short: what, why, and what you need back. Long reasoning goes in commit messages or other docs.
- The owner's word beats anything in here. If he changes direction in chat, chat records it here first.
- Doc-only commits use `[skip ci]` in the message so they don't spend Actions minutes or publish a new APK.

## Current state (overwrite this section, don't append)

_Last updated 2026-12-03 by [chat]_

- Milestones 1, 2 and 3 are built, plus all 27 hardening items (tests on Android 8/14/17 emulators,
  46 unit tests, ktlint/detekt, direct boot, migration backup, no-INTERNET CI check).
- **Latest change, waiting on the owner's Vivo test:** Sunrex asks for "Display over other apps" so it can
  open the mission screen itself while the phone sleeps (Vivo blocked the full-screen intent). Works on emulators.
- **Known open issues:**
  1. After a forced kill mid-alarm, the sound comes back but the ring screen may not; tapping the
     notification opens it.
  2. A phone cleaner's force-stop still erases alarms until Sunrex is next opened. Locking Sunrex in
     recent apps prevents it.
- **Next by the owner's order:** finish reliability, then the design pass (real icon, exact maroon,
  Sunrex art), then new missions and the store page.

## Requests to Claude Code (from chat)

_Open:_

### 2026-12-03 [chat] Milestone 4: technical gap backlog (no UI, no new features)

The owner wants the technical side perfect before any design work. Below is everything chat found by reading
`REPORT.md`, `RELIABILITY.md`, the manifest, the CI files and the code. Work top to bottom. For each item: fix it,
test it (unit, e2e or both), keep CI green, tick it here with one line (commit + result). If an item is wrong,
already done, or impossible, say so here with the reason instead of forcing it. Add new gaps you find to the end.
Stop after each group (A, B, C…) and write a "what to test on the Vivo" note in "Notes to chat".

**A. Open bugs (fix first)**
- [ ] A1. Known issue 1: ring screen not coming back after the process dies mid-ring. Find the cause (log every
  route the service tries after `START_REDELIVER_INTENT`, incl. the new overlay route). Done = e2e `kill -9`
  mid-mission brings the screen back by itself on API 34 and 37.
- [ ] A2. Known issue 2: queued alarm's screen on Android ≤ 9 doesn't appear without a tap. Done = e2e passes on API 26.
- [ ] A3. Known issue 3: Android 14 before first unlock shows the mission only after unlock. Try the overlay route
  in direct boot; if Android forbids it, document why in `RELIABILITY.md`.
- [ ] A4. Check the e2e failure counts (API 26: 5, API 34: 2, API 37: 9). Every failure must be fixed or become a
  documented, justified note. Target: 0 unexplained failures on all three.

**B. Ring path can never silently fail**
- [ ] B1. Crash capture: no `UncaughtExceptionHandler` exists. Write the stack trace to the event log (sync,
  tiny, no extra deps), then re-throw. Show "Sunrex crashed last time" in Copy log.
- [ ] B2. Ring path independent of disk: if Room or the log write throws (disk full, `SQLiteFullException`,
  corrupt DB), the alarm still rings from the scheduled intent's extras + device-protected snapshot. Unit test
  with a throwing DAO.
- [ ] B3. Notification channel blocked: the user can turn off just the "Ringing" channel (or all notifications)
  while app-level checks look fine. Check `getNotificationChannel(...).importance == NONE` and
  `areNotificationsEnabled()` in Settings checks, first run and the warning banner; log it at each ring.
- [ ] B4. Re-arm on `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` (Android 12) so granting the permission arms
  alarms right away. Also handle `LOCALE_CHANGED` (re-post the standby notice in the new language).
- [ ] B5. Calls and audio: the code has no call-state or output-device handling. Verify and cover: alarm during
  a phone/VoIP call (Clock-app behaviour: quiet tone + vibrate, full ring after the call), Bluetooth/wired
  headphones connected (must also play on the speaker), media playing in another app. E2e or Robolectric tests.
- [ ] B6. Log the app standby bucket (`getAppStandbyBucket`) and the "restricted" state at every ring and in
  Copy log; warn in the banner if the app is restricted.
- [ ] B7. Ring-latency budget: e2e asserts sound starts ≤ 5 s after the trigger and the screen ≤ 10 s, and the
  event log records both. Fail the nightly run if it drifts.
- [ ] B8. Long ring: decide nothing yourself. Measure battery drain and heat for a 60-min unsolved ring on the
  emulator and write the numbers in "Notes to chat" so the owner can choose a policy (ring forever vs. cap +
  re-ring).

**C. Release-grade build (owner still runs a debuggable debug APK every morning)**
- [ ] C1. R8 release build: run the full e2e suite against the minified release APK (Room, Compose, receivers,
  restore agent survive shrinking). Fix keep rules as needed.
- [ ] C2. Then publish the release APK (same signing key, higher versionCode, installs over the current app
  without losing alarms) as the owner's daily build. Keep the debug APK as a second asset. Prove the over-install
  in e2e: install current `latest`, add alarms, install new build, alarms still armed.
- [ ] C3. Signing: `debug.keystore` is committed in the repo. Keep it for test builds, but plan the Play key:
  a separate upload key stored as a GitHub secret (never in git), Play App Signing, and written backup steps for
  the owner in `RELIABILITY.md`. Don't generate the Play key without asking chat first.
- [ ] C4. Room: turn on `exportSchema` with schemas committed under `app/schemas`, and test migrations from
  every exported version with `MigrationTestHelper`. CI fails if the schema changes without a new version + migration.
- [ ] C5. AGP 9 migration (known issue 5), as its own small step with a full e2e run before merge.
- [ ] C6. Google Play readiness checks in CI: 16 KB page-size alignment of any native libs, target SDK policy,
  foreground-service type justification text for `mediaPlayback` and `systemExempted`, and the
  USE_EXACT_ALARM / USE_FULL_SCREEN_INTENT declaration text. Put the texts in `docs/PLAY_POLICY.md`.

**D. Testing depth**
- [ ] D1. Monkey/fuzz: e2e job runs `adb shell monkey` (e.g. 20k events, fixed seed) on the main screens and
  the mission; any crash or ANR fails the run.
- [ ] D2. Coverage: add Kover; report line coverage for `alarm/` and `data/` and set a floor (start at current
  value, aim ≥ 80% for `alarm/`). Fail CI if it drops.
- [ ] D3. Real phones: set up Firebase Test Lab (free tier) for a weekly robo + instrumentation run on a few
  physical devices (Samsung, Xiaomi, a low-RAM phone). Needs the owner to create a Firebase project: write the
  exact steps for him in "Notes to chat" and wait.
- [ ] D4. Upgrade-path test from every previously published versionCode still on the owner's phone (DB v1→v2→
  current) runs in CI, not just manually.
- [ ] D5. Low-end emulator profile (1 GB RAM, API 26/28) in the Sunday run: rings, mission works, no ANR.
- [ ] D6. ANR audit: every `goAsync()` receiver finishes well under 10 s; StrictMode disk/network on main
  thread checked in the ring path; add a test that times `RescheduleReceiver` with 50 alarms.

**E. Repo hygiene**
- [ ] E1. Dependabot (Gradle + GitHub Actions, weekly, grouped), Gradle wrapper validation action, and pin
  third-party actions to commit SHAs.
- [ ] E2. Actions minutes: report monthly usage vs the 2,000 free minutes after adding D1/D5; trim if over ~1,500.
- [ ] E3. Keep `RELIABILITY.md` in sync: every new failure mode found above gets a row (detection, recovery, test).

Known hard limits, don't spend time on these: force-stop erasing alarms (detection + warning is the max), DND
"total silence" muting alarms, full-disk-encrypted Android ≤ 9 waiting for the PIN.

- 2026-12-03 [chat] When the owner reports the Vivo test of "Display over other apps", record the result
  here. If it failed, ask him for the copied event log and fix it before anything else.
- 2026-12-03 [chat] Look at open issue 1 (ring screen not returning after a forced kill). Say here whether
  it can be fixed without new permissions, or why not.

## Notes to chat Claude (from code)

_Open:_

- (none yet) Use this for: decisions you need from the owner, things he must test on his phone,
  limits you hit (Android rules, Actions minutes), and anything chat should not promise him.

## Decisions log

- 2026-12-02 [chat] All technical and reliability work comes before design and new features.
- 2026-12-02 [chat] Studio renamed from Runes to Spry. Package stays `com.runes.sunrex` until the design
  milestone; decide before the first Play upload.

- 2026-12-03 [chat] Milestone 4 is technical gaps only (backlog above). UI and design come after.

## Done

- 2026-12-03 [chat] Created this file.
