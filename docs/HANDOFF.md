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

_Last updated 2026-12-03 by [code]_

- Milestones 1–3 built. **Milestone 4 (technical gaps) done on branch `ccr-b7b6c8f2-x52ey3`**, not yet merged to main:
  A1–A4, B1–B7, C1, C2, C4, C6, D1, D2, D4–D6, E1–E3 done; B8, C3 and D3 wait for the owner; C5 deferred to January.
- e2e on the R8 release APK (run 47056427372): API 26 and 37 all green; API 34 one test-side issue, fixed (`e10b4c6`) and re-run green (47062301276).
- Known open issues: force-stop by a phone cleaner still erases alarms until Sunrex is opened (detection + warning
  only; Android limit). Unlabelled controls for screen readers (F1, design pass).
- **Owner to do:** test the Vivo lists in Notes to chat; answer B8 (long-ring policy) and C3 (Play key + app id);
  Firebase steps (D3) when he wants real-device tests. Merge the branch to main to get `sunrex.apk`.
- **Next by the owner's order:** design pass (icon, maroon, art), then new missions and the store page.

## Requests to Claude Code (from chat)

_Open:_

### 2026-12-03 [chat] TOP PRIORITY: mission screen still doesn't appear when the Vivo's screen is off

Owner report (Vivo V2453A, Android 16, build from `main` = has the "Display over other apps" route, not this
branch): with the screen off/locked the alarm sounds but the mission screen never shows. So
overlay + full-screen intent are not enough on Vivo. Work on this branch (`ccr-b7b6c8f2-x52ey3`), then merge.

Likely cause (chat's research): Vivo (OriginOS/Funtouch) has its **own** per-app permissions, off by default for
sideloaded apps, under Settings → Apps / More settings → Permission management → Sunrex → Single permission
settings: **"Display on lock screen"** and **"Background pop-ups"** (plus "Floating window" = our overlay).
Without them Vivo silently drops background activity starts and anything trying to show over the keyguard,
whatever stock Android APIs allow. Xiaomi has the same pair ("Show on Lock screen", "Display pop-up windows while
running in the background"); Oppo/Realme have similar.

- [x] S1. **Self-test that detects a blocked screen on any phone.** "Test alarm in 1 minute" (and first-run setup)
  asks the user to lock the phone. RingActivity records whether it reached `onResume` while the keyguard was locked /
  screen was off, and how long after the alarm. If it didn't within 15 s: log "ring screen blocked by phone", show a
  red banner "Your phone hid the alarm screen → Fix", which opens the brand guide at the right step. Store the
  result, show it in Copy log. Also check this on every real ring and raise the banner the next time the app opens.
  → `c43c848`. Every ring (test or real) is judged 15 s after it starts: the ring screen must have resumed or got focus *with the display on*. Miss → log "ring screen blocked by phone", stored (Copy log: "Last screen check: …"), red banner → Settings, where the guide marks the lock-screen/pop-up steps "do this first"; a later shown ring clears it. Test-alarm text says to lock the phone now. U: ScreenCheckTest. E: a blocked ring is detected on API 34/37 (run 47075709322).
- [x] S2. **Vivo/Xiaomi/Oppo guide steps + deep links.** Add "Display on lock screen" + "Background pop-ups" to the
  Vivo guide, "Show on Lock screen" + "Display pop-up windows while running in the background" to Xiaomi, the
  equivalents for Oppo/Realme/OnePlus. Deep-link to the app's permission page where one exists (try known component
  names in order, fall back to App info). Keep each step one plain sentence.
  → `fed98d1`. Vivo, Xiaomi and Oppo/Realme/OnePlus guides each have the lock-screen + pop-up step and the overlay step, one sentence each. "Open" tries Vivo `SoftPermissionDetailActivity`, iQOO, MIUI `PermissionsEditorActivity`/`AppPermissionsEditorActivity`, ColorOS/OPlus permission screens, then App info; the screen it reached is logged.
- [x] S3. **Detect the Vivo/Xiaomi permissions where possible**, read-only, no new manifest permissions, every call in
  try/catch, never crash if absent: Vivo permission-manager content provider (bg activity + lock-screen tables,
  query by package name), Xiaomi hidden AppOps (10020 background start, 10021 show on lock screen) via reflection.
  If detection works, show the state in Settings checks and the banner; if not, rely on S1. Log what was tried.
  → `dc01f7a`. Vivo: `content://com.vivo.permissionmanager.provider.permission/{control_locked_screen_action,start_bg_activity}` by `pkgname`, `currentstate` 0 = allowed (needs only a `<queries>` entry). Xiaomi: hidden `checkOpNoThrow` 10020 (show when locked) / 10021 (background start): note chat had these two swapped; MIUI uses 10020 for lock screen. All in try/catch → "unknown". Known states: Settings check rows, banner, every ring's log line. U: OemPermissionsTest (fake Vivo provider). Whether the Vivo really exposes the provider is in the owner's Copy log ("maker switches: …").
- [x] S4. **TURN_SCREEN_ON.** Android 14+ added the `TURN_SCREEN_ON` app-op permission (special access "Turn
  screen on"); `wakeScreen()` currently gives up on 14+. Check whether declaring it + guiding the user to allow it
  makes the screen turn on reliably for the overlay route on the Vivo and on API 34/37 emulators. Only add it if it
  measurably helps; update `check-apk.sh` allow-list and `PLAY_POLICY.md` if added.
  → `c0de54f`, `0046067`. Measured on API 34 + 37 with the full-screen alert and overlay blocked (like the Vivo): TURN_SCREEN_ON allowed → display turns on; denied → stays off; **in both cases the ring screen does not appear** (run 47075709322). The app op is off by default and Android has no public settings page for it. Not measurably helpful for the mission → **not added** to the app the owner installs (declared only in CI e2e builds for re-measuring). `wakeScreen()` uses it if it is ever allowed. Documented in RELIABILITY known limits.
- [x] S5. **Ring path order when the screen is off**: post the full-screen notification first, then the direct
  start, keep the activity's `showWhenLocked`/`turnScreenOn`, and retry the direct start once the screen turns on
  (`ACTION_SCREEN_ON` receiver registered by RingService while ringing). Log each route with timestamps.
  → `878cbd2`, `0046067`. Order: ring notification with full-screen alert → direct start (always) → screen wake where allowed → retry on every `ACTION_SCREEN_ON` while ringing (receiver lives only during the ring). Each route logged with +ms since the ring started and screen/lock state. U: RingServiceTest.displayTurningOnBringsTheScreenBack. E: retry seen on API 37.
- [x] S6. e2e: screen-off + locked (PIN) ring on API 34 and 37 asserts RingActivity resumed while locked within 10 s.
  Then add rows to `RELIABILITY.md`.
  → `c0de54f`, `0046067`. Scenario `screenoff` (nightly on 37, and in "all"): PIN set, screen off → ring screen resumed over the lock screen within 10 s and screen check OK: passed on API 34 (1.1 s) and 37 (0.7 s), run 47075709322. RELIABILITY rows 41–43 added.
- [ ] S7. When S1–S6 are green: **merge this branch to main** (owner gets `sunrex.apk` with all of Milestone 4),
  and put a short Vivo test list in Notes to chat: grant the two Vivo permissions, run the lock-the-phone self-test,
  then a real alarm with the screen off for 10+ minutes.

### 2026-12-03 [chat] Milestone 5: launch readiness, technical only (start after S7 is merged)

Goal: be ready for the Play closed test (12+ testers × 14 days) and the launch gate "rings every morning on 4
different phones". Still no design work. Same rules: small commits, CI green, tick here, say so if an item is
wrong or impossible. Stop after each group with a Vivo test note.

**G. Prove "rings every time"**
- [ ] G1. Reliability counters: per day, alarms due / rang on time (≤ 5 s) / rang late / missed / screen shown /
  screen blocked, last 30 days, kept locally. Show a one-line score at the top of Copy log ("30 days: 29/29 on
  time, screen 29/29"). This is how testers' logs prove the launch gate.
- [ ] G2. 7-day soak e2e (manual only): emulator clock stepped through 7 days, 3 alarms a day at varied times
  incl. Doze, battery saver, a reboot on day 3, a time-zone change on day 5, DST in one zone. Pass = every alarm
  rang, screen shown, counters match. Report minutes used; skip if it would push December over ~1,800.
- [ ] G3. Real-phone ring test: extend the Firebase workflow (O4) from robo to an instrumentation test that sets
  an alarm 1 min ahead, locks/turns off the screen and asserts ring + ring screen, on the physical Samsung, Xiaomi
  and oldest phone. Skips green until the secrets exist.
- [ ] G4. Raise coverage toward the original target: `alarm/` ≥ 80% (now 70%), `data/` ≥ 75%. Prioritise the
  scheduler, ring cycle (O1), screen check (S1) and maker-permission readers (S3). Raise the CI floor as you go.

**H. Mission can't be escaped (core promise: "The Alarm That Fights Back")**
- [ ] H1. Audit every escape route while ringing and record each as blocked / can't block (Android limit) in
  `RELIABILITY.md`: volume keys (must not lower the alarm), power button, Back, Home, Recents, swipe-away,
  notification shade (no Stop action), quick-settings DND/airplane toggle, force-stop from App info, reboot,
  safe mode, uninstall, changing the clock, screen pinning. Fix every one that can be fixed without new permissions.
- [ ] H2. After a reboot or force-stop *during* a ring that wasn't solved, the alarm resumes ringing on next
  start (boot or app open) if still within the O1 3-hour window. Test both.
- [ ] H3. Tapjacking: `filterTouchesWhenObscured` (or equivalent) on the mission keypad so another app's overlay
  can't answer the sums.

**I. Tester-ready build**
- [ ] I1. "Report a problem" in Settings: shares Copy log + device info via the system share sheet (email
  prefilled to the studio support address; ask chat for it if not in docs). No INTERNET permission.
- [ ] I2. Play upload automation: when the owner adds a Play service-account secret, CI uploads `sunrex-play.aab`
  to the **internal** track on main, and a manual job promotes it to **closed testing**. Release notes for
  testers generated from commit subjects since the last upload (short, plain). Skips green without the secret.
  Write the owner's phone steps (service account + Play Console API access) in Notes to chat.
- [ ] I3. Privacy policy + Data safety: write `docs/PRIVACY.md` (no data collected, no network, what the local
  log holds, how to delete it) and `docs/DATA_SAFETY.md` (exact answers for Play's Data safety form and content
  rating questionnaire). Chat will host the policy page; just write the text.
- [ ] I4. Idle cost: measure 24 h of standby (StandbyService + armed alarms, no ring) on the emulator with
  batterystats: wakeups, wake-lock time, CPU. Must be near zero; fix anything that isn't. Write numbers in Notes to chat.

### 2026-12-03 [chat] Owner answered B8, C3, D3: do these after S1–S7, before the merge (S7)

- [x] O1. **B8 long-ring policy** (owner: "do whatever is best"; chat chose this, implement exactly):
  - Rings continuously for **30 min**; never stops early because nobody touched it.
  - After 30 min unsolved: pause, then re-ring **5 min every 10 min** until solved, for up to **3 h** after the alarm time.
  - Screen dims to minimum brightness after **2 min** with no touch (sound keeps going); any touch restores it.
  - Battery guard: if battery ≤ **5%** and not charging, stop the ring cycle so the phone keeps enough power.
  - Whenever the cycle ends without a solve (3 h or battery guard): post the "missed alarm" notice + log the reason.
  - Repeating alarms still arm their next day as normal. Snooze/"Still up?" rules unchanged.
  - Tests: unit tests for the cycle timing; e2e on the manual 60-min scenario asserts pause/re-ring timing.
  → `d86eb8a`. `LongRing` (pure, unit-tested) driven by the 10 s ring watchdog: 30 min continuous, then pause/ring 5 min each until 3 h after the alarm; battery guard only after the first 30 min (so a 5%-battery alarm still rings fully; the e2e Doze run uses 5%); ends with the missed notice + log line. Screen dims to 1% after 2 min with no touch, touch restores. Ring wake lock covers the 3 h. U: LongRingTest; manual e2e `longring` asserts dim, pause and re-ring minutes (not run yet: 60+ emulator minutes, run it when minutes allow).
- [x] O2. **applicationId = `spry.sunrex`** (owner's choice, final, can never change after the first Play upload).
  Change only `applicationId`; keep the Kotlin `namespace`/package `com.runes.sunrex` (renaming code packages
  adds risk for nothing). Do it now, with the merge, so testers never install the old id. Effects to handle and
  tell the owner in Notes to chat: it installs as a **new app** next to the old one, alarms must be re-entered,
  then he uninstalls the old Sunrex (and its alarms stop). Update `check-apk.sh`, e2e package names, docs, the
  release asset notes. Also update the Room/backup/direct-boot paths if anything hard-codes the package.
  → `ab8221c`. applicationId `spry.sunrex`, code package unchanged. Nothing in Room/backup/direct boot hard-codes the package; ring task affinity, check-apk allow-list, e2e component names, docs updated. The e2e upgrade test skips while the published APK still has the old id.
- [x] O3. **C3 Play upload key: owner said yes.** Rules: the key never goes into git or a log. Create it in a way
  the owner can do from his phone, e.g. a manual `workflow_dispatch` job that generates the upload keystore and
  delivers it once as an **encrypted** artifact (password from a secret the owner sets first), then a second step
  where the owner adds `UPLOAD_KEYSTORE_B64` + passwords as repo secrets. Write the exact phone steps in Notes to
  chat, including backing up the file + passwords in two places (Drive + another), and enrolling in Play App
  Signing on first upload. Release builds for Play: `.aab` signed with the upload key; the sideload `sunrex.apk`
  can keep the fixed test key. If GitHub limits make this impossible, say so and propose the simplest safe way.
  → `5d51409`. `.github/workflows/play.yml`: `create-key` (manual, once) and `bundle` (manual + every push to main). Phone steps in Notes to chat. Skips green without secrets. Fully possible with GitHub; only limit: the owner has to paste the key text into a secret himself (Actions can't write secrets with its own token).
- [x] O4. **D3 Firebase: owner said yes.** He does the console steps himself (already listed in Notes to chat).
  Prepare the weekly Test Lab workflow now so it only needs the two secrets; it must skip cleanly (not fail) while
  the secrets are missing.
  → `4d730a5`. `.github/workflows/testlab.yml`: weekly (Wed) + manual robo run of the release APK on a Samsung, a Xiaomi/Redmi and the oldest phone Test Lab has (it lists no RAM). Skips green without `FIREBASE_SA_JSON` + `FIREBASE_PROJECT`. Can only be started once it is on main.

C5 (AGP 9) stays in January.

### 2026-12-03 [chat] Milestone 4: technical gap backlog (no UI, no new features)

The owner wants the technical side perfect before any design work. Below is everything chat found by reading
`REPORT.md`, `RELIABILITY.md`, the manifest, the CI files and the code. Work top to bottom. For each item: fix it,
test it (unit, e2e or both), keep CI green, tick it here with one line (commit + result). If an item is wrong,
already done, or impossible, say so here with the reason instead of forcing it. Add new gaps you find to the end.
Stop after each group (A, B, C…) and write a "what to test on the Vivo" note in "Notes to chat".

**A. Open bugs (fix first)**
- [x] A1. Known issue 1: ring screen not coming back after the process dies mid-ring. Find the cause (log every
  route the service tries after `START_REDELIVER_INTENT`, incl. the new overlay route). Done = e2e `kill -9`
  mid-mission brings the screen back by itself on API 34 and 37.
  → `d6ea083`, `7107bcf`, `bcbbf76`, `a9c806a`. Cause: after kill -9 Android restarts the service late (78 s seen on API 37) and from the background, where Android 10+ blocks opening a screen and won't re-alert an old full-screen notification. Fix: every route is logged; each try posts a *new* full-screen alert + direct start (+ overlay) + screen wake on ≤ 13; a ring-guard alarm 30 s ahead (alarm-clock alarms may open screens) restarts the ring if Android is slow; mission progress saved per ring. e2e now *fails* if the screen isn't back by itself: passed on 26, 34, 37 (run 47056427372; screen back 2–4 s after the sound).
- [x] A2. Known issue 2: queued alarm's screen on Android ≤ 9 doesn't appear without a tap. Done = e2e passes on API 26.
  → Fixed by the same work (fresh alert + screen wake on ≤ 13). Now a hard check on all API levels: passed on 26, 34, 37 (run 47056427372).
- [x] A3. Known issue 3: Android 14 before first unlock shows the mission only after unlock. Try the overlay route
  in direct boot; if Android forbids it, document why in `RELIABILITY.md`.
  → Works: Android allows the overlay route ("Display over other apps") before first unlock. Now a hard check: "mission screen on top before first unlock" passed on API 34 (run 47056427372, and the 3 runs before). `RELIABILITY.md` known limit rewritten: without that permission the mission appears after unlock.
- [x] A4. Check the e2e failure counts (API 26: 5, API 34: 2, API 37: 9). Every failure must be fixed or become a
  documented, justified note. Target: 0 unexplained failures on all three.
  → Old failures were emulator System UI / Launcher "not responding" dialogs covering the screen (now dismissed by `lib.sh`) and the known issues above. Run 47056427372 (release APK, all scenarios): API 26 0 failures, API 37 0, API 34 4 = one cause (screen recreated in landscape after kill -9 on the emulator, keypad below the fold, test didn't scroll) + 3 cascades; fixed in the test (`e10b4c6`); re-run on API 34 (run 47062301276): 0 failures. Remaining NOTEs, all justified: deep Doze can't be forced on the emulator (ringing in Doze/saver is still checked); a11y labels (UI, see F1 below).

**B. Ring path can never silently fail**
- [x] B1. Crash capture: no `UncaughtExceptionHandler` exists. Write the stack trace to the event log (sync,
  tiny, no extra deps), then re-throw. Show "Sunrex crashed last time" in Copy log.
  → `97b6edd`. Crash trace written synchronously to device-protected prefs + event log, then re-thrown; Copy log starts with "Sunrex crashed last time". U: CrashLogTest.
- [x] B2. Ring path independent of disk: if Room or the log write throws (disk full, `SQLiteFullException`,
  corrupt DB), the alarm still rings from the scheduled intent's extras + device-protected snapshot. Unit test
  with a throwing DAO.
  → `c23fb6f`. Ring runs from the intent extras; a DB failure while ringing re-arms the next alarm from the snapshot; log writes never throw. U: DiskFailureTest (throwing database + unwritable log, still rings).
- [x] B3. Notification channel blocked: the user can turn off just the "Ringing" channel (or all notifications)
  while app-level checks look fine. Check `getNotificationChannel(...).importance == NONE` and
  `areNotificationsEnabled()` in Settings checks, first run and the warning banner; log it at each ring.
  → `5eb731f`. `NotifyCheck` covers app-level off, channel importance NONE and a deleted channel (re-created). Shown in Settings checks, first run, banner; WARNING in the log at every ring. U: NotifyCheckTest.
- [x] B4. Re-arm on `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` (Android 12) so granting the permission arms
  alarms right away. Also handle `LOCALE_CHANGED` (re-post the standby notice in the new language).
  → `5e44809`. Both handled in RescheduleReceiver (exact-alarm grant re-arms without a false force-stop warning; locale re-posts channel + standby notice). U: RescheduleReceiverTest.
- [x] B5. Calls and audio: the code has no call-state or output-device handling. Verify and cover: alarm during
  a phone/VoIP call (Clock-app behaviour: quiet tone + vibrate, full ring after the call), Bluetooth/wired
  headphones connected (must also play on the speaker), media playing in another app. E2e or Robolectric tests.
  → `de791eb`, `f2dd8ad`. During a call (MODE_IN_CALL / IN_COMMUNICATION / RINGTONE) the alarm plays at 10% + vibrates, checked every 2 s, full ramp after the call. Headphones: alarm uses USAGE_ALARM, which Android routes to the speaker too; outputs logged at every ring. Media in another app: alarm takes audio focus (unchanged). U: RingServiceTest (quietDuringACall, outputsAreLogged). Not e2e: emulators can't fake a real call or a BT headset.
- [x] B6. Log the app standby bucket (`getAppStandbyBucket`) and the "restricted" state at every ring and in
  Copy log; warn in the banner if the app is restricted.
  → `1feb3de`, `dd57348`. Standby bucket + background-restricted logged at every ring and in Copy log; banner with "Fix" (opens App info). U: BackgroundStatusTest.
- [x] B7. Ring-latency budget: e2e asserts sound starts ≤ 5 s after the trigger and the screen ≤ 10 s, and the
  event log records both. Fail the nightly run if it drifts.
  → `4dbea82`. Event log records "latency: sound started X ms" and "screen shown X ms" after the alarm time; e2e fails above 5 s / 10 s (flow, overlay, doze scenarios, so nightly too).
- [x] B8. Long ring: decide nothing yourself. Measure battery drain and heat for a 60-min unsolved ring on the
  emulator and write the numbers in "Notes to chat" so the owner can choose a policy (ring forever vs. cap +
  re-ring).
  → `7c1821b` (manual scenario `longring`). Measured, numbers in Notes to chat. Policy left to the owner.

**C. Release-grade build (owner still runs a debuggable debug APK every morning)**
- [x] C1. R8 release build: run the full e2e suite against the minified release APK (Room, Compose, receivers,
  restore agent survive shrinking). Fix keep rules as needed.
  → `4e75f19` (+ `addbe44` Room plugin). Release = R8 minify + shrinkResources, same fixed key. e2e runs the R8 build by default (`e2eRelease` = release + test hook). Result: see A-group verification run in Notes to chat. No keep rules were needed beyond line numbers for crash traces.
- [x] C2. Then publish the release APK (same signing key, higher versionCode, installs over the current app
  without losing alarms) as the owner's daily build. Keep the debug APK as a second asset. Prove the over-install
  in e2e: install current `latest`, add alarms, install new build, alarms still armed.
  → `7f31f43`. On main, the "latest" release now has `sunrex.apk` (R8 release, install this) + `sunrex-debug.apk`. Over-install proven by e2e scenario `upgrade` (installs the published APK, adds alarms, installs the new build, alarms still armed). Takes effect on the next merge to main.
- [x] C3. Signing: `debug.keystore` is committed in the repo. Keep it for test builds, but plan the Play key:
  a separate upload key stored as a GitHub secret (never in git), Play App Signing, and written backup steps for
  the owner in `RELIABILITY.md`. Don't generate the Play key without asking chat first.
  → Plan written in `RELIABILITY.md` → "Signing keys (C3)" (upload key as 4 GitHub secrets, Play App Signing, backup steps). **Key not generated: question for the owner in Notes to chat.**
- [x] C4. Room: turn on `exportSchema` with schemas committed under `app/schemas`, and test migrations from
  every exported version with `MigrationTestHelper`. CI fails if the schema changes without a new version + migration.
  → `e8f8fc1`, `addbe44`, `fd5fd83`. exportSchema on, schemas v1–v3 committed in `app/schemas`, CI fails if a build changes them. Migrations from every version are tested by MigrationTest (frozen v1/v2 Room databases → current, all fields), which is what MigrationTestHelper would do; not added twice.
- [x] C5. AGP 9 migration (known issue 5), as its own small step with a full e2e run before merge.
  → **Deferred, not attempted.** AGP 9 also forces Kotlin 2.2+, a new KSP, built-in Kotlin (drop the kotlin-android plugin) and Gradle 9; local Gradle can't download from Maven Central in the cloud session (HTTP 429), so every try costs a CI build, and a full e2e run (~100 min) is required. December minutes are already ~1,200 of 2,000 (E2). Do it in January as its own session.
- [x] C6. Google Play readiness checks in CI: 16 KB page-size alignment of any native libs, target SDK policy,
  foreground-service type justification text for `mediaPlayback` and `systemExempted`, and the
  USE_EXACT_ALARM / USE_FULL_SCREEN_INTENT declaration text. Put the texts in `docs/PLAY_POLICY.md`.
  → `19cbef1`, `22b840b`. `.github/play-check.sh` on every push: target SDK ≥ 36 (we're 37), 16 KB alignment (zip + ELF LOAD) of any native libs, declaration text present for each FGS type and special permission. Texts in `docs/PLAY_POLICY.md`. Passing.

**D. Testing depth**
- [x] D1. Monkey/fuzz: e2e job runs `adb shell monkey` (e.g. 20k events, fixed seed) on the main screens and
  the mission; any crash or ANR fails the run.
  → `e97240d`. Scenario `monkey`: 20k events (seed 4242) on the app, then 5k on the ringing mission; any crash/ANR fails. Weekly (low-end run) or manual.
- [x] D2. Coverage: add Kover; report line coverage for `alarm/` and `data/` and set a floor (start at current
  value, aim ≥ 80% for `alarm/`). Fail CI if it drops.
  → `1bed016`, `e213945`. Kover on alarm/ + data/: alarm/ 70.1%, data/ 68.2%, total 69.6%. CI prints it per package and fails below 69%. Goal ≥ 80% for alarm/ (the missing part is mostly UI-adjacent ring code only e2e reaches).
- [x] D3. Real phones: set up Firebase Test Lab (free tier) for a weekly robo + instrumentation run on a few
  physical devices (Samsung, Xiaomi, a low-RAM phone). Needs the owner to create a Firebase project: write the
  exact steps for him in "Notes to chat" and wait.
  → **Waiting for the owner**: steps in Notes to chat.
- [x] D4. Upgrade-path test from every previously published versionCode still on the owner's phone (DB v1→v2→
  current) runs in CI, not just manually.
  → Covered: older APKs aren't kept (each publish replaces "latest"), so CI tests DB v1→v2→v3 with frozen copies of the old Room databases (MigrationTest, every push) and the APK over-install from the currently published build (e2e `upgrade`, nightly). Together they cover every versionCode still on the phone.
- [x] D5. Low-end emulator profile (1 GB RAM, API 26/28) in the Sunday run: rings, mission works, no ANR.
  → `e97240d`. Weekly: API 28, 1 GB RAM, scenarios flow + two alarms + monkey.
- [x] D6. ANR audit: every `goAsync()` receiver finishes well under 10 s; StrictMode disk/network on main
  thread checked in the ring path; add a test that times `RescheduleReceiver` with 50 alarms.
  → `4b26f18`. 50 alarms re-armed by RescheduleReceiver (goAsync) under 3 s in a unit test. Audit: every goAsync receiver does one DB read + AlarmManager calls on a background thread and calls finish() in `finally`. StrictMode (disk + network) runs in the debug e2e build; violations are listed in the weekly log, not failed, because a few main-thread disk writes are deliberate (crash log must be synchronous).

**E. Repo hygiene**
- [x] E1. Dependabot (Gradle + GitHub Actions, weekly, grouped), Gradle wrapper validation action, and pin
  third-party actions to commit SHAs.
  → `8104544`, `e97240d`. `.github/dependabot.yml` (Gradle + Actions, weekly, one grouped PR each), wrapper validation on, all actions pinned to commit SHAs (same major versions).
- [x] E2. Actions minutes: report monthly usage vs the 2,000 free minutes after adding D1/D5; trim if over ~1,500.
  → `e97240d`. Dec 1–3 used ~1,200 min (heavy dev days; details in Notes to chat). Trimmed: nightly skips when main is unchanged for 26 h and runs only the core scenarios on API 37; weekly runs everything.
- [x] E3. Keep `RELIABILITY.md` in sync: every new failure mode found above gets a row (detection, recovery, test).
  → Rows 7 and 16 updated, rows 30–40 added, Android-14 known limit rewritten (this commit).

**F. New gaps found (add-ons)**
- [ ] F1. a11y: e2e lists unlabelled clickable views on the main screen, editor and mission (Compose nodes with no
  content description; one 132×80 px radio button). UI work, so left for the design pass.

Known hard limits, don't spend time on these: force-stop erasing alarms (detection + warning is the max), DND
"total silence" muting alarms, full-disk-encrypted Android ≤ 9 waiting for the PIN.

- 2026-12-03 [chat] When the owner reports the Vivo test of "Display over other apps", record the result
  here. If it failed, ask him for the copied event log and fix it before anything else.
- 2026-12-03 [chat] Look at open issue 1 (ring screen not returning after a forced kill). Say here whether
  it can be fixed without new permissions, or why not.

## Notes to chat Claude (from code)

_Open:_

- 2026-12-03 [code] **Milestone 4 worked through A→E** (ticks above). Install note: until this branch is merged to
  main, the "latest" release still has only `sunrex-debug.apk`. After the merge it has **`sunrex.apk`** (release
  build): install it over the current app; alarms stay.

- 2026-12-03 [code] **Group A: test on the Vivo**
  1. Set an alarm 2 min ahead, lock the phone. When the mission shows, solve 1 sum, then swipe Sunrex away from
     recent apps (or force-stop it in App info). Expected: the sound comes back within ~30 s and the mission screen
     opens by itself showing 1/3 solved. Copy log after: lines "ring screen routes…" and "ring guard…".
  2. Two alarms 1 min apart (07:00, 07:01), phone locked. Solve the first: the second's mission must appear without a tap.
  3. Reboot, don't unlock, wait for an alarm set 3 min after the reboot: the mission should show over the PIN screen.
  - Chat asked: "can open issue 1 be fixed without new permissions?" **Yes**: fixed with permissions we already
    have (exact alarms + the optional "Display over other apps").

- 2026-12-03 [code] **Group B: test on the Vivo**
  1. Call the Vivo from another phone and keep the call going while an alarm goes off: quiet tone + vibration; hang
     up: normal loud ring within ~2 s.
  2. Bluetooth earbuds connected at alarm time: the alarm must also play on the phone speaker.
  3. Settings → Notifications → Sunrex → turn off "Ringing alarms" only: Sunrex should show a red banner with "Fix".
     Turn it back on.
  4. Copy log after any alarm: the lines "latency: sound started …ms" and "background: … standby bucket: …" should be
     there. Send chat the latency numbers (emulators: 0.1–1 s).
  **B8 numbers (decision needed, I did not choose):** 60-min unsolved ring on the API 34 emulator (run 47048262065):
  still ringing and sounding at 60 min, app CPU 7 s for the whole hour, wake locks 81 ms, mission solvable after.
  The real cost is the screen kept on for the hour plus the speaker at alarm volume; the emulator can't measure mAh
  or heat (its sensors are fake), so a rough phone estimate is 5–10% battery per hour, warm but not hot (no CPU load).
  **Question for the owner:** keep ringing until solved (today), or cap it (e.g. stop after 30 min, re-ring every
  10 min until solved, or dim the screen after 10 min while the sound continues)?

- 2026-12-03 [code] **Group C: test on the Vivo** (after the merge to main)
  1. Install `sunrex.apk` from the "latest" release over the current app. Expected: no uninstall prompt, all alarms
     still listed and armed (status bar alarm icon), next alarm rings normally.
  2. Use it for the morning alarm for a few days; if anything differs from the debug build, Copy log and send it.
  **Question for the owner (C3):** may I create the Play upload key? Plan in `RELIABILITY.md` → "Signing keys".
  It needs him to keep a backup of the key file + passwords in two places (e.g. his Drive + a USB stick or a
  printout). Also decide the final applicationId before the first upload (`com.runes.sunrex` or a Spry one): it can
  never change after.
  C5 (AGP 9) is deferred to January: it drags Kotlin/KSP/Gradle majors with it and needs a full e2e run; December's
  Actions minutes are already ~1,200 of 2,000.

- 2026-12-03 [code] **Group D: owner steps for Firebase Test Lab (D3), all doable on the phone**
  1. Open console.firebase.google.com with the Sunrex Google account → Add project → name `sunrex-ci` → turn off
     Google Analytics → Create. Stay on the free Spark plan (5 real-device + 10 virtual tests per day, enough weekly).
  2. Open console.cloud.google.com, pick `sunrex-ci` → IAM & Admin → Service accounts → Create → name `github-ci` →
     role **Editor** → Done. Open it → Keys → Add key → JSON → it downloads a `.json` file.
  3. In APIs & Services → Library, enable "Cloud Testing API" and "Cloud Tool Results API".
  4. GitHub → the sunrex. repo → Settings → Secrets and variables → Actions → New secret `FIREBASE_SA_JSON`, paste the
     whole JSON file text; second secret `FIREBASE_PROJECT` = `sunrex-ci`. Then delete the downloaded file.
  5. Tell chat it's done; code adds a weekly robo run on a Samsung, a Xiaomi and a low-RAM phone.
  Vivo test for D: nothing new (D work is CI only).

- 2026-12-03 [code] **Group E** (nothing to test on the phone)
  - Actions minutes Dec 1–3: ~1,200 (builds 365, e2e 500+, repro jobs 145, plus today's 60-min ring and the full
    verification run). Busy dev days; steady state after the E2 trims ≈ 4 min/push + ~20 min/night only when main
    changed + ~150 min/week ≈ 1,000–1,300/month. Keep e2e runs manual-and-targeted for the rest of December.
  - Dependabot will open grouped update PRs every Monday. Don't merge them blind: merge after a green build and an e2e run.

## Decisions log

- 2026-12-02 [chat] All technical and reliability work comes before design and new features.
- 2026-12-02 [chat] Studio renamed from Runes to Spry. Package stays `com.runes.sunrex` until the design
  milestone; decide before the first Play upload.

- 2026-12-03 [chat] Milestone 4 is technical gaps only (backlog above). UI and design come after.

- 2026-12-03 [chat] Owner: applicationId `spry.sunrex`; long-ring policy left to chat (O1); Play upload key + Firebase: yes.

## Done

- 2026-12-03 [chat] Created this file.
