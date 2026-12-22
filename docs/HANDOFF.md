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
- **Don't wait idle on CI** (owner wants speed, with no loss): while iterating, dispatch e2e with only the scenarios
  your change touches and keep working on the next item; the **full** e2e (all scenarios, all APIs) still runs once
  before every merge to main, unchanged.

## Current state (overwrite this section, don't append)

> **2026-12-22 [chat]:** everything still left on Sunrex is in `docs/HANDOFF-opus.md` (Part A = code does it, Part B = owner only). Start there.

_Last updated 2026-12-19 by [code] (UI audit pass, PR #27)_

- **2026-12-19 UI audit pass (owner sent ChatGPT's "Sunrex Complete UI/UX Audit", treated as proposals, PR #27):**
  Home: empty card has a full-width "Add alarm" button (FAB's editor; FAB kept, only it has the "Add alarm"
  description), Test is a text button until an alarm exists; all banners stay but as rows of one card, ordered by
  `byUrgency` (display only; PermissionState order unchanged), button beside/under by real width (`Fit.kt`
  SideOrBelow; ems converted to px first because of non-linear font scaling); the hero's live region only for poke
  lines (the countdown no longer re-reads the card). Editor: dial drawn at 80% on screens < 640dp tall (M3 `TimeInput`
  was tried: +~25 KB, over budget), picker font capped at 130% and shrunk on phones narrower than it, day cells 48dp (row bleeds into the
  margins; 4+3 rows below 336dp), label under Repeat, "Next ring:" now names the time (AM/PM in words). Settings:
  guide = one card per step with its shortcut, test step last; failing check = status, optional, why, fix; log
  buttons outlined in a FitRow. Mission: progress line always shown, a state line under the answer (type / check /
  wrong / right; only wrong/right are live), ✓ disabled until typed, reactions end at the next key.
  First full e2e (50455588665) on API 37: monkey crashed the release app ("LayoutNode should be attached to an
  owner", during a SubcomposeLayout placement) and the a11y reader found no clickable Submit. Both came with focus
  changes: a really disabled ✓ (drops focus while focused) and the Test button switching composable when the first
  alarm is saved. Now ✓ only looks dim (still enabled, no-op when empty) and Test is one Button in every state:
  monkey green on 34/37 release + debug (50457294483), then the full e2e again.
  Merged as 609b12e (APK 2,021,760 bytes). Real phones, published APK: Galaxy S24 (Android 14) empty card ->
  Add alarm -> editor with days + label on screen one -> save -> Android's notification ask -> setup step cards ->
  test ring 08:14 (heads-up while unlocked, opened from "Mission's not done") -> wrong answer kept 1/3 -> 3 sums ->
  home; Settings checklist right. Pixel 9 (Android 17): home card and editor right.
  Checked, unchanged: dino poke already labelled; outline (3.9:1 on cards) is not used for text on MaroonLight
  cards (off alarms sit on MaroonDeep, 6.0:1); bottom padding 120dp clears both FAB sizes.

- **2026-12-18 lifecycle seed 4610442 (main run 50338328419):** a zone change woke the dead app mid-ring; the ring was
  too late to resume, so the alarm waiting in line was saved to resume next, then a force-stop erased that resume. At
  the next app start it was over 3 h late and dropped with no missed notice. Now a ring saved from the line (flag
  `handed_over`) that can't resume gets its notice once. Regression case + `UnsolvedRingLineTest`.

- **2026-12-18 UI polish (owner: "fix the UI/UX now, with the skills"):** bolder type scale (`SunrexType`, `BigTime` with
  small AM/PM, capped at 130% font), home hero card with the test button inside, one-row permission cards, alarm cards
  with day dots, full-screen alarm editor (Save top right, "Next ring" line, sections), Settings as one "What lets me
  ring" checklist with the log hidden by default, clearer mission (pips, bordered answer). Light status bar icons on
  maroon. APK kept under budget by dropping FlowRow and LinearProgressIndicator (2,020,680 bytes).
- **2026-12-18 fast UI shots (PR #23):** `ui-shots.yml` + `ScreenshotsTest` render every main screen on the JVM at normal,
  200% font and a 320dp phone in ~2.5 min (vs ~18 min emulator walk). Shots are in the artifact and as
  `SHOTB64 name base64` lines in the job log (artifact downloads are blocked for chat). Review aid only: full e2e and a
  real-phone check still gate every merge.

- **2026-12-18 LITE (owner: "less permissions, users get into the actual stuff soon"):** manifest unchanged (already
  minimal). No setup wall at launch; saving or testing an alarm asks for notifications with Android's dialog, then the
  flow only for what this phone needs; overlay + battery are optional on stock phones (`strictPhone()`); both maker
  switches share one page. Details and before/after counts: RELIABILITY.md "Lighter setup". e2e `perms` rewritten for it.

- **2026-12-18 PR #20:** overnight lifecycle seed 4358822 (clock jump + queued catch-up + zone change with the
  database failing + app death) lost an alarm's next ring; `scheduleNextLocked` now keeps a still-future armed time.
- **2026-12-18 dino redesign (D6):** 16 moods cut from the sheets (`docs/brand/tools/cut_all.py`, see BRAND.md "Art in
  the app"); home card with Sunrex (countdown, yawn at night, morning won + streak, setup sweat, force-close panic,
  poke for a line); visible ⋮ menu on each alarm; mission reactions; Settings header. Release APK 2,002,952 bytes
  (budget 2,031,402: only ~28 KB left). Full emulator e2e green on the branch. BrowserStack CI secrets are still unset.
  Merged as PR #21 (main 042090e). Real Galaxy S24 (Android 14, published APK): onboarding, home card, add alarm,
  test ring (roar, wrong-answer glare, running on the last sum), solve back to home, Settings header all right.
- **CI lesson:** a `[skip ci]` commit inside a PR branch lands in the squash message and skips main's CI. Keep doc
  commits in PR branches without it (or dispatch android/safety/play on main by hand, as done for 042090e).
- **Next ideas:** more missions (shake, memory, typing) with a Room migration that defaults to maths; day dots on cards.

- **Main = PRs #14 A3, #15 CI secret scope + pinned pip, #16 lost snooze, #17 e2e backup fix, #18 empty-list text**
  (merged on the owner's "merge everything").
- **Full sharded e2e on `e9f733e` (run 50108305122): all green** after one re-run of an emulator download error
  (`two dnd rearm`@37). Build, play bundle and safety green; "latest" APK republished. PR #18's own full e2e
  50116591071: 24/25 green first try, `upgrade`@34 "app not ready after 20 s" (FLAKES row 18 class) green on re-run.
- **A3 on a real phone (BrowserStack, Galaxy S24):** alarm rang from the background, 3/3 sums stopped it, then the
  alarm list opened. Same session showed the add button covering the end of the empty-list line (also Huawei): #18.
- **PR #19 (e2e only, merged):** `open_app` starts the app again when the launcher stays in front; the upgrade list check needs
  the list on screen; the resume scenario prints the event log when its app-start line is missing. Full e2e 50157803201 green.
- **Real phones so far:** S24, Pixel 9, OnePlus 13R, S20, Huawei Nova 11 SE, Galaxy M32 (Android 11, 720p: rang on time locked). Not reachable: reboot, Doze, Xiaomi,
  Vivo, Oppo.
- **Local CI:** `bash .github/local-ci.sh setup`, then `bash .github/local-ci.sh`. Robolectric tests must pin `@Config(sdk = ...)`.
- **Untested:** reboot and Doze on a real phone; Xiaomi, Vivo, Oppo; CI real-phone jobs (secrets missing); VIVO-TEST
  steps 9–11; standby service on a real phone (issue #7). API 38: beta 1 emulator only.
- **Owner to do:** Drive upload key copy; Play App Signing; privacy URL and support email; Play Console under the Spry
  Gmail; 7 old branches; `PLAY_SA_JSON` secret; VIVO-TEST 9–11; issue #7 A/B; first AAB upload by hand; closed test
  (12 testers, 14 days).

## Requests to Claude Code (from chat)

_Open:_

- 2026-12-12 [code] **CORE long run L1–L11 (reliability hardening), merged to main (`ea8a447`).**
  - **L1 lifecycle property test:** `RingLifecyclePropertyTest` + `RingWorld`: 20 000 seeded sequences per CI run
    (8 `lifecycle` shards × 2 500, seeds from the run number). Real bugs fixed: RELIABILITY rows 61–72 (`0771016`,
    `da6e996`) and 76 (seed 3895462: a ring that started, then waited in line behind a newer time of the same alarm
    after a zone change and a process death, was reported missed; the ring log now keeps the last 8 starts, `34055c8`).
    Each has a shrunk regression test in `RingLifecycleRegressionTest`. One CI finding (seed 3854351) was a checker
    false positive: the checker now tracks the snooze count of each open wake-up on its own (stricter).
  - **L2 upgrade path:** e2e `oldapk` in `all` (`b1aaf8a`): 38dd6f8 APK with an alarm, a snooze and a pending "Still
    up?", upgraded to the tip; plus the v2→v3 migration with the process killed during the upgrade. **Real bug found
    (RELIABILITY 77, `ea8a447`):** a migration killed midway left a hot rollback journal, and the pre-open version check
    opened the file read-only, which can never roll it back: every later database open failed (alarms kept ringing
    from the snapshot, but nothing could be read or saved). Now opened read-write; unit test reproduces SQLITE_READONLY_ROLLBACK without the fix.
  - **L3 mutation (CORE-43):** real kills only (count-before/after, outcome checks). New tests this session for
    PermissionState (SDK edges), RingLog, UnsolvedRing, the long-ring cycle (its old checks read the whole event log,
    so a line from an earlier test passed them) and every arrival path of RingService settling the next time. Scoring
    made stricter and clearer (`d66a362`): only KILLED counts (timeouts no longer do); pitest's timeout is 30 s so
    polling tests report their real failure; the summary gives the raw score and an "app code" score that leaves out
    only compiler-generated mutants (Kotlin null checks, coroutine resume checks, coroutine block results), each
    counted. Result: 85.6 % app code on `d66a362` (run 48968704397); after one more round of tests (`250da75`: ring
    details, broadcast finish, scheduler boundaries) **90.2 % app code (935/1037), raw 83.3 %** (run 48978445026).
    Weakest left: RingService 84.1 %, RescheduleReceiver 68.2 % (its survivors are compiler-generated suspend
    plumbing), RingGuard 83.3 %. Per-class table in that run's summary.
  - **L4 Baseline/Startup profile (CORE-39):** `984f640`, recorded by e2e `profilegen` (run 48933780891). e2e `perf`
    (A B B A, run 48936192717): API 37 main p50/p95 721/1081 ms → 689/798; API 34 811/1100 → 635/685. Kept.
  - **L5 fault injection:** RELIABILITY 75 (wrong-type prefs value stopped the re-arm → `TolerantPrefs`), e2e `faults`
    gained "full disk" (34 and 37 green: 48933776432, 48937053377); damaged device-protected snapshot and prefs: U
    `FaultInjectionTest`; audio focus denied at ring start: U `RingServiceEffectsTest.deniedFocusStillRings`, `check-apk.sh` keeps the
    built-in sounds after R8. Crash handler stacked once per Robolectric Application (`3f9039a`, FLAKES row).
  - **L6 DND total silence:** logged at arming, existing banner + Settings check, read-only. e2e `dnd` on 34/37.
  - **L7 accessibility:** keypad keys speak their digit (`5d596ee`); the e2e reader follows TalkBack's rule (`97c3fb0`).
    e2e `a11y` green on 34/37 (48937051516): 3 sums solved by accessibility actions only.
  - **L8 real phones:** `testlab.yml`: ring + comeback + hardening instrumentation on the newest Pixel, Samsung and
    Xiaomi/OPPO/vivo/realme/OnePlus phone Test Lab lists, + robo on the oldest = 4 runs (free quota 5/day). Without the
    secrets: green with "skipped: no secret". Secrets: `FIREBASE_SA_JSON` (service account JSON), `FIREBASE_PROJECT`
    (project id). Console steps: the 2026-12-03 "Group D" note below (steps 1–4).
  - **L9 Dependabot:** #5 merged after full e2e 18/18 (48861809422, `11e053a`). #6 needs compileSdk 37.1: commented, open.
  - **L10 Android 18:** API 38 beta 1 (16 KB pages) image exists: weekly shard `memlimit resume flow`, green in
    48933778835 (the limiter killed the ringing process; the ring came back). RELIABILITY/COVERAGE row 60 updated.
  - **L11:** D1-2 (API 37 `resume`) green in every full run this session; FLAKES: 2 new rows + 2 infra rows (Maven 429:
    the warm-up now fails loudly, mutation jobs run after the lifecycle shards with longer back-off).
  - **Owner to do:** (1) add `FIREBASE_SA_JSON` + `FIREBASE_PROJECT` (Group D steps 1–4) to switch real phones on;
    (2) VIVO-TEST steps 9–11 on the Vivo; (3) decide on #6 when compileSdk 37.1 is out (nothing to do now).

### 2026-12-05 [chat] DAY 1: escape decisions answered → merge, then finish the CORE leftovers

Owner read the overnight notes and said "do whatever is best". Chat's answers to the 01:37 `escape` questions (each
replacement must check what really happens, so coverage stays the same or gets stricter):
- **(a) YES.** Drop "volume put back logged" after Home + volume keys. In its place: press the volume keys outside the
  ring screen and check the **alarm stream level is unchanged** (and still ringing), plus keep the added check that
  lowers the alarm stream itself and sees it put back (34 by shell, 26/37 via the e2e hook).
- **(b) YES.** Drop "Recents → mission back by itself". In its place: in the overview the ring **keeps sounding**
  (RingService started, alarm stream level held), and leaving the overview brings the mission back; keep "another
  app → mission back".
- **(c) YES.** Parse only the pending section of `dumpsys alarm` for "force-stop erased the alarms", and fix the e2e
  `armed()` helper the same way (it has the same weakness). If the stricter `armed()` turns any other check red, that
  is the helper telling the truth: find the cause, never loosen it.

**Then, in this order (same rules as overnight 2: CORE only, gates only stricter, local CI before every push):**
1. **D1-1 Merge:** apply (a)–(c), full sharded e2e (all, 26/34/37) on that exact commit, green → merge `claude/perms`
   into main (publishes "latest"). Update VIVO-TEST.md if anything the owner tests by hand changed.
2. **D1-2 API 37 `resume`** (05:37 note): if it recurs, use the "saved before reboot" line to tell test timing from an
   app boot-path bug; fix the real cause. A green re-run is not a fix.
3. **D1-3 CORE-43 rest:** convert every `contains` check on the shared `EventLog` to count-before/after (the
   `UnsolvedRingTest` pattern), explain or kill `UnsolvedRing` line 54, then push toward 90 % with real kills only.
4. **D1-4 CORE-38 rest, then CORE-39** (Baseline/Startup Profile; startup must not change behaviour, measured on CI).
5. **D1-5 CORE-33 open parts** where the emulator can do it (DND on 26 via an e2e-only hook, audio focus held by
   music, DB locked); anything that truly can't be injected: COVERAGE row says "real phone only" with the reason.
Write a [code] note when you stop, as before. Owner list stays only what no Claude can do.

### 2026-12-05 [chat] OVERNIGHT 2 (01:37 → ~11:00 Dhaka): CORE-31…44, most of the remaining technical work

Owner is asleep until ~11:00 and wants **most of the technical side done tonight, with no drop in quality**. Five
scheduled sessions start at 01:37, 03:37, 05:37, 07:37, 09:37 (Dhaka), each fresh, all on branch `claude/perms`.
CORE only (no new UI text, no new features, no new permissions; SKIN/MOVES/SHELF paused). Same quality bar as
always: every app change gets a unit test + an e2e check, `bash .github/local-ci.sh` before every push, full sharded
e2e (all APIs) green before anything goes to main. **Quality gates may only get stricter, never looser**: never
delete, skip, weaken or `note`-ify a failing check to get green; never raise a timeout or budget to pass. If an item
can't be done right, leave it open with the reason instead of a half version.

**Coordination (several sessions, one branch):**
- Start: `git pull`, read the "Night log" below and `gh run list -R ryqeun/sunrex. -L 20`. Don't start a run that
  duplicates one still in progress; work on another item while it runs.
- **Claim before work:** add `- HH:MM [code] claimed CORE-xx` to the Night log, commit `[skip ci]`, push. If the push
  is rejected, pull and pick again. Skip items claimed in the last 2 h that aren't ticked (another session has them);
  older claims with no commits since are abandoned: take them over and say so.
- Small commits, push after each green step, so the next session can continue.
- Stop starting new items ~25 min before the next session's start (and by 10:45 for the last one); finish/push what
  you have, tick, write the log line.

**Night log** (newest first; one line per claim/finish/handover):
- 10:30 [code] session 09:37 stops (last of the night). **CORE-43** further, still open: `ca98bf5`, `73d2b5d`, `63f0f95` (tests only, +18 unit tests = 163), local CI green each. CI pitest **47477254458**: 87.1 %, TIMED_OUT 12 (real kills 332/395, was ~307 locally at start). Found why some survivors were fake: log checks that `contains` a line passed on lines left from earlier pitest runs (EventLog is process-wide). No merge (escape decisions). Nothing of mine still running. Free for the next night: 33 (rest), 38 (rest), 39, 43 (rest), API 37 resume.
- 09:42 [code] claimed CORE-43 rest (session 09:37; last touched 05:58, taking over). Full e2e **47470993782** on `bd5f532`: 16/19 shards green, only the 3 escape shards red, exactly the known escape checks (26: volume + force-stop; 34: volume + Recents; 37: all 3). No new red from the stricter `ringing()`.
- 09:05 [code] session 07:37 stops. Ticked **CORE-35** + **CORE-36**: e2e `fuzz backup` on `ac00adc` **47469732441 green on 26/34/37** (38/40/40 PASS). Found + fixed a test-helper hole: `ringing()` matched a never-started RingService record (FLAKES). Full sharded e2e on `1897d2e` **47467548664**: escape's known 3 red, 34 fuzz shard red on the second app running twice (fixed `ac00adc`), 26 fuzz shard hung on `am start -W` (fixed `ac00adc`, run cancelled); 14 other shards green. **A new full e2e on the tip is needed before any merge** (ringing() changed for every scenario). **Dispatched at handover: full sharded e2e (all, 26/34/37) on `bd5f532` = 47470993782**: next session reads it (expect only escape's 3 known checks red). Free: 33 (rest), 38 (rest), 39, 43 (rest), API 37 resume red (Notes 05:37).
- 08:12 [code] claimed CORE-36's open part (second test APK; last touched 04:42, taking over). CORE-35 e2e `backup` dispatched on `b662f23`: **47465332387**.
- 07:40 [code] claimed CORE-35 (session 07:37). Nothing running at start; escape decisions still unanswered (no merge).
- 07:14 [code] session 05:37: chaos 37 replays 0 FAIL on all 3 seeds → **CORE-41 ticked**. Nothing of mine still running.
- 07:10 [code] session 05:37 stops. Ticked **CORE-34** (restrict 47452734688 green 26/34/37). **CORE-38** APK size done, rest open. **CORE-41**: soak green on all 3 (47448794433), chaos 34 ×3 0 FAIL; chaos 37 ×3 red only in disk-fill rounds = test bug fixed `0ae7c3d`, replays **47454797075 / 47454805244 / 47454812923 still running**: read, tick 41 if green. **CORE-43** 87.3 %, open. Full e2e on `0ae7c3d` 47454849094: escape's 3 + **new API 37 resume red** (Notes; diag `314ca0c`). Free: 35, 39, 38 (rest), 43 (rest), 36 (second APK), 33 (rest).
- 05:58 [code] claimed CORE-38 + CORE-43 (session 05:37). CORE-41 dispatched 05:42 on `7fb04d0`: soak 26/34/37 **47448794433**; chaos 34 seeds 1339819056 **47448797263**, 2000666480 **47448804887**, 974566425 **47448813127**; chaos 37 seeds 1314575797 **47448820333**, 1089398935 **47448827994**, 432875396 **47448835336**. CORE-34 e2e `restrict` + upgrade fix: **47450066681**. CORE-38 APK budget `9f3660f`.
- 05:45 [code] claimed CORE-41 + CORE-34 (session 05:37). Full e2e 47440259366 (`98b1d39`): escape's 3 known checks red as expected, **plus a new red: API 34 upgrade "published app armed the alarm"** (Save tapped, editor stayed open: test-driver issue, fixing in the test now, FLAKES row).
- 04:42 [code] session 03:37 stops. Full sharded e2e (all, 26/34/37) on `98b1d39` dispatched: **47440259366** (expect only escape's 3 known checks red). Ticked **CORE-37, 40, 42**. **CORE-33**: API 26 crash mid-ring fixed (`b2187d9`, faults 47436662700: crash case green on 26/34/37; 34 0 FAIL), rest of 33 open (list in its line). **CORE-36** e2e `fuzz` green on all APIs (47437211111), open: second test APK. Escape's 3 checks still wait for chat (no merge). Free: 34, 35, 38, 39, 41, 43.
- 04:22 [code] claimed CORE-40 (session 03:37). CORE-33 crash fix `b2187d9`, faults e2e 47436662700 running; CORE-36 fuzz e2e 47437211111 running.
- 04:05 [code] claimed CORE-36 (session 03:37). CORE-37 workflow green (47433752960), tick at session end.
- 03:42 [code] claimed CORE-33 (taken over as handed: API 26 crash mid-ring first) + CORE-37 (session 03:37).
- 02:50 [code] session 01:37 stops. **CORE-32** audit done (`docs/COVERAGE.md`), new e2e `escape` (in `all`) red on 3 checks that need a chat/owner decision (Notes) → **full e2e can't be green until then: don't merge around it**. **CORE-33 open, free to take** (not finished): 2 app bugs fixed (`764a83c`), e2e `faults` written; **next: API 26 crash mid-ring went silent for 59 min** (Notes, run 47417565479). Full e2e minus escape on `764a83c`: 47416102417 green (26 = 129, 34/37 = 141 PASS).
- 02:03 [code] CORE-31 + CORE-28 ticked: fresh chaos seed 1796412614 (47407908782) 0 FAIL. CORE-22…30 session ends.
- 01:47 [code] claimed CORE-33 (session 01:37). CORE-32: `6db26a2` (COVERAGE.md + e2e `escape`), e2e 47411826771 running.
- 01:40 [code] claimed CORE-32 (session 01:37); also watching chaos 47407908782 for CORE-28/31.
- 01:04 [code] CORE-31 done except CORE-28's chaos proof (replays green; fresh seed 47407908782 running); main = `99d9d4b`. Next session: check those runs, tick 28 + 31, then CORE-32.
- 00:24 [code] claimed CORE-31 (the CORE-22…30 session, still running: full sharded e2e 47397407577 on `bf1cced`, then main). Ticks + note follow.
- 00:20 [chat] overnight 2 scheduled.

**Items, top-down (skip what's ticked):**
- [x] CORE-31. **Finish CORE-22…30** first: anything still unticked above (22 landing on main after 22b's full
  sharded e2e is green and matches the old PASS counts; 30's two Dependabot merges; tick 23–29 with commits + runs).
  → CORE-22…30 all ticked above (CORE-28's last proof: fresh seed run 47407908782, 0 FAIL); main = `99d9d4b` after full sharded e2e 47400934552.
- [ ] CORE-32. **Gap audit → `docs/COVERAGE.md`.** One row per `RELIABILITY.md` row and per open/old backlog item
  (Milestones 4–6 groups A–I, G2, I4, F1 still shown open above: tick them if done, with evidence): which automated
  check proves it (unit test class, e2e scenario + check name, instr test, realphones step) or "real phone only →
  VIVO-TEST step N / realphones.yml step". Every row the emulator **can** prove but nothing proves yet becomes a
  sub-item here; do them in this batch, most ring-critical first.
  → `6db26a2`, `9adee0f` (G2, I4 ticked; F1 stays open: UI text): `docs/COVERAGE.md` (every RELIABILITY row, escape route, open item; gaps handed to CORE-33…36/38). **CORE-32a** = e2e `escape` (Back, volume keys, Home, Recents, another app, clock +3 h mid-ring, force-stop with alarms armed) in `all` + nightly. Runs 47411826771, 47417560802: it found 2 app bugs (fixed in CORE-33, `764a83c`: API 26 now 0 app-side FAILs) and **3 checks that fail for test-spec reasons, left exactly as written** (Notes): open until chat/owner decides.
- [ ] CORE-33. **Fault injection** (`faults` e2e scenario + unit tests): during or just before a ring: the chosen
  sound file deleted / unreadable, the notification channel deleted or set to silent by the user, alarm volume 0,
  DND (priority only / total silence), audio focus held by another app (call, music), Bluetooth/wired output routing
  (emulator: the audio-route equivalents), Room DB file corrupted or locked, prefs file corrupted, a thrown exception
  in the mission screen, the ring activity's process killed while the service lives. Each: still rings audibly with
  the documented fallback, mission solvable, event log explains it. Fix any red in the app with tests.
  → `fc07eaa`, `764a83c`, `11f4db6`: e2e `faults` (manual, solo shard): ringtone gone/unreadable, volume at minimum, DND priority/total silence, incoming call, ring channel deleted, injected main-thread crash, prefs garbled, DB overwritten. App fixes from it + `escape`: re-arms one at a time (missed alarm was reported/counted twice), force-stop detection via `getNextAlarmClock` (Android 8 keeps PendingIntents), unit tests in `MissedAlarmTest`. Run 47417565479: **API 34 0 FAIL**, API 26 6 FAIL, 37 2 FAIL (Notes). ~~API 26 crash mid-ring~~ **fixed** `b2187d9` (session 03:37): the crash dialog froze the process (diag run 47432019937); mid-ring the handler now re-arms the unsolved ring (~1.5 s) and ends the process: faults run 47436662700 API 26 crash case 10/10 PASS (mission back in 8 s, progress kept; prefs case green again), 37 the same; `CrashLogTest` 3 new tests. **Still open:** DND not settable on API 26 (idea: e2e-only hook + `enabled_notification_policy_access_packages`), volume not injectable on 37 (row 50), audio focus held by music, output routing, DB locked.
- [x] CORE-34. **Standby and restrictions:** `am set-standby-bucket` rare/restricted, background-restricted
  (`appops RUN_ANY_IN_BACKGROUND ignore`), exact-alarm permission revoked while armed (API 33+: re-arm path + banner),
  battery saver "extreme" where available. Rings or reports exactly as RELIABILITY says. Add to e2e `all` if ≤ 5 min.
  → `68ed728`, `6a19de0`, `0ae7c3d` (session 05:37): e2e `restrict`: bucket rare + restricted, background-restricted (rings, logged at ring time, banner shown and gone once lifted), SCHEDULE_EXACT_ALARM op denied while armed (still armed, new alarms arm, rings). **47452734688 green on 26/34/37** (6/30/30 PASS). Finding: on API 31+ Android keeps Sunrex at working set (20) when asked for rare/restricted (exact-alarm apps), so that guarantee is the check there; API 26 has no buckets, 28–30 no emulator. ~8 min, so **not in `all`**: nightly (37) + weekly (26, 34). Battery saver "extreme" and an OEM refusing the ring service: real phone only (COVERAGE rows 3/11/36).
- [x] CORE-35. **Backup / restore and device transfer:** `bmgr` backup → wipe → restore (and the D2D rules on API
  31+): alarms come back **armed** without opening the app, or the documented behaviour; nothing sensitive in backup.
  Room migration chain test from every published schema version to now, with data.
  → `b662f23`, `1fd17e4` (session 07:37): e2e `backup` (in `all` + nightly, ~2.5 min): `bmgr backupnow` on the local transport, the backup holds only `_manifest` + `db/sunrex.db` (+ its journal), cloud rules and on API 31+ the D2D rules (`is_device_transfer=true`); `adb uninstall` (new phone), `adb install` restores at install: both alarms armed with the app **never opened** (`restored from backup: alarms re-armed`), it rings at 13:00, mission solved, labels kept. **47469732441 green on 26/34/37.** Unit: `MigrationTest` checks every published DB version (1–3) has an exported schema + test DB (a new version without one fails) and a v1 backup restored over the open DB is migrated (all fields) and armed. Real Google cloud backup / real phone transfer: real phone only (COVERAGE row 26). Seen in the log, not a bug: the quiet "next alarm" notification can't start from the restore agent (Android 12+ background FGS rule); it starts with the ring or the next app open.
- [x] CORE-36. **Exported surface fuzz:** the exported receiver and launcher get garbage/oversized/missing extras and
  intents from `am` and from a second test APK: no crash, no alarm change. E2e hooks verified absent from the
  release APK (assert in `check-apk.sh`).
  → `834b705`, `92b58d8`: e2e `fuzz` (in `all` + nightly, ~2 min): 6 garbage/private-action/wrong-typed/30 KB intents at `RescheduleReceiver` + 4 at the launcher from `am`: no crash/ANR, each logged as ignored, launcher only re-arms the same schedule, the armed alarm still rings. **47437211111 green on 26/34/37 (11/11 each).** `check-apk.sh` fails on E2eHooks in a shipped APK (verified red on the e2eRelease APK). **Open:** the second test APK (another app's uid; also the overlay/tapjacking APK for RELIABILITY 47).
  → second app done (session 07:37, `abc5cad`, `1897d2e`, `ac00adc`): `.github/e2e/otherapp` (own uid, no permissions, built in e2e.yml with aapt2/javac/d8, no Gradle: Sunrex stays one module) sends alien Serializable extras to the receiver and launcher, spoofs BOOT/TIME/PACKAGE_REPLACED (Android refuses all 3), and tries the non-exported RingService/RingActivity (refused) and AlarmReceiver (not delivered): no crash, 4 logged as ignored, schedule unchanged, Sunrex not ringing, the alarm still rings. **47469732441 green on 26/34/37.** It also exposed `ringing()` reading a never-started RingService record as ringing (fixed: needs started). Still open elsewhere: the tapjacking overlay APK (RELIABILITY 47, COVERAGE row 47): the second app could host it later.
- [x] CORE-37. **Public-repo safety in CI:** gitleaks (full history once, then every push; fail on a finding, the
  owner rotates anything real: list it in Notes), OSV-Scanner on Gradle + pip deps (fail on high/critical with a fix
  available, otherwise note), and SHA-pinned actions check stays green.
  → `8852688`…`a595eb8` (session 03:37): `.github/workflows/safety.yml` on every push + PR: gitleaks 8.30.1 over every branch's full history (301 commits, **no leaks**: nothing for the owner to rotate), OSV-Scanner 2.7.1 over the release runtime classpath (94 pkgs) + CI pip deps (30): HIGH/CRITICAL with a fix fails (`.github/osv_gate.py` + 7 pytest tests). First catch: pip 25.1.1 HIGH PYSEC-2026-196 in the scan venv → upgraded. Binaries SHA-256 pinned. `checks.sh` now fails on any action not pinned to a commit SHA. Green: 47433752960.
- [ ] CORE-38. **Regression gates so quality can't slide:** release APK size budget (fail if > baseline + 5 %),
  cold-start median from e2e (fail if > baseline + 20 %), ring latency p95 from the e2e/soak counters, PSS while
  ringing. Baselines measured tonight on main, stored in `docs/BUDGETS.md`, checked in CI. Only ratchet down.
  → **APK size done** `9f3660f` (session 05:37): baseline 1,934,669 bytes (main's `sunrex.apk`), `.github/budget.sh` fails over +5 % and refuses a baseline raised above main's; safety.yml `repro` (every push; CI 1,930,569 bytes, 47450391804), android.yml release builds, local CI; pytest `test_budget.py`. **Open:** cold start, ring latency p95, PSS. For whoever takes it: e2e cold start is a median of 3 and moved 893 → 1129 ms on API 34 between two runs of near-identical code (47400934552 vs 47440259366), so a +20 % gate on it would flake: needs ≥ 10 samples, ideally main's APK and this build on the same emulator.
- [ ] CORE-39. **Startup speed without behaviour change:** a Baseline Profile (+ Startup Profile) for app start and
  the ring path, generated on the emulator in CI (Macrobenchmark module, `BaselineProfileRule`), shipped in the
  release APK. Measure cold start before/after (median of ≥ 10) and ring-screen time-to-display; keep it only if it
  is faster and every e2e stays green.
- [x] CORE-40. **Reproducible release:** build the release APK twice from clean (different paths/times) and compare;
  fix non-determinism; archive the R8 `mapping.txt` with every published release (asset) so Play crash stacks can
  be decoded.
  → `b079ced`, `6a7a1f0`: two clean builds differed only in the APK signing block (AGP's encrypted dependency list, random key) → `dependenciesInfo.includeInApk = false` (the bundle keeps it for Play). `.github/repro.sh` + safety.yml `repro` job on every push: **byte-identical** (local ecfab19d…, CI 47439163216). `mapping.txt` attached to "latest" (`sunrex-mapping.txt`) and "play-bundle" (`sunrex-play-mapping.txt`) + artifacts: first appears with the next main build.
- [x] CORE-41. **Long tests on every API, in parallel (no longer than one):** soak (G2) on 26, 34, 37 and chaos with
  3 fresh seeds on 34 and 37, all dispatched at once. Every red is either an app bug (fix + test) or a test bug
  (fix the test, never loosen it). Record seeds + counters.
  → session 05:37, all dispatched 05:42 on `7fb04d0`: **soak 47448794433 green on 26/34/37** (each: 21 due, 21 on time, 0 late, 0 missed, 21 screens, 0 blocked). **Chaos 34** seeds 1339819056 (47448797263), 2000666480 (47448804887), 974566425 (47448813127): **0 FAIL** (64 PASS each). **Chaos 37** seeds 1314575797 (47448820333), 1089398935 (47448827994), 432875396 (47448835336): red only in the /data-fill rounds: test bug (empty uiautomator dump with the disk full; the mission was on screen), fixed `0ae7c3d`; replays **47454797075 / 47454805244 / 47454812923: 0 FAIL** (57 PASS each, disk-fill rounds read via /dev/tty). Also from full run 47454849094: API 37 `resume` "rings again after reboot" red once (diag `314ca0c`; diag run 47456951013 green, cause still open): see Notes.
- [x] CORE-42. **Flake ledger:** for every e2e check that failed tonight and passed on re-run, a row in
  `docs/FLAKES.md` (check, API, seed/run, cause). Fix the cause of each; a flaky check is a bug, never auto-retried
  to green.
  → `docs/FLAKES.md` (session 03:37): 7 rows (CORE-22b's four hidden dependencies, chaos landscape, faults prefs knock-on, fuzz spec), each with its fixing commit; none fixed by re-running. Later sessions: add rows there.
- [ ] CORE-43. **Mutation ≥ 90 %** on the ring/scheduling classes (and add `AlarmScheduler` instance methods,
  `BootReceiver`/re-arm logic, `PermissionState` to the pitest set); survivors left must be shown equivalent in Notes.
  → session 05:37 (`6a19de0`, `65ad428`): set widened to all of `AlarmScheduler`, `RescheduleReceiver`, `PermissionState` (395 mutants): 85.6 % → **87.3 %** (345/395) with `SchedulerTimesTest` (snooze/test/wake-check/wake-ring times, backups, cancel, log lines). **Open:** 30 survived + 19 no coverage, mostly `rearmFromSnapshot`, `scheduleNextLocked` conditions, `applyPendingDisables`, `alarmClockGone`, `RescheduleReceiver.onReceive` (no coverage under pitest). Caution: 110–175 mutants end TIMED_OUT (pitest counts them killed) and the number moves between runs: check they are real kills, not slow Robolectric minions, before calling 90 % reached.
  → session 09:37 (`ca98bf5`, `73d2b5d`, `63f0f95`, tests only): `SchedulerSnapshotTest` (13: locked re-arm carries label/sound/snooze/time, keeps the boot stamp, skips bad/past entries, says 0/1/2; locked next ring at midnight resets snoozes; pending disables skip junk/missing ids; Android's next alarm clock vs ours incl. the 5 s slack; locked `rescheduleAll` uses the snapshot, not the DB; pending test alarm only while future; switched-off alarm disarmed; snooze +1 use; every alarm clock has a show intent), `SchedulerRefusedTest` + `VolumeRefusedTest` (custom Robolectric shadows: SecurityException from `setAlarmClock` / `setStreamVolume` is logged, nothing recorded, no crash), `RescheduleReceiverTest` (+2: locale re-creates the ring channel and arms nothing; alarms lost across an update or exact-alarm grant are no force-close, across TIME_SET they are). **CI 47477254458: 344/395 = 87.1 %, TIMED_OUT 12** (so 332 real kills; the earlier 87.3 % had 110–175 timeouts). **Measurement hole found + fixed where it bit:** `EventLog` is process-wide and pitest re-runs a test many times in one JVM, so `log.contains(line)` passed on a line from an earlier run (`UnsolvedRingTest` now counts before/after: its division + log-lambda mutants are now killed); other test classes with `contains` checks may hide more. **Not killed (51), by kind:** ~25 Kotlin-generated and equivalent (`Intrinsics.checkNotNull*` removed on values never null; `ResultKt.throwOnFailure` in coroutine state machines; Unit-returning functions returning null); 2 proven equivalent by hand (`LongRing.phase` `(s−30 min) % 10 min` → `+`: same since 60 min % 10 = 0; `VolumeGuard.hold` `level < 0` → `<= 0`: level 0 returns false either way); `LongRing.origin` boundary: the `< ON_TIME_MS` edge is killed by hand under JUnit (pitest's survivor is the `alarmAt <= now` edge, equivalent: gives `now` either way); 2 millisecond-equality edges on `System.currentTimeMillis()` (`rearmFromSnapshot` `at <= now`, `alarmClockGone` slack) not testable without a clock seam in the app; ~12 data/UI getters with NO_COVERAGE (`PermissionState`, `Sounds`, `MathMission.Problem.text`); RescheduleReceiver's ignored-action / exception / `finish()` paths (Robolectric can't deliver an unmatched action; e2e `fuzz` proves the ignored path); `UnsolvedRing.resume` line 54 (2: `Snooze.putInto` on the resumed ring) **unexplained**: `cutOffRingResumesWithItsDetails` asserts the snooze, yet pitest says it survives: look next. Not 90 %: open.
- [ ] CORE-44. **Final for the morning:** merge to main only when the full sharded e2e on the exact commit is green
  (publishes "latest"); Current state rewritten; one [code] note for chat: done / still running (run IDs) / failed
  and why / VIVO-TEST.md updated if the ring path changed / owner list = only what no Claude can do.

### 2026-12-04 [chat] CORE-22…30: make every manual step plug-and-play (~2–3 h, in this order)

Owner read the CORE-14…21 notes. He'll add the secrets, do the Vivo test and decide the two UI questions **later**.
Goal of this batch: when he adds the secrets and taps **one** button, everything runs and the results land in the repo
with no more work from him or chat. Same rules: CORE only, no new permissions, no secrets in commits, local CI before
every push, every app change gets a unit test + an e2e check. At ~3 h stop, tick what's done, leave the rest open.

**Branch check by chat (18:00 UTC):** all seven old branches are ancestors of main or patch-identical to it, including
`ccr-cbd1dcb2-cfbr56` (it's merged now; the "113 unmerged" note is stale) and `ccr-d4f62ec0-14psw9` (its one commit
`4345d3f` = main's `693253e`, same diff). Chat's delete was refused too, so the **owner deletes all seven** in the
GitHub Branches page. Don't flag `ccr-cbd1dcb2-cfbr56` as "keep" any more.

- [x] CORE-22. **Land `claude/perms` on main** (fast-forward; it's main + CORE-15…21). Lean build publishes "latest".
  Main must hold `browserstack.yml` before the owner can dispatch it.
  → main fast-forwarded to `99d9d4b` (full sharded e2e 47400934552 green on that exact code); lean build publishes "latest", `play.yml` attaches `sunrex-play.aab` to the "play-bundle" release.
- [x] CORE-22b. **Prove the e2e speed-up lost nothing** (owner: "too slow, but no degrade in anything"). Chat split
  e2e into parallel shards (`.github/e2e/shard.py`, wired in `e2e.yml`, self-test in `checks.sh`): each API's
  scenarios go to ~10-min shards, one fresh emulator each, all at once (full run ~12 min instead of ~45; weekly = 19
  jobs, under the 20-job limit). Run one full e2e on main and compare per API with unsplit run 47347772278 + tz run
  47348471590: **same checks, same PASS count, 0 FAIL** (26: 96, 34/37: 108 + tz's 47). Any check that only passed
  because an earlier scenario set state up is a hidden test dependency: fix the scenario's own setup, don't merge
  shards back. If a shard flakes on emulator start, add one retry of the emulator step only. `split=false` gives the
  old single-emulator run for debugging. Write the before/after wall times in Notes.
  → `ebc6645`, `bf1cced`, `99d9d4b`. Runs 47387647058 (first full sharded run: 34/37 = 140 PASS each, check for check the same as 47347772278 + 47348471590; 26 = the 96 old checks + tz, new on 26), 47390958165, 47393604268, 47397407577, **47400934552 (final, 0 FAIL: 26 = 129, 34 = 141, 37 = 141 PASS; +1 per API is the new 'PERMS: alarm list on screen' check)**. Wall time ~40 min unsplit → 16.5 min sharded. tz has **32** checks per API, not 47. Three hidden dependencies found and fixed in the scenario's own setup (Notes).
- [x] CORE-23. **Secrets doctor** (`secrets-check.yml`, manual, also called as the first job of CORE-24). For each group
  print a summary table: missing / present-but-invalid / OK, **spending zero test minutes**:
  BrowserStack `GET /app-automate/plan.json` (print minutes/parallels left; that's the trial-guard baseline);
  Firebase: auth with `FIREBASE_SA_JSON`, `gcloud firebase test android models list`, print the physical Pixel/Samsung
  models + newest API each has; Play (I2): `edits.insert` then `edits.delete` for `spry.sunrex` (proves access, publishes
  nothing; a "package not found" means the app was never uploaded by hand yet: say so plainly). Never echo a secret.
  → `36efba3` (`secrets-check.yml` + `.github/secrets_doctor.py`, 9 pytest). Run on main: run 47404250226 green: all three groups 'missing', skipped green.
- [x] CORE-24. **One button for every real-phone check** (`realphones.yml`, manual): secrets doctor → Test Lab physical
  (`RealPhoneRingTest` + `RealPhoneHardeningTest`, Pixel on 17 + Samsung) → BrowserStack Vivo screen-off ring →
  Appium force-stop mid-ring on the Vivo → Samsung, then Xiaomi **only if plan.json says minutes are left** (budget
  ≈3 min/phone + 2 min margin). Each step skips green when its secret is missing; `BROWSERSTACK LIMIT HIT` stops the
  BrowserStack steps only. Last job writes `docs/REALPHONE.md` (date, sha, device, Android, pass/fail, video link,
  minutes left) and a dated **[ci]** note in HANDOFF "Notes to chat", committed by `GITHUB_TOKEN` with `[skip ci]`.
  Then chat just reads the repo.
  → `22396a2` (`realphones.yml`, `sequence.sh`, `realphone_rows.py`, `testlab_results.py`, `realphone_report.py`). Dry run on main: run 47404244576 green.
- [x] CORE-25. **Rehearse the real-phone scripts offline** so the first real run can't waste trial minutes on a script
  bug: pytest for `espresso.py` / `forcestop.py` against a local fake BrowserStack HTTP server (upload, build start,
  poll states incl. timeout/error, pass/fail parse, `vivo:newest` pick from a saved device-list JSON, **every**
  trial-guard phrase → exit 3 and no further request) and a fake Test Lab result XML for the summary parser. Add
  `actionlint` + `shellcheck` on `.github/` to local CI. Also a dry-run input (`dry_run=true`) on `realphones.yml` that
  runs everything against the fake server in CI.
  → `c23b757`, `5896648`, `ac4103c`: fake BrowserStack (REST + Appium hub), 67 pytest, actionlint + shellcheck + shard self-test in `local-ci.sh ci` (and `all`); `dry_run=true` in CI (CORE-24).
- [x] CORE-26. **Play upload ready to fire (I2).** `play.yml`: default `validate_only=true` (insert edit → upload
  release AAB to `internal` → `edits.validate` → delete edit), `false` commits to internal. versionCode from run
  number (never goes down), release notes from a file. Skips green without the service account. Write in Notes the
  one thing Play needs by hand: the **first** AAB must be uploaded in Play Console by the owner (API can't create the app).
  Ship that first AAB as a release asset so he only downloads + uploads it.
  → `ab10836` (`play.yml` validate_only default true, `play_upload.py` internal/promote/next-code, `docs/RELEASE_NOTES.txt`, 8 pytest with a fake Play). First upload by hand: Notes.
- [x] CORE-27. **Locked private space isn't a force-close.** On start, tell the two apart (e.g. `ApplicationExitInfo`
  reason `USER_STOPPED`/`USER_REQUESTED` with the profile having been in quiet mode, or `UserManager.isQuietModeEnabled`
  history) and don't raise the Vivo "force-closed" banner for a locked space; the missed-alarm notice stays.
  Log line `exit: space locked`. **No new UI text** (SKIN is paused): if no existing string fits, show nothing extra.
  Unit test + `user2` e2e re-run on API 37 → no force-closed banner, missed notice shown.
  → `458ed9a`, `b5fd4ac`, `72618e8`: `SpaceLock` (exit reason USER_STOPPED, or a profile with no exit record since arming) → no force-closed flag/banner, log `exit: space locked`, missed notice stays. SpaceLockTest (5) in build 47391470617; e2e `user2` API 37 run 47390736077 green.
- [x] CORE-28. **Landscape solver** (e2e only): reset rotation before solving or make the scroll-and-type helper
  type-then-verify. Re-run chaos with seed `1796392820` → 0 FAIL, then two fresh seeds → 0 FAIL.
  → `a595745` (type-then-verify), `f70f373` (solver diagnostics), `f889534` (chaos solves in portrait, like the main scenario). Seed 261236751 run 47391106066: 0 FAIL. On `99d9d4b`: seed 1796392820 run 47400968497 **0 FAIL** (9 alarms, 64 PASS), seed 527049984 run 47400974163 **0 FAIL** (9 alarms, 64 PASS). Fresh seed 1796412614 run 47407908782 **0 FAIL** (8 alarms, 57 PASS).
- [x] CORE-29. **Mutation ≥ 85 %**: inject `now` into `UnsolvedRing.resume` (Clock param, default system) and a stub
  audio manager for VolumeGuard's equal-level case; kill the 1-ms edge mutants. Pure refactor + tests; one full e2e
  because ring code changed.
  → `300fc67`: `UnsolvedRing.resume(now)`, ms-edge tests, VolumeGuard equal/zero levels, `mutation.sh` in CI (`android.yml mutation=true`). Run 47391470617: **86.4 %** (95/110) killed.
- [x] CORE-30. **Dependabot:** branches `dependabot/github_actions/actions-dc5ed02c9f` (upload-artifact 4.6.2 → 7.0.2,
  major: check artifact names/merging and every `download-artifact` still find them) and
  `dependabot/gradle/gradle-deps-74f9751757` (Gradle 9.9.3, Robolectric 4.18.1, uiautomator 2.4.1): local CI + CI, merge
  if green, otherwise note why. Then one consolidated **`docs/VIVO-TEST.md`**: the owner's whole hand test as a single
  checklist (steps 0–8 from the Notes, expected result per step, what to send chat), so he follows one page.
  → `4989731` (upload-artifact 7.0.2), `b85052e` (Gradle 9.9.3, Robolectric 4.18.1, uiautomator 2.4.1): build 47391574925 + e2e flow/instr 47391580115 green, every artifact name/download checked. `90e7280` docs/VIVO-TEST.md.

**Before you stop:** ticks with commits + run IDs, overwrite Current state, a [code] note whose "Owner must do" list
is **only** things no Claude can do (secrets, branch deletes, Vivo test, first Play upload, the two UI decisions).

### 2026-12-04 [chat] CORE-14…21: land everything, then prove the gaps (~2–3 h, do in this order)

Owner read your PERMS/CORE-10…13 notes and wants the next batch, **technical only** (CORE; PERMS stays open for
fixes only; SKIN/MOVES/SHELF paused). Start from `claude/perms`. Same rules: no new permissions, no secrets in commits,
`bash .github/local-ci.sh` before every push, every app change gets a unit test + an e2e check. Work top-down; at
~3 h stop wherever you are, tick what's done and leave the rest open. If one item blocks >30 min, note why and move on.

- [x] CORE-14. **Land it all on main.** Merge `claude/core-night` → `core-agp9` → `claude/perms` → `main` (no-ff,
  in that order; you already proved each green). Cherry-pick the Dependabot actions bump `4345d3f`. One `full=true`
  build on main (publishes "latest" with `spry.sunrex`) + one full e2e on main. Then: confirm the e2e `upgrade` scenario
  **un-skips** now that the published APK has the new id, and passes. Delete branches that are fully merged
  (`ccr-*`, `claude/overnight-run-core-sgb91k`, `core-agp9`, `claude/core-night`, the dependabot branch); list them in Notes.
  Add to the Vivo test list: the old `com.runes.sunrex` app is a different app now; uninstall it first (alarms don't carry over).
  → **Done except the branch deletes.** Main = `693253e`: no-ff merges `6f50341` (core-night), `f3b0c44` (core-agp9), `14d169e` (perms) + bump `693253e` (cherry-pick of `4345d3f`). Push build 47346981788 green published **latest = `spry.sunrex`** from `693253e`; `full=true` 47347760388 green; full e2e on main 47347772278 **0 FAIL** (26: 96, 34: 108, 37: 108 PASS). **`upgrade` un-skipped and passes on all three** (published APK installs, alarm still armed after the upgrade with no app open, still listed). Branch deletes **refused by this session's safety check**: owner deletes them (list in Notes). `claude/perms` = main + CORE-15…21.
- [x] CORE-15. **Real-phone shell checks from inside the test.** Rows 49–51 and the "needs adb" checks don't need an
  adb host: instrumentation has shell rights through `UiAutomation.executeShellCommand`. Add `RealPhoneHardeningTest`
  (androidTest): `cmd audio set-enable-hardening enable` → ring from the boot-resume path and the background path →
  assert the player isn't muted (`dumpsys audio`) and sound plays; same with `throw`; on API 37+ also
  `am memory-limiter manual <pid> 1` on the ring process and assert the ring guard brings it back. Skip cleanly (assume)
  below API 37 or when the command is missing, and log which. Ship it in the `sunrex-browserstack-<sha>` artifact.
  Also add an instrumentation run of `RealPhoneRingTest` + this test to `testlab.yml` on **physical** devices (newest
  Pixel on Android 17 if Test Lab lists one, plus one Samsung), skipped green without the Firebase secrets.
  → `bd93212`: `RealPhoneHardeningTest` (androidTest): `cmd audio set-enable-hardening enable|throw`, then a ring via the background path (alarm-clock alarm, screen off) and via the boot-resume path (`UnsolvedRing.resume`), each: rang, a started USAGE_ALARM player of Sunrex's uid in `dumpsys audio`, not muted, no hardening line naming Sunrex; plus the limiter status + PSS while ringing. Skips (assumption, reason in logcat tag `SunrexRealPhone`) below API 37, without the shell command, or with the limiter disabled. **The limiter kill itself can't be watched from inside** (the test runs in the ring process): e2e `memlimit` (adb) or a real phone with adb. In the `sunrex-browserstack-<sha>` artifact (same androidTest APK). `testlab.yml`: extra instrumentation step on the newest Pixel + newest Samsung (Android 17 when Test Lab lists it), both classes, skipped green without secrets. e2e `instr` (manual) runs both on the emulator: 47347462733 green (34: 3 skipped as < 37; 37: hardening skipped, no shell command; limiter skipped, "disabled"; ring test passed).
- [x] CORE-16. **BrowserStack from CI, not the connector.** `browserstack.yml` (manual dispatch only): inputs
  `devices` (default one Vivo, newest Android), `tests` (default `RealPhoneRingTest#ringsWithTheScreenOff`). Uses
  secrets `BROWSERSTACK_USERNAME` / `BROWSERSTACK_ACCESS_KEY` (owner adds them; skip green without), uploads the two
  APKs via the REST API, starts the Espresso build, polls, prints pass/fail + session video links in the summary.
  **Trial guard:** if any response mentions minutes/trial/quota/plan limit, fail with `BROWSERSTACK LIMIT HIT` and
  start nothing more. Separately, an Appium script (`.github/browserstack/forcestop.py`, same workflow, input
  `appium=true`) for **force-stop mid-ring** (`terminateApp` while ringing → relaunch → ring resumes or the
  force-closed banner shows). Write in RELIABILITY that reboot mid-ring can't be done on BrowserStack (owner/App Live).
  → `2fa1204`: `browserstack.yml` (manual) + `.github/browserstack/espresso.py` (REST upload of both APKs, Espresso build, polls, summary with pass/fail per test + session video links; devices `brand:newest` resolved from the device list, default `vivo:newest`; tests default `RealPhoneRingTest#ringsWithTheScreenOff`) + `forcestop.py` (Appium 2.19.0, `appium=true`: test alarm → lock → mission shows → `terminateApp` (force-stop) → reopen → ring back or force-closed banner). **Trial guard:** any error body mentioning minute/trial/quota/plan limit/exceeded → `BROWSERSTACK LIMIT HIT` in the summary, marker file, exit 3, the Appium step then starts nothing. Skips green without `BROWSERSTACK_USERNAME`/`BROWSERSTACK_ACCESS_KEY`. **Not run** (no secrets; dispatch only works once the workflow is on main). RELIABILITY row 46: reboot mid-ring can't be done on BrowserStack.
- [x] CORE-17. **Time zones and DST on the emulator** (G2 legs still untested: shell `date` prints UTC). Set the zone
  for real (`cmd alarm set-timezone` / `service call alarm` / `setprop persist.sys.timezone` + the broadcast, whichever
  works per API) and add e2e scenario `tz` (API 34 + 37): US spring-forward with an alarm in the missing hour
  (02:30 → rings once at the first valid minute, document the rule), fall-back with an alarm in the repeated hour
  (01:30 → rings **once**), travel: change zone while armed (Dhaka → London → Kathmandu +5:45 → Lord Howe 30-min DST)
  → next ring is the new local time, and a zone change **while ringing** (ring goes on, 3 h cycle unaffected). Then
  turn the G2 soak's tz/DST legs back on.
  → `7f6cdcd` (+ `366eaa5`): `tz` scenario (in `all`): **API 34 + 37 green, 47348471590** (47 PASS each): NY 02:30 in the gap armed for and rang at 03:30 EDT, nothing across the gap, once; daily 01:30 rang at the first (EDT), next = tomorrow 01:30 EST, the repeated 01:30 stayed quiet; Dhaka → London → Kathmandu (+5:45) → Lord Howe (+10:30): next ring followed local 07:00 each time, Kathmandu rang; Lord Howe 02:15 in its 30-min gap → 02:45; zone change while ringing: still ringing, sound on, solved. Zone set by the existing `set_tz` (alarm service call) and it works (`date` shows EST); `set_dt` now converts on the host and sets UTC. **Rule documented** (RELIABILITY row 12, corrected): gap → moved forward by the gap length (the row wrongly said "first valid minute"; code unchanged). Soak: emulator comes back from day 3's reboot in UTC, so day 5 never crossed the gap (47350803897, 173 PASS); fixed to put New York back + check 03:xx EDT, re-run **47358574311: 174 PASS, 0 FAIL, 0 NOTE**: day 5 really went 01:59 EST → 03:00 EDT, then Berlin; counters 21/21/0/0/21/0.
- [x] CORE-18. **Property tests for next-ring time.** Seeded random (fixed seed, printed on failure, no heavy new dep;
  plain JUnit is fine): 20k cases over every `ZoneId`, now in 2026–2045, any repeat mask, any hour/minute →
  invariants: next ring is after now, within 7 days + 1 h, on an allowed weekday in local time, equals the wall time
  asked unless that time doesn't exist that day (then the DST rule from CORE-17), and re-computing from the ring
  instant gives the *next* occurrence (never the same one). Must run < 10 s in local CI.
  → `7f6cdcd`: `NextTriggerPropertyTest`: 20 000 seeded cases (seed 20261204, printed in every failure, `-Dsunrex.seed=`), every JDK zone, now in 2026–2045, any mask/hour/minute; invariants as asked + recompute-from-ring gives a later day. **0.4 s.** Green.
- [x] CORE-19. **Chaos e2e** (`chaos`, manual + weekly, API 34): 30 min, seed printed, alarms every 3–4 min. Between
  rings, random from: `kill -9` app, `am kill`, battery saver on/off, airplane on/off, clock ±10 min, zone change,
  fill `/data` to < 50 MB free then free it, Doze step, screen on/off, rotate. Assert per alarm: rang, latency
  < budget, mission showed, solved, event log has no crash line. Fix anything red in the app (with tests).
  → `7c1284d`: `chaos` scenario (manual + weekly API 34, `chaos_seed` input to replay). First run 47348639929 (seed 1796392820): 6 rings fine through kills, saver, airplane, clock ±10, zone flip, full /data, Doze, screen, then rounds 7–9 **couldn't solve in landscape**: the ring screen scrolls but the e2e solver's swipe used portrait pixels. Fixed in the test (`4893071`: scroll by the current screen size before typing). Same seed after the fix (47362742740): 8 alarms through every kind of disruption, **all rang (latency 102–402 ms), screens shown, no crash**; 1 FAIL left: in round 7 (landscape) the solver mis-typed while scrolling, so the mission wasn't solved and the alarm kept ringing (correct app behaviour). The landscape solver is still flaky: next session, solve with rotation reset or fix the scroll-and-type helper. No app crash, no crash line. **Owner decision:** in landscape the keypad is below the fold, so the sum scrolls out of sight while typing (usable, not nice; UI change = SKIN, paused).
- [x] CORE-20. **Mutation testing, timeboxed 45 min.** Try `pitest` on the pure-Kotlin ring/scheduling logic
  (NextTrigger, SoundPlan, MissionProgress, LongRing, UnsolvedRing, VolumeGuard). If it runs on the Android module,
  report surviving mutants and add tests that kill the ones that matter (target ≥ 85 % killed on those classes). If it
  can't run on an Android module in 45 min, don't refactor into a new module: write in Notes what it would take.
  → `c56d96d`: pitest **runs** (CLI 1.20.2 on the compiled unit tests, Robolectric included when run from `app/`; no Gradle plugin supports AGP 9 Android modules). `bash .github/mutation.sh`, ~1 min, report in `build/pitest/`. On LongRing, MathMission, Sounds, MissionProgress, VolumeGuard, UnsolvedRing, AlarmScheduler's companion (nextTrigger/nextRing/snoozeId): **74 % → 83 % killed** (91/110) with new tests (resume window edges + log + sound carried, long-ring origin edges, volume hold edges + log, plus/minus draw, snooze slots). 85 % not reached in the timebox; the 19 left are mostly equivalent or 1-ms boundaries (`since !in 0 until 3h`, `(x-30)%10` vs `(x+30)%10`, Kotlin's range guard), see Notes.
- [x] CORE-21. **Private space / second user (Android 15+).** On API 37: install into a second user / private space
  (`pm create-user`, `--user`), arm an alarm, lock or stop that space → what happens? Write the result as a RELIABILITY
  row, and if the alarm is silently lost, show the existing missed-alarm notice path (no new UI) or document it.
  → `864c3c2`, `9bead92`: e2e `user2` (manual, API 35+), RELIABILITY row 54. API 37 run 47354367471: private profile created, Sunrex rang in it (158 ms) while running; **stopped (locked) while armed: Android dropped the alarm, nothing rang**; once Sunrex runs in the space again (its boot broadcast took > 2 min; opening the app did it at once) the **existing missed-alarm notification** is posted in the space and the alarm re-armed. The "force-closed" banner also shows there (wording wrong for a locked space): owner decision. Advice: keep alarm apps out of the private space.

**Before you stop:** tick with commits + run IDs, overwrite Current state, dated [code] note with what the owner must
do (BrowserStack secrets, Firebase secrets) and the updated Vivo test list.

### 2026-12-04 [chat] PERMS opened by the owner + CORE-10…13 (do in this order)

**Done by chat 2026-12-04 05:43 UTC:** artifact `sunrex-upload-key-ENCRYPTED` (run 47174858231) **deleted**; the run now
has 0 artifacts. The owner keeps his own encrypted copy. Stop flagging it. `claude/core-night` is not merged to main
yet (chat merges it). Work on a new branch `claude/perms` from `claude/core-night`.

New chunk **PERMS** (owner's request, active now next to CORE): the app asks for everything itself, knows what's
allowed, and stops nagging once all is allowed. This is the only UI work allowed; SKIN, MOVES, SHELF stay paused.
Rules: **no new permissions**; the ring path only *reads* permission state, never changes behaviour; each change
gets unit tests + an e2e check; run `bash .github/local-ci.sh` before every push.

- [x] PERMS-1. **Fewer permissions, nothing lost.** For each of the 12 in the manifest write in RELIABILITY.md: why,
  what breaks without it, and keep/drop. Check at least: `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (Play restricts it;
  can the settings list `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` do the job without the permission?),
  `FOREGROUND_SERVICE_SYSTEM_EXEMPTED` vs only `MEDIA_PLAYBACK`, `WAKE_LOCK`, `VIBRATE`, `SCHEDULE_EXACT_ALARM`
  (maxSdk 32). Drop one only if the full e2e (26/34/37) + `soak` + `resume` stay green without it; update the CI
  permission allowlist and `docs/PLAY_POLICY.md` / `DATA_SAFETY.md` to match.
  → `ffcfe9f`. Table in RELIABILITY.md ("Permissions audit"). **Dropped `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`**: it only
  enabled the one-tap dialog; `setAlarmClock()` already leaves Doze and the same "Unrestricted" setting is one tap
  further (Android 12+: App info → App battery usage; older: the optimisation list). Kept the other 11, each with its
  reason (SYSTEM_EXEMPTED: standby service + the Android 15+ boot-window ring, a real crash; WAKE_LOCK/VIBRATE: the ring;
  SCHEDULE_EXACT_ALARM maxSdk 32: Android 12 has nothing else). CI allowlist, PLAY_POLICY, DATA_SAFETY, in-app list
  updated. Without it: full e2e green on AGP 8 (47283603972) and AGP 9 (47285031341) apart from the test-only counter
  checks, perms 47289123493 green; `resume` green inside both; soak 47307045393 0 FAIL (see Notes).
- [x] PERMS-2. **Ask for everything right after opening.** First launch (and any launch where something is missing)
  runs one guided flow, one step per missing item, in order of importance: notifications (runtime dialog),
  full-screen alerts (API 34+), display over other apps, battery optimisation, exact alarms (API 31–32), then the
  brand steps you can detect (Vivo/Xiaomi/Oppo lock-screen / pop-up / autostart). Each step: one short line why +
  one button that opens the exact settings page; when the user comes back, re-check and move to the next step by
  itself. Skippable, but the skip is remembered and the item stays in the missing list. Reuse FirstRun/SetupGuide.
  → `d92e3c9`, `6dc01bf`. FirstRun is now the flow: first launch, and any launch with a missing item not skipped. Order:
  notifications, full-screen, overlay, battery, exact, maker lock-screen, maker pop-ups, brand guide (Vivo/Xiaomi/
  Samsung/Oppo/Realme/OnePlus/Tecno/Huawei; not shown on brands without steps); test alarm on first launch only. Re-check
  on return moves on by itself. Skips remembered (`SetupFlow`) until the item is allowed (a later revoke asks again).
  Fix found by e2e: the app-open safety net (re-arm, resume a cut-off ring) now runs even while the flow is showing.
- [x] PERMS-3. **The app knows what's allowed.** One `PermissionState` (single source of truth) that reads the real
  state of every item above, incl. the Vivo/Xiaomi switches you already read, on every resume and before arming an
  alarm. Copy log shows one line per item (allowed/missing). Unit tests for each reader.
  → `2e5c895`. `alarm/PermissionState`: 11 items (the 8 setup items + restricted mode, last screen check, force-stop),
  each ALLOWED / MISSING / NOT_NEEDED / UNKNOWN, read fresh on every call; read on resume and before arming (logged only
  when it changes: "permissions (arming #3): missing: …"); Copy log starts with one "Allowed? <item>: <state>" line per
  item. 15 Robolectric tests (`PermissionStateTest`). Ring path only reads it.
- [x] PERMS-4. **No flags when all is allowed.** Every red banner / "Fix" / warning comes only from `PermissionState`
  and updates live on return from Settings. All allowed → zero banners anywhere. Unit test the state → banner mapping;
  e2e: grant all → no banner on any screen; revoke one → exactly that one banner, fix it → gone.
  → `d92e3c9`, `4d0ed8e`, `86ff837`. One banner per missing item (`bannerSpec`), list and Settings both read the
  snapshot, refreshed on resume. 8 tests (`PermissionUiTest`). New e2e scenario `perms` (also nightly): 47289123493 on
  26/34/37 0 FAIL: all allowed → 0 banners and nothing to fix in Settings; overlay revoked → 1 banner, re-allowed → 0;
  battery → 1 → 0; notifications revoked → the flow asks, grant → back to the list with 0 banners.

CORE (after PERMS, or while PERMS e2e runs):
- [x] CORE-10. **AGP 9.** Merge `claude/core-night` into `core-agp9`, one lean build + full e2e; if green say so in
  Notes and chat merges both. Then merge it into `claude/perms` so PERMS ships on AGP 9.
  → **Green.** `d2d3063` (only HANDOFF changed). Lean build 47278421056 green on re-run, full e2e 47278424173 0 FAIL
  (86/95/95). Merged into `claude/perms` (`076cdd2`): `full=true` 47285028106 green, e2e as in Current state.
- [x] CORE-11. Row 51 (Android 17 memory limiter): test what you can on API 37; write the result in RELIABILITY.
  → `9b96962`, `f1f6d4e`, `61c3655`; new manual e2e scenario `memlimit` + `ram` input. Runs 47278703771, 47281686853,
  47283689616 (0 FAIL). The limiter exists on API 37 (`am memory-limiter status|ignore|manual <PID> <PERCENT>`, flags on)
  but **reports "disabled" on the emulator**: a 1% manual limit didn't kill. Proven: ringing Sunrex = 27 MB PSS, 0 swap;
  rings through trim COMPLETE and memory factor CRITICAL; after a SIGKILL sound is back < 25 s with the mission. The
  `ram` input doesn't shrink the API 37 image. RELIABILITY row 51 updated; real phone needed for the kill itself.
- [x] CORE-12. Dependabot PRs: build + e2e each group, list the green ones in Notes for chat to merge.
  → No Dependabot PR is open (#1 actions and #2 gradle were closed unmerged; the gradle branch is gone). The actions
  group (`db2966a`: checkout v7.0.1, setup-java v6.3.0, setup-gradle v6.4.1, cache v6.1.0, upload-artifact v7.0.2,
  download-artifact v8.0.2) re-applied on today's workflows on this session's branch `ccr-d4f62ec0-14psw9`
  (= `claude/perms` at `4d0ed8e` + the bump): `full=true` 47278589558 green, full e2e 47278592476 same as `claude/perms`
  itself (only the two PERMS counter checks, fixed since). **Green: chat can cherry-pick that one commit (`4345d3f`).** New PRs will
  come on Mondays once `claude/core-night` (limit lines removed) is on main.

- [x] CORE-13. **Real phones via BrowserStack** (owner connected the BrowserStack connector on 2026-12-04). If your
  session has `mcp__BrowserStack__*` tools, use App Automate / App Live: run the ring-path checks (screen-off ring →
  mission shows by itself, reboot mid-ring, force-stop mid-ring) on a **real Vivo** (newest Android on offer), a
  Samsung and a Xiaomi, and the rows 49–50 audio-hardening test on any real **Android 17** phone if they have one.
  Build the Espresso app + test APKs as a CI artifact (`sunrex-browserstack-*`) so chat can also start runs.
  If the tools aren't in your session, say so in Notes; chat will run them from chat with the same APKs.
  **Limit rule:** BrowserStack is a free trial with few minutes. Spend them only on these checks, smallest set first
  (Vivo screen-off ring first). The moment a call says minutes/trial/quota/plan limit, **stop using it**, write
  "**BROWSERSTACK LIMIT HIT**" + what was left untested at the top of your Notes entry, and carry on with the rest.
  → **APKs done, phone runs not done from code** (see Notes 2026-12-04, CORE-13 entry). `69ff8d2`: `android.yml`
  `full=true` now also uploads artifact **`sunrex-browserstack-<sha>`** (`sunrex-app.apk` = debug app,
  `sunrex-test.apk` = androidTest with `RealPhoneRingTest`). First one: run 47313197395 (green),
  `sunrex-browserstack-69ff8d27249f73b5fe288d613c3584385aeb1411`. No BrowserStack minutes spent.

**Before you stop:** tick items with commits and run IDs, update Current state, add a dated [code] note with a
**Vivo test list** for PERMS (fresh install → the flow → all allowed → no banners; revoke one → banner).

### 2026-12-04 [chat] REPO IS PUBLIC: CI minutes are free now (CORE only)

The owner made the repo public on 2026-12-04 01:07 (Dhaka). Upload key done: both secrets set, a signed
`sunrex-play.aab` built at 00:53. Chat merged `claude/overnight-run-core-sgb91k` into main (main build publishes it).
Standard `ubuntu-latest` runners only (larger runners are billed even on public repos). Stop tracking minutes.

- [x] CORE-6. **Turn the January list on now:** uncomment the schedules in `e2e.yml` and `testlab.yml`; delete the
  `open-pull-requests-limit` lines in `dependabot.yml`; mark the minutes ledger as no longer needed (keep the script).
  Branch pushes may build again if that's simpler for you (it's free), but keep `concurrency` cancel-in-progress.
  → `4f2f40c`. e2e nightly + weekly and Test Lab weekly schedules back on (December skip line removed; schedules only
  fire from main, so they start after the merge). Both Dependabot limit lines gone. `minutes.py` kept, marked not needed
  while public. Branch pushes still don't build (dispatch is enough; nothing changed there).
- [x] CORE-7. **Run everything that waited:** full e2e on main (all scenarios incl. `extras`, API 26/34/37), G2
  `soak`, I4 `idle` (write the numbers here), the 60-min `longring`, and rows 49–51 (Android 17 background-audio
  hardening with `cmd audio set-enable-hardening enable` then `throw`, scenarios `resume`, `reboot`, `flow` on API 37).
  Fix anything red, with tests. One `full=true` build on main.
  → All green; every red was in the e2e scripts, no app change. Runs on `claude/core-night` (= main's app code +
  e2e/workflow fixes). **Full e2e** 47190436860: API 26 86/0, 34 95/0, 37 95/0 (only the usual NOTEs: deep Doze, S4
  display woke, a11y). **G2 `soak`** 47210228458: 173 PASS 0 FAIL, counters 21 due / 21 on time / 0 late / 0 missed /
  21 shown / 0 blocked (two test fixes first: `6e767bb` answer "Still up?" with the screen off like flow, `5379b63`
  put the 2027 clock back right after the day-3 reboot, the emulator boots on real time). **I4 `idle`** 47204760507
  (60 min, Doze stepped, 3 alarms armed, standby notification): **0 wakeup alarms, CPU 5 ms total (u 4 ms, s 1 ms), no
  Sunrex wake lock**, FGS running all hour (fix `b1cedb6`: the check read the uid wrong on API 37 and judged Android's
  own `deviceidle_maint` wake lock). **`longring`** 47190450435: dim at 2 min, sound to minute 29, pause 32, re-ring 37,
  pause 42, re-ring 47, pause 62, solved after 60 min; app CPU 1 s over the hour, battery/skin 30 °C. **Rows 49–50**
  (new `hardening` input, `70aa19b`/`f83b182`): `enable` 47194290302 and `throw` 47194294950, flow + resume + reboot
  on API 37: 44/0 each, sound on after kill -9, after the boot resume and before first unlock, player `mutedState:none`,
  no `AudioHardening` line for Sunrex, no crash in `throw`. Caveat: `dumpsys audio` showed `mHardeningOverride=0`
  after the command, so it's not proven the emulator applied the test mode → checked: it was **not** applied (see the 2026-12-04 second [code] note). Row 51 (memory limiter) **not tested**. **`full=true` on main** 47190470715: green (it republished
  "latest" from the same main commit, now with `sunrex-debug.apk` too).
- [x] CORE-8. **`core-agp9`:** full e2e on it (all scenarios, API 26/34/37) + one `full=true` build. If all green,
  say so in Notes; chat merges it. If anything differs from main's results, find out why before merging.
  → **Green and same as main.** First e2e (47190465626) was all red: AGP 9's built-in Kotlin no longer compiles .kt
  from an extra `java.srcDir`, so `E2eHooks` was missing from both e2e APKs (release APK unaffected). Fix `278fe77`
  (also `kotlin.srcDir`). Then 47202893938: 26 86/0, 34 95/0, 37 one FAIL (monkey: "System appears to have crashed" at
  event 15603 = the emulator's system, not Sunrex: "no Sunrex crash or ANR in logcat" passed); API 37 re-run
  47210893643: 95/0. Same PASS counts as main on all three. `full=true` build 47190476216 green. Merge after
  `claude/core-night`.
- [x] CORE-9. Public-repo hygiene: confirm no workflow uploads anything secret as an artifact; the `create-key`
  job must keep refusing to run now that `UPLOAD_KEYSTORE_B64` exists.
  → `9fdc970`. Artifacts: only APKs, e2e screenshots, the Play `.aab` (signed app, not a key) and the create-key zip.
  `create-key` still refuses when `UPLOAD_KEYSTORE_B64` exists and now also refuses on a public repo. **Found:** the
  encrypted key zip from run 47174858231 (made 18:32 UTC Dec 3, before the flip) **is still downloadable by anyone until
  2026-12-04 18:32 UTC**; I wasn't allowed to delete it from here. Owner was pinged to delete it (Notes).
  → **Deleted by chat 2026-12-04 05:43 UTC.**
- Paused chunks stay paused (SKIN, MOVES, SHELF). Same stop rules: no new permissions, no secrets in commits.

### 2026-12-03 [chat] CHUNKS: every task now belongs to one named chunk (owner's rule)

| Chunk | What goes in it | Status |
|---|---|---|
| **CORE** | Technical only: reliability, ring path, scheduling, build/CI, tests, performance, security, Android-version compliance, repo hygiene | **Active: the only chunk we work on now** |
| **SKIN** | UI and design: screens, art, colours, copy, animations (D1–D5 done; "mission solved" screen parked here) | Paused |
| **MOVES** | Features: new missions (shake, typing, photo, QR, maze), mission picker, difficulty, share clip | Paused |
| **SHELF** | Store and launch: Play listing, screenshots, launch plan, testers, unlock/billing | Paused |

Prefix every new request, commit subject and HANDOFF tick with its chunk (e.g. `CORE: …`). Don't start work from a
paused chunk, even if it's written somewhere below; old M0–M3 and S1–S3 items now count as MOVES/SKIN/SHELF.

### 2026-12-03 [chat] OVERNIGHT RUN: CORE only (owner is asleep: work alone, don't wait for answers)

Chat merged D into main (main build publishes `sunrex.apk` with D). Branch rules: you can't push to main, so work on
your branch; merge `origin/main` into it first. One lean `workflow_dispatch` per finished item that changes code;
compile + ktlint + detekt locally before every dispatch. Docs-only commits `[skip ci]`.

- [x] CORE-1. **Local test loop.** Get `testDebugUnitTest` running in your session (the Robolectric android-all jar
  429'd on Maven Central): retry with backoff, try Google's Maven mirror, or pin the Robolectric SDK jar via
  `robolectric.offline` + a cached download. Goal: unit tests and lint locally, so CI is only the final check. Report
  how long a local run takes.
  → `105f662`. **Works.** `bash .github/local-ci.sh setup` (once per container, ~2 min: Android SDK + platform 37 under the name AGP wants), then `bash .github/local-ci.sh` = ktlint + detekt + safety checks + `testDebugUnitTest` + `assembleRelease` (R8, lint-vital) + check-apk + play-check. Maven Central 429s here, so `gradle/local-mirror.gradle` (opt-in `--init-script`) routes Gradle and Robolectric's android-all through Google's official Maven Central mirror; lint jars stay SHA-256 pinned. CI unchanged. **Times:** cold unit tests 1 min 55 s (incl. downloads), warm 37 s; whole lean pipeline 1 min 22 s warm. All 97 unit tests green. The old lint-vital false positive is gone (it came from the partial classpath).
- [x] CORE-2. **Open issue from H2:** on API 34 a ring resumed right after boot sounds, but its screen waits for a
  tap on the notification. Find the cause, fix it without new permissions if Android allows, add a unit test; if
  it's an Android limit, write it in RELIABILITY known limits with the evidence.
  → `0384976`, `475453c` (e2e evidence). **Cause: the e2e, not the app or Android.** The ring log showed "display over apps **off**" only after the reboot and logcat showed `BAL_BLOCK` on every start: the test grants the overlay with `appops set` seconds before `adb reboot`; AppOpsService writes app ops to disk lazily (up to 30 min) and `adb reboot` skips the framework shutdown that would save them, so the grant was lost. A phone whose user allowed it in Settings has it saved. Fix: e2e saves app ops before every reboot (`reboot_dev`), the NOTE is now a hard check, plus a check that the overlay is still allowed after boot. App: every "bringing the ring screen back" log line now names both switches (U: RingServiceTest.displayTurningOnBringsTheScreenBack). **E:** run 47165512374 (API 34, `resume`): 12/12 green, mission back **by itself** after the reboot, solved, no NOTE. Run 47162368396 before it had the screen back by itself too, but drawn black once (emulator GPU "invalid color buffer" at that second; not seen again): an e2e step now records UI tree + window + renderer log if it ever repeats. No new permissions.
- [x] CORE-3. **AGP 9 upgrade (C5) on a separate branch** `core-agp9` (never merged without an e2e run): AGP 9,
  Kotlin 2.2+, new KSP, built-in Kotlin, Gradle 9. Get it compiling and unit tests green locally; one CI build if
  minutes allow. List every behaviour change that could touch the ring path.
  → `422fbb2` on branch **`core-agp9`** (not merged). AGP 9.5.3, Gradle 9.6.0 (AGP 9.5 minimum), Kotlin 2.4.21 with built-in Kotlin (kotlin-android plugin gone, `kotlinOptions` → `kotlin { compilerOptions }`), KSP 2.3.15 (KSP2), Room 2.8.5. One test fix (Kotlin 2.4 makes intersection-type reification an error). **Locally green:** 97/97 unit tests, release APK (R8), lint-vital, ktlint, detekt, check-apk, play-check, and the `full` targets (debug, androidTest, e2e, e2eRelease APKs, Kover floor). No CI build (minutes, see Current state). **Behaviour changes that could touch the ring path:** (1) R8 is newer: kept class set differs (obfuscated names; the 10 manifest components are kept under the same names) → the full e2e on the R8 build is the real test; (2) merged manifest of the release APK is **identical** (same permissions, FGS types, receivers, directBootAware flags) and target/min SDK unchanged; (3) Room 2.8 generated code (migrations unchanged, MigrationTest green); (4) Kotlin 2.4 codegen (coroutines in receivers/goAsync unchanged in source); (5) AGP 9 defaults (resValues off, R8 strict keep rules) built without changes. Merge only after full e2e (all scenarios, API 26/34/37) in January or once the repo is public.
- [x] CORE-4. **Android 17 readiness audit** (docs only, `[skip ci]`): what changes in the next Android release for
  alarms, foreground services, full-screen intents, exact alarms, background starts, 16 KB pages; what Sunrex must
  change; add rows to RELIABILITY.md as "to verify".
  → `056a1fb`, RELIABILITY rows 49–53. Sunrex already targets 37 (Android 17), so this is "Android 17 as target + next release". **Main risk:** Android 17 background-audio hardening: sound, audio focus and volume calls from a background service without "while-in-use" rights **fail silently**; the docs waive it for exact-alarm apps using `USAGE_ALARM` (Sunrex), but the same page says the `enable` test mode enforces it even then, and it names a foreground service started from `BOOT_COMPLETED` as suppressed (our resume after reboot, rows 46/48). Rows 49/50 say how to verify (`adb shell cmd audio set-enable-hardening enable|throw`, then `resume`, `reboot`, `flow` on API 37). Also: memory limiter (row 51), IntentSender background-start mode (not used, row 52), large-screen orientation (not used, row 53). No Android 17 changes to exact alarms, full-screen intents, keyguard flags or 16 KB pages (already checked in CI). Android 18: only change found so far is implicit URI grants (Sunrex shares plain text: not affected).
- [x] CORE-5. **Public-repo prep P1–P3** (below under OWNER DECISIONS) whenever the minutes run out, or at the end
  of the night if they don't.
  → P1–P3 done, see below and Notes to chat.

**When Actions refuses a run (minutes gone):** don't retry; finish locally (compile + local tests if CORE-1 worked),
mark "CI pending", move on. **Stop rules:** no new permissions, no UI or feature work, no secrets or private emails
in commits. **Before you stop:** update "Current state" (what's on which branch, what's green, what's untested) and
a short Vivo test list if anything ring-related changed.

### 2026-12-03 [chat] OWNER DECISIONS on your Z questions (read this first)

- **Z is merged to main** by chat (`[skip ci]` merge, no build). Dependabot is paused from main now.
- **Minutes: spend freely.** Drop the 1,950 hard stop. Use the ~56 min left on real work: one lean build per finished
  group (option a), fix builds as needed. Keep the ledger line updated so we know when it's gone.
- **Do the 3–3.5 min tweak first** (`cache-cleanup: never`; branch dispatches build `assembleDebug`, main keeps
  `assembleRelease` + publish). Include it in the D1 build, not as its own run.
- **Order:** D1–D5 (design), then M1–M3 (missions). Compile + ktlint + detekt locally before every dispatch.
- **When the minutes run out** (a run fails or is refused for billing): stop starting runs, finish the code that's
  in progress, commit it to the branch, then do **P. Public-repo prep**:
  - [x] P1. Audit every tracked file for sensitive info: private emails, phone numbers, passwords, keystores other
    than the public `app/debug.keystore`, service-account JSON, tokens, real names/addresses. List findings in Notes;
    remove from the current files (no history rewrite; the owner accepted old commits as they are).
  - [x] P2. Check workflows are safe for a public repo: no `pull_request_target` with PR code, no secret echoed to
    logs, secrets never passed to fork PRs, no larger runners.
  - [x] P3. Write in Notes: "ready to go public" + anything the owner must do himself. The owner then flips the repo
    to public, and you continue on free unlimited minutes (rules in the UPDATE note under Milestone 6).
  → Clean. Only key: the public `app/debug.keystore` (password "android", on purpose). No tokens, passwords, service-account JSON or phone numbers. The private login Gmail is not in any tracked file. One email: `hqspry@gmail.com` in `docs/studio/SPRY.md`, the **public** studio address (meant to be public). `claude.md` links a claude.ai artifact (plan): fine if it stays private there. Old commits not rewritten (owner's choice).
  → Safe. No `pull_request` / `pull_request_target` triggers at all (forks can't start anything); only `push` to main and `workflow_dispatch` (only people with write access). Only `ubuntu-latest` (no larger runners). Secrets only via `env:`, never echoed (GitHub masks them too). **One thing to do:** `play.yml` `create-key` uploads the AES-encrypted upload key as a 1-day artifact; on a public repo any GitHub user can download artifacts. Run `create-key` **while the repo is still private** (or accept that the zip's safety = the password's strength).
  → **Ready to go public**, see Notes to chat (2026-12-03 overnight).
- **One-time unlock / Play Billing: not now.** Good finding on INTERNET. Chat and the owner decide later; build nothing.

### 2026-12-03 [chat] Milestone 6: finish the app on ~150–200 Actions minutes left in December

**UPDATE 2026-12-03 [chat]: the owner is making this repo PUBLIC until the app is finished (then private again).**
Standard GitHub-hosted runners are free and unlimited on public repos, so the minutes budget no longer applies
once `gh api repos/ryqeun/sunrex. -q .private` prints `false`. Until then, follow Z as written. After it flips:
- Still do Z1–Z3 (fast builds = faster loop for you), but **drop Z4's hard stop and Z5**: scheduled e2e can come
  back now, and run G2 (soak), I4 (idle), the 60-min long-ring run and C5 (AGP 9) when they fit.
- **Never commit a secret, password, private email or key** (the private login Gmail was removed from the docs;
  it is still in old commits, the owner accepted that). Keys and passwords stay in Actions secrets only.
- Workflows must not expose secrets to pull requests from forks (no `pull_request_target` with checkout of PR code).
- Never use larger runners (they are billed even on public repos).

Owner wants the full app built this month with what's left of the 2,000 free minutes (he says ~200; my count from
`gh run list` after your last note is closer to ~150–160: the main merge build took 10 min and Dependabot's two
branch builds another ~10). Chat checked the runs: a full build is **8–10 min**, not 4–6, and **every push to any
branch builds**, Dependabot's included. Do group Z first, in **one** commit, before anything else.

**Z. Minutes diet (one push, then report the new build time)**
- [x] Z1. `android.yml`: build on `push` to **main only** + `workflow_dispatch` (any branch). Add
  `paths-ignore: ['docs/**', '**.md']` and `concurrency: { group: ${{ github.workflow }}-${{ github.ref }}, cancel-in-progress: true }`.
  Branch work is no longer built on every push: finish a group locally, then run **one** `workflow_dispatch` on the
  branch (`gh workflow run android.yml --ref BRANCH`), fix, merge.
  → `android.yml` ("Android build"): push to main only (docs and .md skipped), `workflow_dispatch` on any branch, concurrency cancels a superseded run. `play.yml` skips docs-only pushes too.
- [x] Z2. Lean default build, target **≤ 5 min**: lint + safety checks + `testDebugUnitTest` + `assembleRelease` +
  check-apk + play-check + schema check + publish. Move `assembleDebug`, `assembleDebugAndroidTest`, `assembleE2e`
  and kover/coverage behind a `full: true` input (manual), or into `e2e.yml` which already builds what it needs.
  Keep the coverage floor enforced in the `full` run. `sunrex.apk` keeps publishing on main exactly as today.
  → Lean default: lint, safety checks, `testDebugUnitTest`, `assembleRelease`, play-check, schema check, check-apk, publish. `full=true` adds the debug / androidTest / e2e APKs, check-apk on debug and the coverage floor (kover). `sunrex.apk` publishes on main as before; `sunrex-debug.apk` only from a full run. **Build time not measured**: this commit went out with `[skip ci]` because the ledger was at 1,944 (see Z4); estimate 4–5 min (the old build step was 484 s with kover and four APKs).
- [x] Z3. Dependabot: `open-pull-requests-limit: 0` for both ecosystems until 1 January (comment the date), and close
  the two open Dependabot PRs/branches. They must never trigger a build again in December.
  → `dependabot.yml`: `open-pull-requests-limit: 0` on both, until 1 January 2027. PRs #1 and #2 closed. Their two branches could not be deleted from this session (GitHub refused): owner, delete them in GitHub → Branches (they can no longer start builds).
- [x] Z4. Budget ledger in "Current state": minutes used this month after every build you trigger. **Hard stop at
  1,950**: after that, no Actions runs until 1 January except one the owner asks for in chat.
  → `.github/minutes.py` sums every job this month, rounded up per job as GitHub bills. Ledger in Current state.
- [x] Z5. No e2e, Test Lab, soak, idle or long-ring runs until 1 January. Those come back in January with G2, I4,
  C5, the 60-min long-ring run and a full e2e on everything built in December.
  → Nightly / weekly e2e and weekly Test Lab **schedules commented out** (a skipped night still bills a 1-min job: ~28 min left in December). Restore both on 1 January.
- [x] Z6. If Gradle can download in your session now, compile and run unit tests locally before dispatching; say
  in Notes whether it works (it 429'd before). If it does, CI becomes a final check, not the test loop.
  → Partly. Gradle now resolves almost everything: **compiling app + unit tests works locally** (`./gradlew compileReleaseKotlin compileDebugUnitTestKotlin`, ~25 s). Running unit tests still fails on one Robolectric jar (Maven Central 429), and `assembleRelease` fails lint-vital locally (false "must extend Activity" from the partial classpath). So locally: compile + ktlint + detekt; CI stays the test run.

**Budget for December (≈ 5 min × ~25 builds):** one build per finished group below, plus a couple of fix builds.
Batch everything; docs-only commits keep `[skip ci]`.

**D. Design pass (owner's order: this is next)** — one dispatch per group, stop after each with a Vivo test note.
- [x] D1. Real app icon from `docs/brand/app-icon/` as an adaptive icon (foreground in the 66% safe zone,
  maroon background, monochrome layer for Android 13+ themed icons). Replace every default/placeholder icon.
  → `b8f8a87`. The ROAR from `docs/brand/app-icon/res` as an adaptive icon (background, foreground in the safe zone, monochrome layer for themed icons), round icon declared, old vector placeholder deleted; PNG → WebP 355 → 89 KB. The status-bar glyph (sunrise) was already custom: kept. Build: the 3–3.5 min tweak went in first (`bb52bf1`): this build took **2 min 33 s**.
- [x] D2. Brand theme: maroon `#6B1E2E` family for backgrounds, gold-orange `#F5A623` accents, cream `#FFF4E6`
  text, dark brown `#3A1A12` outlines. Always dark. Check every contrast pair ≥ 4.5:1 (body) / 3:1 (large).
  → `2c91e48`. Full Material scheme from the four brand colours, always dark. Contrast (WCAG): cream on maroon 10.5, cream on cards 8.5, gold on maroon 5.6, maroon-deep on gold 7.1, outline 4.7, error pink 6.7. **Changed:** cards were `#82303F`, where gold text was only 4.24:1 (the "Skipping Mon" line, text buttons in cards): now `#7C2B3A`, gold 4.58. Brown `#3A1A12` is only for decorative dividers: on maroon it is 1.4:1, too dark for text or essential borders.
- [x] D3. Sunrex art in the app: empty alarm list, ring screen, first-run setup, mission solved, missed alarm.
  Use the approved art in `docs/brand/` (WebP, sized for xxhdpi, keep the APK lean). Deadpan, never cute.
  → `05ddf9d`. Cut out of the official sheets (03, 04, 05b) onto transparency, 480 px tall WebP in `drawable-xxhdpi`, 157 KB for five: deadpan on the empty list, sitting with phone on each setup step, the roar on the ring screen (only when the screen is 680+ dp tall and the font ≤ 130%, so the keypad never moves), mug on "Still up?", betrayed as the missed-alarm notification picture. **No "mission solved" screen exists**: solving closes the ring screen at once; adding one would change the ring path (rule), so the mug sits on "Still up?" (the screen after solving). Say if you want a real solved screen: that is a ring-path change.
- [x] D4. Copy pass in the brand voice: cheeky, never mean ("Nice try. Solve it."). All in `strings.xml`.
  → `549ac89`. Most copy was already in voice; changed: wrong answer "Nice try. Wrong. Here's a fresh one.", skip hint, fallback notice "…It won't solve itself.", log hint. Permission, battery-guide and screen-reader texts stay plain on purpose (clarity beats jokes there).
- [x] D5. F1: content descriptions on every control (screen readers), 48 dp touch targets, font scaling to 200%
  without clipping on the ring screen.
  → `8722f05`. Most was done earlier (H23 audit: keys, day chips, switches labelled, 48 dp). Fixed: sound rows were two overlapping targets with no role (now one 48 dp radio row), alarm card tap / long-press now named for TalkBack ("Edit alarm", "More options"), setup button had a fixed height (clipped at 200%), "Still up?" did not scroll (overflowed at 200% with the new art). Not re-run on the emulator (no e2e in December): the H23 `extras` audit checks it in January.
- Rule: design must not touch the ring path's logic. If a design change needs a ring-path change, stop and say so.

**M. Missions (after D)** — each mission behind the same mission interface, same escape-route rules as math.
- [ ] M1. Shake mission (accelerometer, N shakes; no permission needed). Must still be solvable with the phone
  face down on a bed (count real shakes, not noise).
- [ ] M2. Typing mission (type a shown sentence exactly; brand-voice sentences, offline list).
- [ ] M3. Per-alarm mission picker + difficulty (easy/normal/hard). DB migration with backup, as the rules say.
- Photo, QR and maze missions: **not this month**. Photo/QR need the CAMERA permission: ask chat first.

**Questions for code (answer in Notes, don't decide):**
- One-time unlock: does Google Play Billing Library add INTERNET or any permission that breaks `check-apk.sh`
  or the "no network" promise in PRIVACY.md? Report exactly what it adds; no billing code yet.
- What's the smallest change that would let Z2 get under 4 min (Gradle config cache, skipping R8 on branches, etc.)?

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
- [x] S7. When S1–S6 are green: **merge this branch to main** (owner gets `sunrex.apk` with all of Milestone 4),
  and put a short Vivo test list in Notes to chat: grant the two Vivo permissions, run the lock-the-phone self-test,
  then a real alarm with the screen off for 10+ minutes.
  → Merged to main at `161acb3` after e2e: API 37 all green (47086514948), API 34 all green after the e2e-hook fix (47096133522), and flow/overlay/screenoff/resume green on 34 + 37 with Milestone 5 in (47114236090 on 37: flow + resume green; 47117877258 on 34: resume green with one NOTE, see H2). Vivo test list in Notes to chat.

### 2026-12-03 [chat] Milestone 5: launch readiness, technical only (start after S7 is merged)

Goal: be ready for the Play closed test (12+ testers × 14 days) and the launch gate "rings every morning on 4
different phones". Still no design work. Same rules: small commits, CI green, tick here, say so if an item is
wrong or impossible. Stop after each group with a Vivo test note.

**G. Prove "rings every time"**
- [x] G1. Reliability counters: per day, alarms due / rang on time (≤ 5 s) / rang late / missed / screen shown /
  screen blocked, last 30 days, kept locally. Show a one-line score at the top of Copy log ("30 days: 29/29 on
  time, screen 29/29"). This is how testers' logs prove the launch gate.
  → `0e93553`, `f496ffa`. `RingStats`: per-day counts (due, on time ≤ 5 s, late, missed, screen shown, screen blocked) for real alarms only (test/snooze/"Still up?" don't count), 30 days, device-protected. Copy log starts with "Score, 30 days: 29/29 on time, screen 29/29". Found and fixed on the way: a ring solved within 15 s was never screen-checked, so it didn't count. U: RingStatsTest, RingServiceTest.quickSolveStillCountsTheScreen.
- [x] G2. 7-day soak e2e (manual only): emulator clock stepped through 7 days, 3 alarms a day at varied times
  incl. Doze, battery saver, a reboot on day 3, a time-zone change on day 5, DST in one zone. Pass = every alarm
  rang, screen shown, counters match. Report minutes used; skip if it would push December over ~1,800.
  → **Ticked by CORE-32 (2026-12-05):** run 47210228458 (CORE-7), 173 PASS / 0 FAIL, counters 21 due / 21 on time / 0 late / 0 missed / 21 shown; see `docs/COVERAGE.md`. Was: `06a929f`. **Written, not run**: manual scenario `soak` (21 rings over 7 stepped days from Wed 10 Mar 2027, New York: Doze + saver day 2, reboot day 3, live DST gap + switch to Berlin day 5; asserts every ring, screen and the counters 21/21/21). About 60 emulator minutes; December is already over 1,800, so run it in January: Actions → Emulator e2e → apis `["37.0"]`, scenarios `soak`.
- [x] G3. Real-phone ring test: extend the Firebase workflow (O4) from robo to an instrumentation test that sets
  an alarm 1 min ahead, locks/turns off the screen and asserts ring + ring screen, on the physical Samsung, Xiaomi
  and oldest phone. Skips green until the secrets exist.
  → `4f52700`. `RealPhoneRingTest` (debug build, androidTest): alarm 2 min ahead, screen off → rings, Sunrex in front, app's own screen check not blocked. Test Lab workflow runs it on the Samsung / Xiaomi / oldest phone before the robo test; skips green without the Firebase secrets. Compiled on every push.
- [x] G4. Raise coverage toward the original target: `alarm/` ≥ 80% (now 70%), `data/` ≥ 75%. Prioritise the
  scheduler, ring cycle (O1), screen check (S1) and maker-permission readers (S3). Raise the CI floor as you go.
  → `5d5ae3f`, `b4219a4`, `307bd22`, `60556db`. `alarm/` 70 → **91.4%**, `data/` 68 → **97.6%**; CI floor 69 → 90. New tests: scheduler paths (snapshot re-arm, locked next ring, snooze / test / wake-check slots), alarm receiver (start, backup skip, blocked-service fallback, "Still up?"), O1 watchdog (pause, re-ring, 3 h end, battery end, screen gone), standby service, DAO round-trip. CI log now lists the classes with the most missed lines.

**H. Mission can't be escaped (core promise: "The Alarm That Fights Back")**
- [x] H1. Audit every escape route while ringing and record each as blocked / can't block (Android limit) in
  `RELIABILITY.md`: volume keys (must not lower the alarm), power button, Back, Home, Recents, swipe-away,
  notification shade (no Stop action), quick-settings DND/airplane toggle, force-stop from App info, reboot,
  safe mode, uninstall, changing the clock, screen pinning. Fix every one that can be fixed without new permissions.
  → `4d09270`, `1aa53c4`. Audit table in `RELIABILITY.md` → "Escape routes while ringing". Fixed: **volume keys** (ring screen eats them; from the lock screen / other apps the alarm volume is put back at once, plus a 10 s check) and **clock change** (the 3 h cycle now runs on the monotonic clock: moving the clock forward used to end the ring as "unsolved"). Can't block (Android limits, no new permissions): force-stop, safe mode, uninstall, screen pinning, DND set to exclude alarms. U: VolumeGuardTest, RingTouchTest, RingServiceTest.clockChangeCannotEndTheRing.
- [x] H2. After a reboot or force-stop *during* a ring that wasn't solved, the alarm resumes ringing on next
  start (boot or app open) if still within the O1 3-hour window. Test both.
  → `6be52f1`, `a759d92`. `UnsolvedRing`: the ring in progress is kept (device-protected) until solved, snoozed or ended; on boot (before unlock too), app start or any reschedule it rings again if within 3 h, continuing the O1 cycle from the alarm time. It comes back through a 1.5 s alarm-clock alarm, not a direct start (Android blocks starting the ring screen from the boot broadcast). Found by the e2e: **Android 15+ crashed any ring started in the first moments after a reboot** (media-playback service refused after boot); the ring service now falls back to system-exempted (`ad500e9`, RELIABILITY #48). **Open (API 34 emulator):** a ring resumed in the first seconds after boot sounds, but Android holds the ring screen back (overlay and full-screen alert read as off that early) until the app is opened from the notification; a plain alarm after a reboot is fine. The e2e logs it as a NOTE. Check on the Vivo (list step 6). U: UnsolvedRingTest. E: new scenario `resume` (force-stop mid-ring → app start rings; reboot mid-ring → boot rings; solved → not again): green on API 37 and 34.
- [x] H3. Tapjacking: `filterTouchesWhenObscured` (or equivalent) on the mission keypad so another app's overlay
  can't answer the sums.
  → `0422f0e`. The ring screen drops any touch that came through another app's window (Android's "obscured" flag), and tells the user once per ring to turn off the screen filter / bubble (a dimmer app would otherwise block the mission silently). U: RingTouchTest.

**I. Tester-ready build**
- [x] I1. "Report a problem" in Settings: shares Copy log + device info via the system share sheet (email
  prefilled to the studio support address; ask chat for it if not in docs). No INTERNET permission.
  → `af7cd98`. Settings → "Report a problem": the log (score, phone, Android, events) as plain text through the system share sheet. **Support address not prefilled yet**: `ReportProblem.SUPPORT_EMAIL` is empty, question in Notes to chat.
- [x] I2. Play upload automation: when the owner adds a Play service-account secret, CI uploads `sunrex-play.aab`
  to the **internal** track on main, and a manual job promotes it to **closed testing**. Release notes for
  testers generated from commit subjects since the last upload (short, plain). Skips green without the secret.
  Write the owner's phone steps (service account + Play Console API access) in Notes to chat.
  → `0ad4aa5`. `play.yml`: on main, with `PLAY_SA_JSON` + the upload key secrets, the signed bundle goes to the **internal** track with tester notes from commit subjects since the last run (docs/tests/ci and `[skip ci]` left out, max 500 chars); manual action `promote` copies the newest internal release to **closed testing**. Small Python script (`.github/play_upload.py`, Play Developer API, key only in memory). Skips green without the secret. Not exercised yet (no secret). Owner steps in Notes to chat.
- [x] I3. Privacy policy + Data safety: write `docs/PRIVACY.md` (no data collected, no network, what the local
  log holds, how to delete it) and `docs/DATA_SAFETY.md` (exact answers for Play's Data safety form and content
  rating questionnaire). Chat will host the policy page; just write the text.
  → `5ebfa07`. `docs/PRIVACY.md` (collects nothing, no network; what the log holds; Android backup of the alarm list only; delete = clear storage / uninstall) and `docs/DATA_SAFETY.md` (Data safety: "No" to collection, with why; ads, access, audience 13+; IARC answers → Everyone / PEGI 3). Support address is a placeholder in the policy.
- [x] I4. Idle cost: measure 24 h of standby (StandbyService + armed alarms, no ring) on the emulator with
  batterystats: wakeups, wake-lock time, CPU. Must be near zero; fix anything that isn't. Write numbers in Notes to chat.
  → **Ticked by CORE-32 (2026-12-05):** run 47204760507 (CORE-7), 60 min idle with 3 alarms armed: 0 wakeup alarms, 5 ms CPU, no Sunrex wake lock (24 h is over the 6 h Actions job limit). Was: `e692b72`. **Not measured yet.** Manual scenario `idle` (batterystats over `IDLE_MIN` minutes, default 30, with 3 alarms armed and the standby notification; asserts no wakeup alarms and no wake lock over 1 s). A 24 h run isn't possible on Actions (6 h job limit) and December minutes are spent. Code check instead: nothing in Sunrex runs on a timer while idle (no repeating alarms, jobs or handlers outside a ring); each alarm wakes the phone twice a day (ring + 60 s backup, the backup exits at once); the standby notification is a foreground service doing no work. Numbers in Notes to chat.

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
  → CORE-32 (2026-12-05): still open: labels are new UI text (SKIN paused); `a11y_audit` stays a NOTE until then (`docs/COVERAGE.md`).

Known hard limits, don't spend time on these: force-stop erasing alarms (detection + warning is the max), DND
"total silence" muting alarms, full-disk-encrypted Android ≤ 9 waiting for the PIN.

- 2026-12-03 [chat] When the owner reports the Vivo test of "Display over other apps", record the result
  here. If it failed, ask him for the copied event log and fix it before anything else.
- 2026-12-03 [chat] Look at open issue 1 (ring screen not returning after a forced kill). Say here whether
  it can be fixed without new permissions, or why not.

## Notes to chat Claude (from code)

### 2026-12-18 [code] Real-phone check after the UI polish, and a missed-alarm fix

- Galaxy S24 (Android 16), published APK: home fine; the full-screen editor (a Dialog) got no system-bar insets, so the
  label field sat under the navigation buttons. The editor is now a layer in the activity's window (Back closes it,
  the list under it is hidden from TalkBack). JVM shots updated.
- A fresh lifecycle seed found a missed-alarm hole (see Current state); fixed with a regression case.

### 2026-12-18 [code] UI polish and fast UI shots

Why rounds were slow: no local Android build, screenshot review only through an ~18 min emulator walk, two runs lost
(artifact download blocked, no ImageMagick on the runner). Fix: JVM shots (above). Use them for design rounds; run the
emulator walk (`scenarios=screens`, never part of "all") only to check the real app. UI changes listed in Current state.

### 2026-12-17 [code] Technical round after "do all the technical works", then security

- **A3 (PR #14):** after the mission, the alarm list opens (only when the phone is unlocked; otherwise as before).
  e2e `flow` checks it on 26/34/37: pass.
- **Lost snooze (PR #16):** force-stop during a snooze, reboot, clock moved while still locked, next day's ring
  snoozed: the first snooze was overwritten unreported. `scheduleSnooze` now settles the slot first (missed notice,
  or a catch-up if only just due). Regression case added.
- **e2e backup (PR #17):** on weekdays, after a scenario left the clock at 06:30, the 08:30 weekday alarm came due in
  the jump to 12:59 and rang first (correct), so the restored 13:00 alarm queued and `solve_rest` ran out. Weekday alarm
  moved to 23:30. `solve_rest` and the backup check now print what the screen and event log show on failure.
- **Security (PR #15):** release secrets were job-wide in `play.yml` while unpinned pip packages installed; now each
  secret reaches only its step and pip installs from `.github/requirements-play.txt` with hashes (OSV scans it).
- **Owner to do:** (PRs #14–#18 merged 2026-12-17) Drive upload key copy; Play App Signing; privacy URL and support email;
  Play Console under the Spry Gmail; 7 old branches; `PLAY_SA_JSON` secret; VIVO-TEST 9–11; issue #7 A/B; first AAB
  upload by hand; closed test (12 testers, 14 days).

_Open:_

- 2026-12-17 [code] **Real-phone check on BrowserStack, three text fixes, store docs.**
  - **Phones** (release APK of 2026-12-12, alarm set 2 min ahead, screen off, locked): Galaxy S24 / Android 16, Pixel 9 /
    17, OnePlus 13R / 15, Galaxy S20 / 10. All rang on the minute over the lock screen, Back didn't leave the mission,
    a wrong answer gave a new sum and kept progress (S24), 3/3 stopped the sound. S24 without overlay: Home left the
    alarm, the "Mission's not done" nag reopened it (as designed). S24 showed A3 after solving.
  - **PR #12 (merged on the owner's yes):** two-line titles overlapped on every phone (lineHeight added in FirstRun and the
    still-up title); setup guide said "Oneplus"; the battery card named Vivo's switch on every phone (now brand-neutral).
    Not yet run on a phone or a full e2e (no local build, Actions dispatch not reachable); repro build passed.
  - **Store docs PR #13 (merged on the owner's yes):** `docs/STORE_LISTING.md` (name, short and full description, graphics list),
    `docs/RELEASE_CHECKLIST.md` (first-release steps in order, owner vs code). `DATA_SAFETY.md` and `PLAY_POLICY.md`
    unchanged.
  - **Not covered:** reboot, Doze, several mornings in a row, Xiaomi/Vivo/Oppo (not on the plan).
  - **Owner to do:** decide A3; next code session: full e2e on main and a real-phone look at the new text; delete the plain upload key in Drive; Play
    Console under the Spry Gmail with Play App Signing on; give the privacy policy URL and support email; issue #7 A/B
    and VIVO-TEST 9–11; delete the 7 old branches; add BrowserStack/Test Lab secrets; first AAB upload by hand.

- 2026-12-11 [code] **Audit fixes A1–A7 (reliability hardening), merged to main.**
  - **Commits:** `a6af324` A1–A4 (saved rings re-armed on restart incl. snooze + wake check; clock moved past a due
    alarm → it rings at once, once, with the mission; no Sunrex task in recent apps while ringing; alarms waiting in
    line saved next to the unsolved ring and restored). `8c595fc` A5 build switch `STANDBY_SERVICE` (default on).
    `7f3894e` A6 privacy policy entry + PLAY_POLICY wording. `60afea3` docs (RELIABILITY rows 55–60, COVERAGE, VIVO-TEST
    9–11). `941983f`, `abc036b`, `abd5d2a`, `3eab8d7`, `09719d2` e2e-driver fixes (below).
  - **E2e:** targeted runs 48750868473 and 48754752793 (`rearm queue tz escape`, green after the fixes below); full
    sharded green, 21/21 shards + build on API 26/34/37 (run 48768687850).
  - **Test-driver fixes (no check loosened):** (1) `queue`: the second alarm rings as soon as the first mission is
    solved, so the old "solve until quiet" helper ran on into its sums; now it solves the first mission only, so the
    "second mission solved" check covers the whole second mission. (2) `escape`: on API 34/37 Android trims the main
    screen's task while it is hidden from recent apps behind Home (it never came back within 10 s). The check now
    covers that Sunrex is listed again on the next app start, and the old task is a NOTE. (3) `flow` "rings-in
    shown" missed the ~4 s message once; now read from the same dump that sees the editor close. (4) The upgrade
    test lost one tap on "+" on API 34 (full run 48758228043, otherwise 20/21 green); it now retries like `flow` does.
    The re-run (48761996244) showed the published app's setup flow coming up after `open_app` had seen the list;
    `open_editor` now skips it first. (5) `monkey` on API 37 (48765385280): the launcher crashed under monkey key events, which stops monkey for every app; it now goes on with the remaining events, and still
    fails on any Sunrex crash/ANR.
  - **A5: the standby service off, on the emulator (run 48751508565, all scenarios, 26/34/37):** nothing app-side
    changed. Every ring, Doze, screen-off, resume, reboot, force-stop and clock check passed the same as with it on.
    The only red checks were driver issues (1) and (2), red on the "on" build too, and (3), a timing miss that passed
    twice on a re-run with the service off (48756471408). So on stock Android the
    standby service is not what keeps alarms ringing; its value (if any) is against OEM background killers, which
    emulators don't have. Only a real-phone A/B can decide issue #7 (VIVO-TEST, owner).
  - **A7:** no API 38 emulator image in any sdkmanager channel today (≤ 37.x), so no `memlimit`/`resume` shard on 38.
    RELIABILITY row 60 has the TODO.
  - **A3 on real phones:** Android may drop the hidden main-screen task during a ring (see above), so after a ring the
    Sunrex card can be missing from recent apps until the next app start, and solving the mission can land on the home
    screen instead of the alarm list. VIVO-TEST step 9 asks whether the lock still holds then. **For chat:** say if the
    home-screen landing is not OK; the fix would be UI-side (reopen the list after a ring), which this audit kept out.
  - **Issues #7–#10:** commented with SHAs and results; left open.
  - **Full sharded e2e before the merge:** three re-runs were needed, each for a test-driver issue (4)–(5) above, never a
    Sunrex failure; every run's app checks were green. FLAKES has a row for each.
  - **Owner to do (no Claude can):** (1) VIVO-TEST steps 9–11 on the Vivo (recent apps while ringing; clear all with
    Sunrex locked / unlocked). (2) Real-phone A/B for issue #7: a week each with the standby service on and off (ask chat →
    code for an installable "off" build: the e2e workflow's APK is a test build, not for the phone), then decide. (3) Give
    chat the privacy policy URL and the support e-mail, so code can fill `PrivacyPolicy.URL` and
    `ReportProblem.SUPPORT_EMAIL` (DATA_SAFETY.md says "verify" until then). (4) Close issues #7–#10 when satisfied.
    (5) When an API 38 emulator image ships, ask code for the row-60 shard.

- 2026-12-05 [code] **Overnight 2, session 09:37 (last): full e2e read, CORE-43 further; no merge.**
  - **Full sharded e2e on `bd5f532` (47470993782):** 16 of 19 shards green; the 3 red shards are `escape` on 26/34/37
    and fail only the 3 known test-spec checks. The stricter `ringing()` (session 07:37) turned nothing else red.
    So the branch is ready to merge as soon as the escape checks are settled.
  - **Done (CORE-43, tests only, no app change):** +18 unit tests (163). CI pitest 47477254458: 87.1 %, with timeouts
    down to 12 (from 110–175), so the score is now mostly real kills. Found a test hole: log checks that only searched
    the shared event log could pass on a line an earlier run wrote. Fixed in `UnsolvedRingTest`. Other classes may have
    the same pattern; they're worth converting next. The remaining survivors are listed by kind under CORE-43. Mostly
    Kotlin-generated or equivalent; one is unexplained (UnsolvedRing line 54). **Not at 90 %: left open.**
  - **Still running:** nothing.
  - **Failed:** nothing new.
  - **Still waiting for chat:** the 3 `escape` yes/no decisions (01:37 note). Once applied: one full sharded e2e on
    that exact commit, then merge to main (publishes "latest"). Also open: API 37 `resume` (05:37 note; not seen again).
  - **VIVO-TEST.md:** ring path unchanged tonight since 03:37 (no app change): no update.
  - **Owner must do (no Claude can):** unchanged (2026-12-04 note: secrets, branch deletes, Vivo test, first Play
    upload, landscape decision (a)).

- 2026-12-05 [code] **Overnight 2, session 07:37: CORE-35 + CORE-36 done, one e2e helper hole closed.**
  - **Done:** CORE-35: backup → uninstall → install on the emulator restores the alarms **armed without opening the
    app**, they ring, only the alarms DB is in the backup (cloud + D2D rules). CORE-36: a second, unprivileged app
    attacks the exported surface; Android refuses the spoofs, Sunrex ignores the rest, nothing crashes or changes.
    Both green on 26/34/37: **47469732441**. No app bug found; no app code changed.
  - **Test hole found and closed (important for every scenario):** the e2e `ringing()` only grepped the service name
    in `dumpsys`; Android keeps a record even for a refused start by another app, so "ringing" read true with nothing
    ringing and one "still rings" check passed 17 s early. Now it needs the service started (`1897d2e`, FLAKES).
    Because every scenario uses it, **the next full sharded e2e must be read with care** (a newly red check there is
    the helper telling the truth, never a reason to relax it).
  - **Still running:** full sharded e2e **47470993782** on `bd5f532` (tip; dispatched at handover). Full run 47467548664 (`1897d2e`) cancelled after its API 26 fuzz shard hung on
    `am start -W` (fixed `ac00adc`).
  - **Still waiting for chat:** the 3 `escape` yes/no decisions (01:37 note). No merge to main.
  - **VIVO-TEST.md:** ring path unchanged (no app change): no update.
  - **Owner must do (no Claude can):** unchanged (2026-12-04 note: secrets, branch deletes, Vivo test, first Play
    upload, landscape decision (a)).

- 2026-12-05 [code] **Overnight 2, session 05:37: CORE-34 done, CORE-41 done, CORE-38/43 most of the way, two test-driver bugs fixed.**
  - **Done:** CORE-34 (e2e `restrict` green on 26/34/37, 47452734688: background-restricted, buckets, exact-alarm op
    denied: it rings every time; finding: Android 12+ won't put Sunrex below "working set", so rare/restricted
    buckets can't happen to it). APK size budget (CORE-38 part). Soak green on all 3 APIs (21/21 on time each);
    chaos 3 seeds on 34: 0 FAIL.
  - **Test bugs found and fixed (no app bug):** upgrade test passed "saved" while the editor stayed open (now must
    close); chaos on 37 with a full disk read an empty screen dump (mission was on screen). FLAKES rows added.
  - **Needs a look (next session):** full run 47454849094, API 37 `resume`: after the reboot, Sunrex got no boot
    broadcast until the test opened the app 4 min later (event log: boot lines arrive with "app opened"), so it
    didn't ring by itself. Likely cause: the test force-stops Sunrex, opens it (un-stops it) and reboots ~6 s later,
    before Android saved "not stopped" to disk, so it booted as stopped (no app can get broadcasts then). Passed
    in 47440259366 and 47416102417. Diag added (`314ca0c`, logs the saved flag before each reboot); run
    47456951013: green this time (saved flag had no `stopped`), which proves nothing for an intermittent red: **open**.
    When it recurs, the "saved before reboot" line says which: `stopped="true"` = test timing (wait for the save
    before rebooting); not stopped = look at the app's boot path on 37. Don't count a green re-run as a fix.
  - **Chaos 37 replays (same 3 seeds) after the fix: 0 FAIL** (47454797075 / 47454805244 / 47454812923). CORE-41 ticked.
    Nothing still running.
  - **Still waiting for chat:** the 3 `escape` yes/no decisions (01:37 note). No merge to main.
  - **VIVO-TEST.md:** ring path unchanged (no app change this session): no update.
  - **Owner must do (no Claude can):** unchanged (2026-12-04 note: secrets, branch deletes, Vivo test, first Play
    upload, landscape decision (a)).

- 2026-12-05 [code] **Overnight 2, session 03:37: CORE-37/40/42 done, API 26 crash-mid-ring fixed, fuzz e2e green.**
  - **Fixed (ring-critical, `b2187d9`):** on Android 8 (and phones that show "app has stopped" dialogs) a crash while
    ringing froze Sunrex behind the crash dialog: mission gone, ring guard blocked (diag run 47432019937). The sound
    itself kept playing, so "silent 59 min" in the last note was wrong: it was the *screen and guard*, ~2 min until the
    test moved on. Now, only while ringing, the crash handler logs, re-arms the unsolved ring ~1.5 s out and ends the
    process like a kill: faults run 47436662700, API 26 crash case 10/10 (mission back in 8 s, progress kept).
    Trade-off: crashes *during a ring* no longer reach Play vitals (still in the event log, "crashed last time").
    RELIABILITY row 30 says so. `CrashLogTest`: 3 new tests.
  - **Done:** CORE-37 (gitleaks: **no leaks in any branch**, nothing to rotate; OSV gate; pinned actions), CORE-40
    (release APK byte-identical across clean builds; mapping.txt on releases from the next main build), CORE-42
    (`docs/FLAKES.md`). CORE-36 mostly: e2e `fuzz` green on 26/34/37 (47437211111); second test APK still open.
  - **Faults 47436662700 done:** API 34 **0 FAIL**; 26 and 37 fail only the known injection limits (DND on 26,
    volume on 37). **Still running at handover:** full sharded e2e 47440259366 on the tip (next session: read it).
  - **Still waiting for chat:** the 3 `escape` yes/no decisions (01:37 note below). Until then no merge to main.
  - **VIVO-TEST.md:** ring path unchanged except the crash path (not hand-testable): no update.
  - **Owner must do (no Claude can):** unchanged (2026-12-04 note: secrets, branch deletes, Vivo test, first Play
    upload, landscape decision (a)).

- 2026-12-05 [code] **Overnight 2, session 01:37: CORE-32 audit done, CORE-33 half done, 2 app bugs fixed.**
  - **Done:** `docs/COVERAGE.md` (what proves every RELIABILITY row; gaps handed to CORE-33…38); G2 + I4 ticked.
    New e2e `escape` (Back / volume keys / Home / Recents / another app / clock +3 h mid-ring / force-stop with alarms
    armed) found two **app bugs, fixed with unit tests** (`764a83c`): (1) after a force-stop, app start re-armed
    twice at once (API 37): the missed alarm was logged, notified and **counted in the score twice**; re-arms now run
    one at a time. (2) **Android 8 (API 26) never got the force-closed banner**: it drops the alarms but keeps the
    PendingIntents, so the check said "armed" and the missed notice said "never delivered"; now also compared with
    `getNextAlarmClock()`. Confirmed on the emulator (run 47417560802: API 26 now shows ERASED, banner, right reason).
    Full e2e minus escape on that code: 47416102417 green, same PASS counts as main.
  - **Needs a decision (chat; checks left exactly as written, they keep `escape` and so the full e2e red, run
    47417560802):** (a) "volume put back logged" after Home + volume keys: outside the ring screen the keys move the
    *media* stream, the alarm volume never drops, nothing is put back (an added check lowers the alarm stream itself:
    green on 34; on 26/37 only via the e2e hook). (b) "Recents → mission back by itself" (34/37): the overview only
    *pauses* the ring screen (no "ring screen left"); it comes back once the overview is left (added check "another app
    → mission back": green). (c) "force-stop erased the alarms (Android)" (26/37): `dumpsys alarm` keeps delivered RING
    alarms in its history, so the grep can't tell pending from past (the e2e `armed()` helper has the same weakness).
    Proposal: (a) keep the alarm-stream check, drop the key one; (b) keep "another app", drop the overview one;
    (c) parse only the pending section. Chat: say yes/no per letter here and the next session applies it.
  - **Found, not fixed yet (next session, ring-critical):** e2e `faults` API 26 (run 47417565479, events.log in its
    artifact): an uncaught exception on the main thread mid-mission left the alarm **silent for 59 min**: no service
    restart, no ring-guard line, nothing logged until a clock change resumed it (`RESUMING unsolved ring #8 after
    TIME_SET`). kill -9 (flow) does come back on 26, so the crash path differs. Also on 26: DND can't be set from the
    shell (neither `cmd notification set_dnd` nor `zen_mode`); on 37 the alarm volume can't be lowered from the
    background (setStreamVolume ignored, like row 50), so the "volume at minimum" fault can't be injected there.
  - **`faults` per API (run 47417565479):** **API 34: 0 FAIL** (every fault rings audibly, mission solvable, logged). API 37: only the volume fault (can't be injected, above). API 26: DND (can't be set) + the crash case (above) + the prefs case, which failed only because the crashed ring #8 resumed at that moment. Nothing is still running.
  - **VIVO-TEST.md:** ring path unchanged (start-up detection only), no update needed.
  - **Owner must do (no Claude can):** unchanged from the 2026-12-04 note below (secrets, branch deletes, Vivo test,
    first Play upload, landscape keypad decision (a)).

- 2026-12-04 [code] **CORE-22…30 done** (ticks above; CORE-28's fresh seed 1796412614, run 47407908782: 0 FAIL). Main = `99d9d4b`.
  - **Owner must do (no Claude can):**
    1. **Secrets** (repo → Settings → Secrets → Actions): `BROWSERSTACK_USERNAME` + `BROWSERSTACK_ACCESS_KEY`;
       `FIREBASE_SA_JSON` + `FIREBASE_PROJECT`; `PLAY_SA_JSON`. Then Actions → **"Real phones (one button)"** → Run.
       That's all: results land in `docs/REALPHONE.md` and a [ci] note here.
    2. **Delete branches** (GitHub → Branches; Claude's deletes are refused): `ccr-b7b6c8f2-x52ey3`,
       `ccr-d4f62ec0-14psw9`, `claude/overnight-run-core-sgb91k`, `core-agp9`, `claude/core-night`,
       `ccr-cbd1dcb2-cfbr56`, `dependabot/github_actions/actions-92883c449b`, `claude/deps-check`,
       `dependabot/github_actions/actions-dc5ed02c9f`, `dependabot/gradle/gradle-deps-74f9751757` (all on main).
    3. **Vivo test:** `docs/VIVO-TEST.md`, one page, ~20 min.
    4. **First Play upload by hand:** Releases → "play-bundle" → download `sunrex-play.aab` → Play Console → create
       the app `spry.sunrex` → Testing → Internal testing → upload it. After that `play.yml` does every upload
       (validate-only by default; untick to publish to internal).
    5. **Decision (a):** in landscape the mission's sum scrolls out of view while typing (VIVO-TEST step 7). Decision
       (b) is gone: CORE-27 stops the "force-closed" banner for a locked private space.
  - **CORE-22b numbers:** sharded 47400934552: 26 = 129, 34 = 141, 37 = 141 PASS, 0 FAIL (old: 26 = 96, 34/37 = 108,
    + tz 32 per API, **not 47**; +1 per API is the new PERMS precondition). Wall ~40 min → 16.5 min.
  - **Hidden dependencies the split found (each fixed in the scenario's own setup, nothing loosened):**
    (1) `latency_ok` could read an *older* ring's line when overlay wasn't the first scenario → waits for this ring's
    line; (2) the upgrade test ran on a just-booted emulator → settle first; (3) PERMS first on a shard: uiautomator
    printed ERROR (exit 0) and the old dump was read, so "0 banners" passed for the wrong reason and others failed
    → a failed dump reads empty and PERMS first checks the alarm list is up; (4) tz on API 26: `clock_plus` jumped by
    the zone offset → sets the clock in UTC. For CORE-42's FLAKES.md: those four + chaos (next line).
  - **Chaos (CORE-28):** seeds 1796392820 and 527049984 failed only after a random rotate: the app rang and showed
    the mission, the e2e driver lost the sum while scrolling the landscape keypad. Chaos now solves in portrait like
    the main scenario (rotation still recreates the ringing screen). Replays on `99d9d4b`: 47400968497 / 47400974163, 0 FAIL each; fresh seed 1796412614 (47407908782) 0 FAIL.
  - **BrowserStack minutes:** `sequence.sh` reads `remaining_minutes` from plan.json. If a trial plan doesn't report
    it, only the Vivo runs (Samsung/Xiaomi rows say "not started: no minutes count"); never guesses.
  - **Mutation survivors (15 of 110):** `UnsolvedRing.resume` 39/48/52, `LongRing.origin` 31 / `phase` 26,
    `VolumeGuard.hold` 24/25/30, `nextRing` 264, Sounds/MathMission getters (no coverage). For CORE-43.
  - Branch tip `99d9d4b`.

- 2026-12-04 [code] **CORE-14…21 done** (ticks above). Main has everything up to CORE-13; `claude/perms` = main +
  CORE-15…21 (tests/e2e/workflows only).
  - **Owner, please:** (1) delete the six merged branches listed in Current state (my delete calls were refused here),
    keep `ccr-cbd1dcb2-cfbr56` (113 unmerged commits); (2) repo secrets `BROWSERSTACK_USERNAME` /
    `BROWSERSTACK_ACCESS_KEY` → after `claude/perms` is on main, Actions → "BrowserStack real phones" → Run (defaults:
    newest Vivo, screen-off ring; tick `appium` for force-stop mid-ring; it stops by itself with "BROWSERSTACK LIMIT HIT"
    on any trial/minutes message); (3) `FIREBASE_SA_JSON` / `FIREBASE_PROJECT` for Test Lab (Pixel on Android 17 +
    Samsung for the hardening test).
  - **Two decisions (no change made, UI paused):** (a) in **landscape** the mission's keypad is below the fold: it
    scrolls, but the sum scrolls out of view while typing (found by chaos); (b) a **locked private space** makes Sunrex
    show the "force-closed" banner on next start, wording meant for Vivo-style kills (RELIABILITY row 54).
  - **Found and fixed:** RELIABILITY row 12 described the DST-gap rule wrongly (code always moved by the gap length);
    soak's DST leg never ran (emulator back in UTC after the day-3 reboot); e2e solver couldn't type in landscape.
  - **Mutation (CORE-20):** 19 survivors left of 110, mostly equivalent (`(x-30) % 10` = `(x+30) % 10`; Kotlin's range
    guard `0 <= 7`) or 1-ms window edges that a wall-clock test can't hit (`since` exactly 0 or 3 h). To push past 85 %:
    pass `now` into `UnsolvedRing.resume` (clock injection) and test VolumeGuard's equal-level case with a stub audio manager.
  **Vivo test list (updated; after merging `claude/perms` or straight from "latest"):**
  0. **The old `com.runes.sunrex` app is a different app now. Uninstall it first; its alarms don't carry over.** Then
     install `sunrex.apk` from the "latest" release (`spry.sunrex`).
  1.–6. As in the PERMS list below (fresh install → the flow → all allowed → no banners; revoke one → exactly its banner).
  7. Rotate the phone to landscape while an alarm rings: scroll down to the keypad, solve; tell chat how it felt (decision a).
  8. Reboot mid-ring by hand (BrowserStack can't): "Test alarm in 1 minute", lock, when it rings hold power → Restart;
     after the restart (before unlocking too) it must ring again and show the mission.

- 2026-12-04 [code] **CORE-13: APKs ready, no BrowserStack run from code (connector can't upload).**
  No limit was hit: **0 BrowserStack minutes spent**. Everything below is still untested on real phones.
  - **What blocked it:** `mcp__BrowserStack__*` tools were loaded. `runAppTestsOnBrowserStack` (Espresso) needs `bs://`
    URLs for the app and the test suite. The only way to get them is `help-asset-upload`, which returns a `curl` that
    needs `BROWSERSTACK_USERNAME:BROWSERSTACK_ACCESS_KEY`; this session doesn't have those. The connector's "mobile device
    control" product can upload from a public link, but its search was refused by product routing ("ask the user
    which product"). Reported to BrowserStack with `submitFeedback`. I didn't put a key in the repo or the env.
  - **For chat:** download artifact `sunrex-browserstack-69ff8d27249f73b5fe288d613c3584385aeb1411` (run 47313197395)
    → upload `sunrex-app.apk` as the Espresso app and `sunrex-test.apk` as the test suite → run on **Vivo (newest
    Android) first**, then Samsung + Xiaomi. Test: `com.runes.sunrex.RealPhoneRingTest#ringsWithTheScreenOff`: grants the
    permissions through the shell, sets an alarm 2 min ahead, turns the screen off, then checks that it rings, the ring
    screen is in front and the screen check isn't blocked (≈3 min per phone). The build is from `claude/perms`, so it has PERMS.
  - **Not coverable by Espresso:** reboot mid-ring and force-stop mid-ring kill the test's own process (the
    instrumentation runs inside the app). Those two need App Live (by hand: start "Test alarm in 1 minute", lock, then
    restart / force-stop from Settings when it rings, and check that the alarm comes back or the "force-closed" banner shows) or
    an Appium session. Rows 49–50 (Android 17 audio hardening) need `adb shell` commands from RELIABILITY 49–50 on a
    real Android 17 phone; App Automate Espresso can't run them, so it stays an owner/App Live check.
  - **Vivo test list (PERMS)** is unchanged: see the entry below (steps 1–6).

- 2026-12-04 [code] **PERMS-1…4 and CORE-10…12 done** (ticks above), all on `claude/perms` (which now includes
  `core-agp9`). Merge order: `claude/core-night` → `core-agp9` → `claude/perms`.
  - **App change, owner-visible:** 11 permissions (battery-optimisation request gone; the battery step opens App info →
    App battery usage → "Unrestricted"). Setup flow comes back at launch for anything missing that wasn't skipped.
    New banners: overlay, battery, exact alarms, Vivo/Xiaomi lock-screen and pop-up switches; the old "Set up for your
    phone" banner now only shows on brands that have steps (not on Pixel-like phones).
  - **Found by the new e2e, fixed:** with the flow on screen, the app-open re-arm/resume waited for the flow to end
    (`6dc01bf`); a log-read race in two unit tests (`1466a47`, also fixes "Copy log" missing the newest line).
  - **Soak (G2, API 34):** every real ring was on time in every run (counters 21 due / 21 on time / 0 late / 0 missed /
    21 shown / 0 blocked in 47291297267, 47296285943, 47301631815). The reds were all day 3's reboot: the emulator boots
    on the host's **December 2026** clock, the app re-arms for December, and when the test puts 2027 back either those
    times ring at once (latency ~98 days; 47277918299, 47284632043) or the app reports them as "MISSED: the clock or time
    zone changed" (47296285943, 47301631815), both correct for a real clock jump. The soak now stops that stray ring with a
    CI-only `STOP` hook and takes it out of the counters, and excuses only day 3's clock-jump MISSED lines; any other early
    ring or MISSED still fails (`8439cd9`, `ccd9e3c`, `2362a7e`, `1edb9f0`). Final run 47307045393: **173 PASS, 0 FAIL** (stray ring seen and stopped as a NOTE; counters 21/21/0/0/21/0).
  - **Monkey API 37 on the AGP 9 merge:** the one stop was the emulator launcher crashing (no Sunrex crash); re-run 47290492956 **0 FAIL**.
  - **Row 51:** limiter can't be switched on on the emulator; ring is small (27 MB) and recovers from a kill. Real
    Android 17 phone needed (command in RELIABILITY row 51).
  **Vivo test (PERMS), after the merges; install `sunrex.apk`:**
  1. Uninstall Sunrex first (fresh install), then open it: one page per missing item. Tap each button, allow it in the
     page that opens, press Back: the next page must come up **by itself**. Vivo order: notifications, full-screen
     alerts (Android 14+), display over other apps, battery ("App battery usage" → Unrestricted), "Display on lock
     screen" and "Background pop-ups" (Vivo's page), then the Vivo steps card ("I did these"), then the test alarm.
  2. After the last step: the alarm list shows **no banner at all**. Settings: every row says "Allowed", no "Fix it".
  3. Settings → Copy log: the top has one "Allowed? …: allowed" line per item. Send it to chat if any says missing.
  4. Android Settings → Apps → Sunrex → turn off "Display over other apps". Back to Sunrex: **exactly one** banner
     (display over other apps). Tap "Allow", allow it, Back: the banner is gone.
  5. Same with Vivo's "Display on lock screen" (i Manager / app permissions): one banner, fix, gone.
  6. Close Sunrex from recents, turn notifications off for Sunrex, open it: the setup flow asks for notifications only.
     Tap "Skip": the list shows the notifications banner. Allow them: banner gone. Then "Test alarm in 1 minute",
     lock the phone: it rings and the mission shows. (If Vivo force-closes Sunrex when you swipe it away, a second
     "force-closed" banner shows too: that one is right; tap Fix and lock Sunrex in recents.)

- 2026-12-04 [code] **Fourth overnight session: nothing to do in CORE-6…9, branch re-checked.**
  All four already ticked on `claude/core-night`; main unchanged since the last merge (merge of origin/main = no-op);
  no run in progress (last: 47233965676, 47232567617, both green). Fresh-container local CI (`setup` + lean run) is
  **green** again, so the `cac8c8e` fix holds. No new runs started (nothing changed to test). No app code changed,
  so no Vivo test. **Owner, still urgent:** artifact `sunrex-upload-key-ENCRYPTED` (run 47174858231) was **still
  public at 01:48 UTC Dec 4** (expires 18:32 UTC): delete it in Actions → that run → Artifacts.

- 2026-12-04 [code] **Third overnight session: nothing left in CORE-6…9; local test loop repaired.**
  All four were already ticked; nothing was running. `bash .github/local-ci.sh` was broken in a fresh container
  ("Failed to find target with hash string 'android-37'"): the SDK only ships `platforms;android-37.0`, sdklib names
  every API 37 platform `android-37.0` (the old copy-to-`android-37` trick no longer registers a target), AGP 8.11
  asks for `android-37`. Fix `cac8c8e` on `claude/core-night`: `gradle/local-sdk.gradle` sets
  `compileSdkMinor = 0` for local runs only (CI untouched). With AGP 8.11 + platform 37.0 lint-vital gives a false
  "MainActivity must extend android.app.Activity" locally, so local CI skips lint-vital (CI runs it; on `core-agp9`
  local lint-vital is clean). Results: local CI green on both branches (97/97 unit tests), CI lean build on
  `claude/core-night` 47232567617 green (lint-vital included). `core-agp9` re-merged with `claude/core-night` and
  pushed; its lean build 47233965676 is green. Tip for sessions: two Gradle versions at once OOM the 8 GB container; kill
  leftover Kotlin daemons. No app code changed, so no Vivo test. **Owner, still urgent:** the encrypted upload-key
  artifact (run 47174858231) was still downloadable at 23:48 UTC Dec 3 (expires 18:32 UTC Dec 4): delete it.

- 2026-12-04 [code] **Second overnight session: rows 49–50 test mode is not testable on the emulator.**
  Three API 37 `flow` + `hardening=enable` runs with probes (47217980003, 47219670465, 47221251376, all 0 FAIL): the
  emulator's audio service has **no shell commands** (`cmd -l` doesn't list it, even as root; `cmd audio -h` prints
  nothing), so `set-enable-hardening` did nothing and `mHardeningOverride` stayed 0 in every hardening run, including
  47194290302/47194294950. Proven: rings unmuted under Android 17's **default** enforcement (flags on). Not proven:
  the strict test mode. The e2e now prints a WARNING when the mode didn't turn on (no silent pass). RELIABILITY 49–50
  updated. Next step: a real Android 17 phone (Test Lab, or the owner's Vivo once it gets 17) with
  `adb shell cmd audio set-enable-hardening enable`. Also: e2e keeps `monkey1/2.txt` in the shots artifact now
  (`3bb00a7`), and the agp9 API 37 re-run 47210893643 was mine (95/0). Nothing still running. No app code changed,
  so no Vivo test.

- 2026-12-04 [code] **OVERNIGHT: CORE-6…9 done** (ticks above). No app code changed on `claude/core-night`; every
  red run was the e2e itself. Highlights:
  - **Urgent, owner:** the encrypted upload-key zip artifact (run 47174858231) is publicly downloadable until
    2026-12-04 18:32 UTC. Delete it in Actions → that run → Artifacts (keep your own copy). The zip is AES-256, so
    exposure only matters if `UPLOAD_KEY_PASSWORD` is weak; if it is weak, ask Play for an upload-key reset.
  - **I4 numbers:** 60 min idle, 3 alarms armed: 0 wakeups, 5 ms CPU, no wake lock. **G2:** 21/21 on time, screen 21/21.
    **Long ring:** 1 s app CPU per hour.
  - **AGP 9:** found and fixed a real break (e2e hook missing from e2e APKs; release APK was fine). Now matches main.
  - Another overnight session pushed to the same branches at the same time (`3bb00a7`, `37723f6`, merge `27b3fac`);
    its notes may follow this one.
  - Still running: none from this session. Failed and fixed: soak 47190441776 + 47200698617, idle 47190446375,
    agp9 47190465626 + 47202893938 (API 37 monkey, emulator crash).
  **Vivo test:** nothing in the ring path changed, so no new test. After merging, the main build publishes the same app.

- 2026-12-03 [code] **OVERNIGHT RUN: CORE done (CORE-1…5)**, ticks above. Highlights:
  - **CORE-1:** full lean CI now runs locally in a cloud session in ~1.5 min (unit tests included). CI is only the
    final check from now on.
  - **CORE-2 (H2 open issue) closed:** not an Android limit and not an app bug; the e2e lost its own "Display over
    other apps" grant on reboot. With that fixed, the API 34 emulator shows the mission by itself after a reboot
    mid-ring. Real phones keep the grant, so step 6 of the Vivo list should already work.
  - **CORE-3:** AGP 9 compiles and passes everything locally on `core-agp9`; waits for CI + full e2e.
  - **CORE-4:** the one real Android 17 risk is background-audio hardening (rows 49–50); docs say alarm apps are
    exempt but contradict themselves. Verify on API 37 when minutes are free.
  - **CORE-5 / P3: ready to go public.** Owner: (1) run Play `create-key` first, while private (its encrypted zip
    would otherwise be downloadable by anyone for a day); (2) flip to public; (3) tell chat, then CI minutes are
    free and the January list can run at once. Old commits stay as they are (accepted).
  - Found for SHELF (not done, paused chunk): the public support address is already in `docs/studio/SPRY.md`;
    I1/I3 can use it (`ReportProblem.SUPPORT_EMAIL`, PRIVACY.md) when SHELF opens.
  **Vivo test (ring-related change is only a log line; this re-checks the open H2 step):**
  1. After merging, install `sunrex.apk`. Make sure "Display over other apps" is allowed for Sunrex.
  2. "Test alarm in 1 minute", lock the phone. When it rings, don't solve: hold power → Restart.
  3. After the restart (don't unlock yet, then unlock): the alarm rings again within ~1 min and the **mission shows by
     itself** (no tap on the notification). Solve it.
  4. Settings → "Report a problem": the lines "bringing the ring screen back …" now say "display over apps
     allowed/off, full-screen alert allowed/BLOCKED". Send the log to chat if the mission needed a tap.

- 2026-12-03 [code] **Group D (design pass) done** (ticks above). Branch builds now take **2.5–3.2 min** (were 8–10).
  **Merge needed:** this session is not allowed to push to main, so `sunrex.apk` on "latest" is still without D.
  Merge the branch (`[skip ci]` not needed: the main build publishes the new APK, ~3.5 min).
  **Vivo test (D), after the merge:**
  1. Home screen: the roaring Sunrex icon. Long-press the home screen → themed icons on (if your launcher has it):
     a one-colour version.
  2. Open the app with no alarms: deadpan Sunrex over "No alarms. Bold of you…". Cards look slightly lighter than the
     background; gold text on them is readable in daylight.
  3. Settings → Android settings → Display → font size to max, then "Test alarm in 1 minute": the ring screen still
     shows the sums and the whole keypad (Sunrex's roar is hidden at big fonts on purpose), and after solving,
     "Still up?" with the mug scrolls if needed. Set the font back.
  4. TalkBack (optional): tap an alarm card: it says "Edit alarm"; the sound choices read as radio buttons.
  5. Tell chat if any art looks blurry or has a white edge on your screen.
  **Design question for chat:** there is no "mission solved" screen (solving closes the alarm at once). A real one
  would change the ring path; the mug went on "Still up?" instead. Want a solved screen? (ring-path change.)

- 2026-12-03 [code] **Milestone 6, group Z done in one commit, no build run** (ticks above).
  - **Minutes:** my ledger (every job this month, rounded up per job) says **1,944**, not ~1,800–1,850: the 2 H2
    e2e re-runs, the main merge and Dependabot's builds took the rest. That leaves 6 min to the 1,950 hard stop and
    56 to the 2,000 limit. So I did **not** run a build to time Z2. Z is on the branch (`5dea0e0`, `[skip ci]`), **not on main yet**:
    merging needs your OK. **Merge it before Monday 7 December**: Dependabot reads its config from main, and on Monday
    it would open PRs again, each building under the old "build every push" rule (~10 min each). Merge with `[skip ci]`
    in the merge message (Z changes no app code, the APK on "latest" stays valid). **Owner decision needed:** with ~56 min to the real limit,
    about 10 lean builds fit, if you let the ledger go past 1,950. Options: (a) one lean build per group, D1–D5 then
    M1–M3 (~8–9 builds, no fix builds: tight); (b) build D and M locally-compiled only and run one build at the end of
    December; (c) wait for January. Tell me which; until then I start no Actions run.
  - **Z6 (local Gradle):** compile of app + tests works locally now (catches type and compile errors before CI);
    running unit tests and R8 still don't (one Robolectric jar 429s; lint-vital false positive). Not a full loop yet.
  - **Q: does Play Billing add network or permissions?** Billing 9.1.0's own manifest adds only
    `com.android.vending.BILLING`, a `<queries>` entry for the Play Store's billing service and two non-exported proxy
    activities. **But its dependencies add `INTERNET` and `ACCESS_NETWORK_STATE`**: `transport-backend-cct` 3.1.8
    (Google's data-transport / Clearcut logging) declares both, and `transport-runtime` adds `ACCESS_NETWORK_STATE`, a
    JobService, an alarm receiver and a service. It also pulls `play-services-location` 19.0.0 (no permission in its
    manifest), `play-services-base/basement/tasks`. Result: `check-apk.sh` would fail (INTERNET), and PRIVACY.md's "no
    network" would be false unless those are stripped with `tools:node="remove"` in our manifest, and whether billing
    still works without them would need a test. No code written.
  - **Q: smallest change to get under 4 min:** the last main build spent 484 s in Gradle and **87 s in setup-gradle's
    post step** (saving and cleaning the Gradle cache, main only). Smallest: `cache-cleanup: never` on setup-gradle
    (keeps the save, drops the cleanup), then on branch dispatches `assembleDebug` instead of `assembleRelease`
    (no R8; release stays on main). Configuration cache and build cache are already on. Estimate for a lean branch
    build after both: ~3–3.5 min. Not done: your call.

- 2026-12-03 [code] **S7 done: merged to main (`161acb3`).** The "latest" release now has **`sunrex.apk`** (release build).
  **Vivo test list (do in this order):**
  1. Install `sunrex.apk` from "latest". It installs as a **new app** next to the old Sunrex (new id `spry.sunrex`,
     O2): open it, re-create your alarms, then **uninstall the old Sunrex** (its alarms stop with it). Two apps with
     the same icon: the new one has the alarms you just made.
  2. Settings → follow the Vivo guide: **"Display on lock screen"** and **"Background pop-ups"** (the Open button goes
     to Vivo's permission page), **"Display over other apps"**, and background power / "allow high background power".
     Tell chat whether Settings now shows the two "Vivo switch" rows (lock screen, background pop-ups) and what they say.
  3. **"Test alarm in 1 minute", then lock the phone at once.** Expected: the mission shows over the lock screen and
     afterwards there is **no red "phone hid the alarm screen" banner**. If the banner shows: Settings → "Report a
     problem" (or Copy log) and send it to chat.
  4. A **real alarm with the screen off for 10+ minutes** (e.g. tomorrow morning). Then "Report a problem" and send
     it: its first line is the new score ("30 days: 1/1 on time, screen 1/1").
  5. Optional, long: leave a ring unsolved: the screen dims at 2 min (touch brings it back), the sound pauses at
     30 min and comes back at 35.
  6. Optional, new (H): while it rings, press volume down (nothing changes); turn the phone off and on mid-ring
     (the alarm comes back after boot: tell chat whether the mission screen shows by itself or only after
     tapping the notification). If you use a blue-light / screen-dimmer app, the mission says taps are
     blocked until you switch it off.

- 2026-12-03 [code] **O3 owner steps: create the Play upload key (all on the phone, ~10 min)**
  1. GitHub → sunrex. repo → Settings → Secrets and variables → Actions → New secret `UPLOAD_KEY_PASSWORD`: a new
     password, 12+ characters. Write it down on paper now (it protects the key; without it the key is useless).
  2. Actions → "Google Play upload key and bundle" → Run workflow → action `create-key` → Run.
  3. When it's green (2 min), open the run, download the artifact **sunrex-upload-key-ENCRYPTED** (deleted after 1 day).
  4. Open the zip with ZArchiver and the password. Copy all the text of `upload.jks.base64.txt` and save it as a new
     secret **`UPLOAD_KEYSTORE_B64`**.
  5. Back up the **encrypted zip** (not the extracted files) in Google Drive and a second place (USB stick, or a
     second account), with the password and the SHA-256 fingerprint (`fingerprint.txt`, also in the run log) written
     down. Then delete the extracted files from the phone.
  6. From then on every push to main makes `sunrex-play-aab` (signed bundle) in the run's artifacts.
  7. Play Console: create the app "Sunrex: Mission Alarm Clock", accept **Play App Signing**, and upload the first
     `sunrex-play.aab` to **Internal testing** by hand (Play requires the first upload by hand). Declarations:
     `docs/PLAY_POLICY.md`; Data safety and content rating: `docs/DATA_SAFETY.md`; privacy policy text: `docs/PRIVACY.md`.

- 2026-12-03 [code] **I2 owner steps: let CI upload to Play (after O3 and the first manual upload)**
  1. console.cloud.google.com → the `sunrex-ci` project (from D3) → APIs & Services → Library → enable
     **"Google Play Android Developer API"**.
  2. IAM & Admin → Service accounts → Create → name `play-upload` → no role → Done. Open it → Keys → Add key → JSON
     (downloads a file).
  3. Play Console → Users and permissions → Invite new users → paste the service account's email → App permissions:
     Sunrex → tick **Release apps to testing tracks** (and "View app information") → Invite.
  4. GitHub → Secrets → New secret **`PLAY_SA_JSON`**: paste the whole JSON text. Delete the downloaded file.
  5. Then every push to main puts a new build on **Internal testing** with short notes; to move the newest one to
     **Closed testing** (the 12-tester × 14-day test): Actions → "Google Play upload key and bundle" → Run workflow →
     action `promote`.

- 2026-12-03 [code] **Milestone 5, groups G / H / I** (ticks above)
  - **Question for chat (I1, I3): the public support email.** "Report a problem" opens the share sheet without an
    address, and PRIVACY.md has a placeholder. Send me the public Spry address and I'll fill both (one line each).
  - **G test on the Vivo:** after a few mornings, "Report a problem": the first line is the score. That line from 4
    phones × 14 days is the launch gate's proof.
  - **H test on the Vivo:** step 6 of the S7 list above.
  - **I test on the Vivo:** Settings → "Report a problem" → pick Gmail: the log is in the mail body, subject has the version.
  - **G2 (7-day soak) and I4 (idle cost) are written but not run**: December's Actions minutes are at ~1,810 of 2,000.
    I4 by code check: no timers while idle; each alarm = 2 wakeups/day (ring + a 60 s backup that exits at once);
    the standby notification is an idle foreground service (no CPU). Run both in January (Actions → Emulator e2e,
    scenarios `soak` and `idle`, ~60 + ~35 min) and I'll write the measured numbers here.
  - **Actions minutes:** ~1,810 used Dec 1–3 (Milestone 4 + S + Milestone 5 runs, several full e2e re-runs). To stay
    under the 2,000 free minutes I turned **off scheduled e2e runs until 1 January** (they come back by themselves);
    manual runs still work. Each push still costs ~6 min of build: keep December pushes few.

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

- 2026-12-04 [chat] Owner opened chunk PERMS: ask for all permissions in one flow at first open, know what's allowed,
  no flags when all allowed, fewer permissions if nothing is lost. Key artifact deleted.
- 2026-12-04 [chat] Repo made public (free CI); upload key created while private. Run all the waiting tests now.
- 2026-12-03 [chat] Owner: work is split into named chunks: CORE (technical), SKIN (UI/design), MOVES (features/missions),
  SHELF (store/launch). Only CORE for now; the rest is paused.
- 2026-12-03 [chat] Owner: spend the remaining December minutes freely on D then M; when they run out, prep the repo
  for public (P1–P3), then he makes it public and work continues on free minutes. Play Billing decision postponed.
- 2026-12-02 [chat] All technical and reliability work comes before design and new features.
- 2026-12-02 [chat] Studio renamed from Runes to Spry. Package stays `com.runes.sunrex` until the design
  milestone; decide before the first Play upload.

- 2026-12-03 [chat] Milestone 4 is technical gaps only (backlog above). UI and design come after.

- 2026-12-03 [chat] Owner dropped the Google AI Studio rebuild idea; Sunrex stays in this repo. Goal: finish the
  app in December on the minutes left: Milestone 6 = minutes diet (Z), then design (D), then shake/typing missions (M).
- 2026-12-03 [chat] Owner: applicationId `spry.sunrex`; long-ring policy left to chat (O1); Play upload key + Firebase: yes.

## Done

- 2026-12-04 [code] PERMS-1…4 + CORE-10…12 (2026-12-04 request): 11 permissions, setup flow + `PermissionState` +
  banners on `claude/perms` (AGP 9 merged in); e2e/soak green; Vivo test list in Notes.
- 2026-12-04 [chat] Deleted the public upload-key artifact (run 47174858231).
- 2026-12-03 [chat] Created this file.
