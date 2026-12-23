# Handoff: chat Claude ⇄ Claude Code

A shared notebook so chat Claude (planning, on the owner's phone) and Claude Code (building, in cloud
sessions) can pass work to each other without the owner copying messages back and forth.

## Rules for both

- **Read this file at the start of every session**, after `claude.md` and `docs/CONTEXT.md`. Older requests and notes are in
  `docs/HANDOFF-archive.md`: search it when you need the story behind something, never read it whole (about 45 000 tokens).
- `python3 .github/sx.py status` shows what is true right now (CI, releases, issues, switches): don't retell it here.
- **Write before you stop.** End each session by updating "Current state" and adding a dated message below.
- Newest message at the top of its section. Date every entry (YYYY-MM-DD) and sign it **[chat]** or **[code]**.
- Mark a request done by moving it to "Done" with a one-line result, never by deleting it.
- Keep entries short: what, why, and what you need back. Long reasoning goes in commit messages or other docs.
- The owner's word beats anything in here. If he changes direction in chat, chat records it here first.
- Never write `[skip ci]`: docs-only pushes already skip the app build, and in a PR it lands in the squash message and skips main's CI.
- **Don't wait idle on CI** (owner wants speed, with no loss): while iterating, dispatch e2e with only the scenarios
  your change touches and keep working on the next item; the **full** e2e (all scenarios, all APIs) still runs once
  before every merge to main, unchanged.

## Current state (overwrite this section, don't append)

_Last updated 2026-12-23 by [code]. PR #40 is merged (`ad0604f`, versionCode 254, 1,986,685 bytes; full e2e 51185186311 green, one job on its second try). The owner now wants features: the list is `docs/FEATURES.md`._

- **Main:** PRs #28, #31, #32, #33, #34 (small-phone fixes, CI security, store graphics, docs). Every app PR passed the full e2e (API 26/34/37) on its tip; #34: 51071619345, the same files as main `759fd49`.
- **Release APK:** 1,976,696 bytes, budget 2,031,402: ~55 KB free (about three dino pictures). English-only library strings, no kotlin-reflect metadata.
- **Toolchain:** Compose BOM 2026.12, core-ktx 1.20, Kotlin 2.5, KSP 2.3.16, Gradle 9.9.4, `compileSdk` 37.1, `targetSdk` 37.
- **Fixed today:** solved sums were lost when a phone killed the app mid-mission (RELIABILITY 78, found by the weekly
  1 GB emulator run). That shard then passed 3 runs in a row (51033871044, 51033874742, 51033878914).
- **Also fixed (#34):** a ringtone from another app that never answers can't hold the ring silent (vibrates at once, built-in sound after 3 s;
  RELIABILITY 79); an impossible time from a damaged restore no longer crashes the app or stops the other alarms (80).
- **Release rehearsal (A13), 2026-12-22, main `759fd49`:** Android build #246 (51079197648) green and "latest" refreshed; Play bundle
  #35 (51079197669) green and `sunrex-play.aab` refreshed on "play-bundle" (versionCode 35); safety (51079197611) green.
- **The look (Dec 23, second round, branch `design/light-dark-trust`):** light and dark mode, one job per colour, the owner's roar icon, the
  ring screen as the icon come alive. Rules and hex values in `docs/BRAND.md`. Not yet seen on a real phone.
- **Trust (same branch):** one warning on Home instead of a wall, "Can I ring?", a measured test alarm, help by symptom, Settings as a short list.
- **New (Dec 23):** shake and memory missions, difficulty, sums as a way out, naps, undo delete, duplicate, snooze status, "Your mornings",
  "Still up?" per alarm, voice and icon shortcuts. Second batch: typing, "Surprise me", practice, "Going away?", quiet start, vibration switch,
  milestones. Database is version 5. Not yet seen on a real phone.
- **New today:** "Type the time instead" in the alarm editor; brand guide brought up to date; Samsung button opens
  "Never auto sleeping apps" (checked on a real S24); Honor's own shortcut.
- **Small phones (#34):** on a 569dp tall phone the last keypad row was off screen while ringing; now every key shows. Warnings no
  longer hide under the + button. `ui-shots` also renders a small phone with 200 % font.
- **CI security:** build jobs can't write to the repo and secrets reach only the steps that use them (zizmor: 8 high findings, now 0; it runs in
  `local-ci.sh ci`). `SECURITY.md` added.
- **CI:** every job asks Google's Maven Central mirror first (`settings.gradle.kts`), so 429s shouldn't turn it red.
- **Local CI:** `bash .github/local-ci.sh setup`, then `bash .github/local-ci.sh`. Lint-vital runs here too now, and sizes match CI's.
- **Real phones that rang:** S24, Pixel 9, OnePlus 13R, S20, Huawei Nova 11 SE, Galaxy M32. Today S24 and OnePlus 13R also rang
  with the standby service off.
- **Never tested on a real phone:** reboot, Doze, several mornings in a row, Xiaomi, Oppo, Android 18 (BrowserStack lists a
  Pixel 9 on the 18 beta but refuses to start it), and Vivo except the owner's.
- **Can't be done from a cloud session:** deleting branches (GitHub API answers 403).

### Waiting for the owner

1. Privacy page: 5 steps in `docs/RELEASE_CHECKLIST.md` section 2. Then give chat the address and the support email (closes #8).
2. Standby test, two nights on the Vivo: end of `docs/VIVO-TEST.md` (decides #7; options and a recommendation are on the issue).
3. VIVO-TEST steps 9 to 11.
4. The rest of Part B in `docs/HANDOFF-opus.md`: Drive key copy, Play Console account, first upload, testers.
5. ✅ GitHub switches, all on (checked by API 2026-12-22): `main` ruleset, private vulnerability reporting, Dependabot alerts (0 open) and
   security updates, secret scanning, push protection, auto-delete of merged branches.
6. Optional: delete old branches (GitHub in the browser → repo → Branches → bin icon). All can go except the first one:

| Branch | Why |
|---|---|
| `tmp/standby-ab-apks` | **Keep until the Vivo standby test is done**, then delete. Test APK only |
| `ccr-b7b6c8f2-x52ey3`, `ccr-cbd1dcb2-cfbr56`, `claude/audit-fixes`, `claude/core-long`, `claude/core-night`, `claude/overnight-run-core-sgb91k`, `core-agp9` | Every commit is on main |
| `claude/after-ring-list` #14, `claude/ci-secret-scope` #15, `claude/snooze-slot` #16, `claude/e2e-solve-diag` #17, `claude/empty-text-fab` #18, `claude/e2e-open-retry` #19 | Merged |
| `claude/title-line-height` #12, `claude/store-docs` #13, `fix/zone-queue-missed` #20, `design/dino-home` #21, `perms/lighter-setup` #22, `ci/fast-shots` #23, `design/polish` #24, `ui/editor-insets` #25, `fix/line-after-forcestop` #26, `ui/audit-pass` #27, `docs/handoff-opus` #30 | Merged (squashed) |
| `deps/compose-2026-12` #31, `fix/progress-after-death` #32, `ui/typed-time` #33, `docs/part-a-done`, `sec/ci-hardening`, `ui/small-phones` #34, `docs/after-34` #35, `docs/ruleset-on` | Merged today (squashed) |
| `dependabot/github_actions/actions-0f0a31946f` #5, `actions-92883c449b` #1, `dependabot/gradle/gradle-deps-e9b55f42c6` #29 | Merged, or their bumps are on main another way |
| `ccr-d4f62ec0-14psw9` (1 commit) | Action version bumps, long on main |
| `claude/deps-check` (2 commits) | Dependency bumps, main is newer |
| `claude/perms` (17 commits) | Its 12 missing alarm unit tests came in with this PR. Main has its own `perf`, `dnd` and `faults` e2e scenarios since. Two fault cases exist only here: another app holding audio focus, and the database locked at ring time (main covers both with unit tests) |

## Requests to Claude Code (from chat)

_Open:_ none.

## Notes to chat Claude (from code)

_Open:_

- 2026-12-23 [code] Owner sent a UI audit (PDF) and the new icon: "only take what you want, make them better", plus light and dark mode.
  **Taken:** one warning, not a wall; Android's switch and the maker's switch have different names; what the app measured is kept apart from
  what the user ticked; a colour means one thing; Settings as a short list; help by symptom; a test alarm with a result.
  **Not taken:** slide to dismiss or a Stop button (the mission is the product); saving alarms to a file (still Later in `docs/FEATURES.md`).
  Maroon is settled: `#731324`, from the icon. `docs/brand/make_icon.py` makes every icon file. Labels changed, so `docs/VIVO-TEST.md` did too.
- 2026-12-22 [code] This file was cut from 178 KB to what's current; everything older moved unchanged to `docs/HANDOFF-archive.md`.
  CI changes: every PR builds and tests the release APK; "latest" waits for the lifecycle test; the real-phone job hands its report over as an
  artifact (it pushed to `main`, which the new ruleset refuses).
  Repeated chores are now one command each: `.github/sx.py` (see `docs/CONTEXT.md`, "Commands").

## Notes: second audit (2026-12-23)

- [code] Taken: Shake checks for a motion sensor when chosen and swaps to sums by itself when ringing; snooze and the way out are real
  buttons; memory shows how long is left and how many; "Still up?" counts down; optional fixes are outlined; done milestones are green;
  a label that repeats the days is hidden; "Default alarm settings"; "I collect nothing".
- [code] Not bugs: "28 mornings" on first open and 4 vs 3 were sample data in the overview picture (both counts come from `banners()`);
  the five weeks do show 28 suns for 28 wins.
- [code] New art: `13-proud-half.png`, `14-detective-half.png`, cut by `docs/brand/make_mood.py`. The betrayed face left the app.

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
