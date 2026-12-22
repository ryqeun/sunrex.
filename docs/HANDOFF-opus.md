# Handoff for a fresh Claude Code session: finish what's left on Sunrex

_Written 2026-12-22 by chat Claude, after checking the repo, issues, PRs, CI runs and releases that day._
_Everything below marked "checked" was seen on GitHub on 2026-12-22. Re-check anything you rely on: it may have moved._

This file is your whole brief. Work through **Part A** top to bottom, skip **Part B** (owner only), and leave
**Part C** alone unless the owner asks. Update this file and `docs/HANDOFF.md` before you stop.

---

## 0. Read first (in this order)

1. `claude.md`: the project rules (the one rule: **the alarm must ring every single time**).
2. `docs/CONTEXT.md` (product, lessons learned; parts are dated Dec 2 and stale, see A10).
3. `docs/HANDOFF.md`: only the **"Current state"** section (top ~95 lines). The rest is history; search it when needed.
4. `docs/BUDGETS.md`, `docs/RELEASE_CHECKLIST.md`, `RELIABILITY.md` (skim the table), `docs/FLAKES.md`.

## 1. The owner and how to work with him

- Solo builder, **phone only**: no PC, no Android Studio. He installs `sunrex.apk` from the GitHub Release "latest".
- Studio: **Spry**. App: "Sunrex: Mission Alarm Clock", applicationId `spry.sunrex`, code package `com.runes.sunrex`.
- His standing words (2026-12-17): *"do other technical stuff by yourself and merge everything. you don't have to ask
  for anything."* So: **you may open, test and merge your own PRs** once the gates in section 3 are green. Tell him after.
- He wants you to **play-test like a real newcomer** and find and fix your own mistakes before reporting.
- Keep it **easy to understand**: plain words in UI copy and in your reports. UI voice: cheeky, never mean.
- If something is blocked, **say so plainly**; don't build a workaround around a block.
- If you can make something better than this brief describes, do it (inside the rules below).
- Report at the end in **under 10 lines**: what changed, what he should try on his phone, what still needs him.

### Hard rules (never break, whoever asks)

- No ads, no analytics or tracking SDKs, **no INTERNET permission** (a CI check fails if one appears).
- Never raise a budget in `docs/BUDGETS.md` to get green. Fix the regression.
- Never remove a database migration that reached a phone. Never change the signing setup or `app/debug.keystore`.
- **The repo is public.** No secrets, keys, emails, or "how to escape the mission" findings in commits, issues or PRs.
- Don't publish anything to Google Play, don't touch Play Console, don't spend money, don't post anywhere public.
- Don't add product features that aren't in Part A (see Part C).

## 2. Repo map

| Path | What |
|---|---|
| `app/src/main/java/com/runes/sunrex/alarm/` | Scheduling, `RingService`, `StandbyService`, receivers, ring guard, unsolved ring + queue |
| `app/src/main/java/com/runes/sunrex/data/` | Room DB (schemas in `app/schemas`, every version kept) |
| `app/src/main/java/com/runes/sunrex/ui/` | Compose UI: home, editor, mission, Settings, `PrivacyPolicy.kt`, `ReportProblem.kt` |
| `app/src/test/` | JVM/Robolectric tests, incl. `RingLifecyclePropertyTest`, `ScreenshotsTest` (JVM UI shots) |
| `app/src/androidTest`, `e2e*`, `profileGen` | Instrumentation, e2e helper APKs, baseline profile |
| `.github/workflows/` | `android.yml` (build + publish "latest" on push to main; docs-only pushes skip it), `safety.yml` (repro build, secrets, deps), `e2e.yml` (emulator e2e: nightly, weekly, manual), `play.yml` (signed AAB to the "play-bundle" release), `ui-shots.yml`, `testlab.yml`, `browserstack.yml`, `realphones.yml` |
| `.github/e2e/` | e2e driver (`run.sh`, `lib.sh`, scenarios) |
| `.github/local-ci.sh` | Run CI locally in a cloud session |
| `docs/` | Handoffs, store texts, policy texts, brand (`docs/brand/`), budgets, flakes |
| `.claude/skills/antialgorithm` | Repo skill used for UI work |

## 3. Commands and gates

```bash
bash .github/local-ci.sh setup   # once per fresh container (~2 min): Android SDK + local.properties
bash .github/local-ci.sh         # lint, safety checks, unit tests, release APK, APK + Play checks
bash .github/local-ci.sh test    # unit tests only
bash .github/local-ci.sh ci      # actionlint + shellcheck + pytest of the CI scripts
```

- Maven Central answers 429 to cloud sessions; local CI already goes through Google's mirror. Robolectric tests must pin `@Config(sdk = ...)`.
- GitHub: only `gh api` (REST) works. PRs: `gh api repos/ryqeun/sunrex./pulls -f title=... -f head=BRANCH -f base=main -f body=...`,
  merge: `gh api -X PUT repos/ryqeun/sunrex./pulls/N/merge -f merge_method=squash`. Push with `git -c push.negotiate=true push`.
- e2e by hand: dispatch `e2e.yml` on your branch with only the scenarios you touched while iterating
  (`scenarios`, `apis`, `variant` inputs). If the API can't dispatch it from your session, say so in the handoff.
- UI review: `ui-shots.yml` renders every screen at normal size, 200 % font and a 320dp phone in ~2.5 min; shots are
  printed as `SHOTB64 name base64` lines in the job log.

**Gates before you merge an app change to main (all required):**
1. Local CI green, and the PR's CI green.
2. Release APK within budget: baseline 1,934,669 bytes + 5 % = **2,031,402 bytes max**. Last measured 2,021,760
   (PR #27), so only **~9.6 KB** is left. Check `.github/budget.sh apk`.
3. The **full** e2e (all scenarios, API 26/34/37) green on the PR tip. Re-run a scenario once only for an infra
   failure (download error, Maven 429, emulator boot); a check that fails twice is real.
4. For UI changes: a newcomer walk-through (JVM shots at minimum; real phone via BrowserStack if you have it).

Docs-only PRs need none of the app gates. Don't put `[skip ci]` in commits inside a PR branch (it lands in the
squash message and skips main's CI); docs-only pushes already skip the Android build.

## 4. State on 2026-12-22 (checked)

- `main` = `7204157`. Last app change: PR #27 UI audit pass (`609b12e`, 2026-12-19). Releases: "latest"
  (`sunrex.apk`, 2026-12-19) and "play-bundle" (`sunrex-play.aab`, versionCode 30, 2026-12-19).
- Real phones that rang fine (BrowserStack): Galaxy S24, Pixel 9, OnePlus 13R, Galaxy S20, Huawei Nova 11 SE, Galaxy M32.
  **Never tested on a real phone:** reboot, Doze, Xiaomi, Vivo (except the owner's own), Oppo, several mornings in a row.
- Open issues: #7 (StandbyService `systemExempted` vs Play policy; owner decision), #8 (privacy URL + support email
  still empty), #9 (queued alarm lost on process death: fixed and tested, still open for review), #10 (Android 18
  memory limits: green on API 38 beta emulator, no real phone).
- Open PRs: #28 Dependabot `gradle/actions/setup-gradle` 6.4.1 → 6.5.0 (checks green). #29 Dependabot gradle group
  (Gradle 9.9.4, Compose BOM 2024.12.01 → 2026.12.00, core-ktx 1.20.0, Kotlin compose plugin 2.5.0, KSP 2.3.16):
  **red**, because Compose 1.13 needs `compileSdk` 37.1 (`:app:checkReleaseAarMetadata`). Same cause as old Dependabot #6.
- Red CI worth a look:
  - Weekly e2e run 50701399028 (2026-12-21), shard API 28, release, **1024 MB RAM** ("flow two monkey"):
    `FAIL progress kept after process death`. The next nightly (run 50956770012) was green, but that one didn't run
    the low-RAM shard.
  - Android build run 50462661048 on `609b12e`: lifecycle shard 5 failed on a **Maven Central 429** (infra).
- `PrivacyPolicy.URL = ""` (`ui/PrivacyPolicy.kt`) and `ReportProblem.SUPPORT_EMAIL = ""` (`ui/ReportProblem.kt`).
- Brand maroon is still the placeholder `#6B1E2E` (owner hasn't chosen the exact hex; don't guess one).
- Typed time input in the editor was skipped in PR #27: M3 `TimeInput` cost ~25 KB, over budget.

---

## Part A: technical work you do yourself

Do these in order. Each has an **Done when** line; don't tick an item until it's true.

### A1. Merge Dependabot #28
> ✅ done 2026-12-22, PR #28. Main CI green.

Re-check its checks; if green, squash-merge. **Done when:** merged and main's next CI is green.

### A2. Take Dependabot #29 (compileSdk 37.1)
> ✅ done 2026-12-22, PR #31; #29 closed. Every bump taken. Full e2e 51031878834 green. APK 2,020,534 bytes there: the 224 KB growth was won back from unused library languages and metadata.

On your own branch: move to `compileSdk` 37.1 (AGP's minor API level; local CI's `gradle/local-sdk.gradle` sets
`compileSdkMinor = 0` for local runs, so update it and the `sdkmanager` platform in `local-ci.sh setup` together),
keep `targetSdk` 37 unless a change is required. Then apply #29's bumps. Watch the APK budget closely: a two-year
Compose BOM jump can grow the APK. If it busts the budget and R8 can't win it back, take every other bump, keep the
BOM where it fits, and explain on #29 (then close it). **Done when:** build, unit tests, full e2e and budget all
green on the merged commit; #29 merged or closed with a clear comment.

### A3. The low-RAM e2e failure ("progress kept after process death", API 28, 1024 MB)
> ✅ done 2026-12-22, PR #32. Real app bug, not infra: RELIABILITY 78 with a regression test. Shard green 3 times in a row (51033871044, 51033874742, 51033878914).

Cheap phones are exactly who Sunrex is for, so treat this as a possible real bug first. Read the run's log, find the
`flow two` step, and re-run that shard (API 28, release, `ram` 1024M, scenarios `flow two`) a few times on main.
If it reproduces, find the cause (mission progress must survive a process death), fix it with a regression test and a
`RELIABILITY.md` row. If it's the test driver, fix the driver. If it's infra, add a `docs/FLAKES.md` row with the
evidence. **Done when:** cause known and written down, and the shard passes 3 runs in a row.

### A4. Stop Maven 429s turning main red
> ✅ done 2026-12-22, PR #32. Google's mirror first in `settings.gradle.kts`, for Robolectric and for the lint jars. FLAKES infra row added.

The lifecycle shards resolve straight from Maven Central. Use the same Google mirror the local CI uses (or the
existing warm-up with retries) for every job that resolves dependencies. **Done when:** the CI change is merged,
`.github/local-ci.sh ci` passes, and a FLAKES infra row points to the fix.

### A5. Close what's provably done in issues
> ✅ done 2026-12-22. #9 closed, #10 updated. #8 stays open for A6.

- #9: post a short summary (fix `a6af324`, e2e `queue` green on 26/34/37, lifecycle property test, RELIABILITY 76)
  and close it.
- #10: update with current API 38 results; keep it open until a real Android 18 phone is tested.
- #8: leave open until the owner gives the URL and email (A6). Keep the footer the repo uses on Claude comments.
**Done when:** #9 closed, #10 updated.

### A6. Make the owner's two missing values a 5-minute job
> ✅ page and steps done 2026-12-22 (`docs/privacy/index.html`, `RELEASE_CHECKLIST.md` section 2). The steps use a small separate public repo: free Pages stops if this repo goes private. ⏳ The constants and #8 wait for the owner's URL and email.

- Prepare a ready-to-host privacy page from `docs/PRIVACY.md` (e.g. `docs/privacy/index.html`, plain HTML, no
  scripts, no trackers) with a clear `SUPPORT_EMAIL_HERE` marker, and write in `docs/RELEASE_CHECKLIST.md` the exact
  steps he'd take on his phone to host it (GitHub Pages from this repo's `docs/` folder is free). **Don't switch on
  GitHub Pages or any hosting yourself**: that publishes a page, and it's his call.
- When he has given both values (look in `docs/HANDOFF.md` requests), set `PrivacyPolicy.URL` and
  `ReportProblem.SUPPORT_EMAIL`, update `docs/PRIVACY.md` and the "verify" note in `docs/DATA_SAFETY.md`, run the
  gates, merge, close #8.
**Done when:** the page and steps are merged; the constants are filled only once he gave the values.

### A7. Make issue #7 (StandbyService) an easy decision
> ✅ done 2026-12-22. Both options, evidence and a recommendation are on #7. With standby off, a Galaxy S24 and a OnePlus 13R rang on time (BrowserStack has no Vivo, Xiaomi or Oppo). Two-night Vivo test at the end of `VIVO-TEST.md`.

Don't change the shipped default (`STANDBY_SERVICE=on`). Prepare both outcomes so either takes one small PR:
1. **Drop it:** what code and docs change (manifest, `StandbyService`, `PLAY_POLICY.md`, permissions list), the APK
   saving, and the risk (it was added because Vivo killed the app; emulator A/B in run 48751508565 showed no
   difference on stock Android).
2. **Keep it:** the final Play declaration text, worded honestly per Android's `systemExempted` rules.
If you have BrowserStack tools, run the ring flow on 2 to 3 real phones with an e2e build where `standby=off` and
record the result. Write the summary on #7 with a recommendation. **Done when:** #7 has both options, evidence,
and a recommendation; `docs/VIVO-TEST.md` steps the owner runs are short and numbered.

### A8. Typed time input, within budget
> ✅ done 2026-12-22, PR #33. APK 2,015,402 bytes. JVM shots at 200 % and 320dp, S24 walk-through, full e2e 51051948685 green. An independent review caught two ways it could flip AM/PM; both fixed with tests before the merge.

Users with big fonts or shaky hands need to type a time. First win back size (unused resources, R8 rules,
mood PNGs as lossless WebP if smaller, dead code), then add a small typed-time entry of your own (not M3
`TimeInput`): two number fields + AM/PM that follows the 12/24 h setting, with TalkBack labels. **Done when:** under
budget, JVM shots at 200 % font and 320dp look right, e2e `flow a11y` green, full e2e green, merged.

### A9. Store graphics, ready to upload
> ✅ done 2026-12-22. `docs/store/`, re-made with `docs/store/make.py`.

In `docs/store/` produce: 512×512 icon (from `docs/brand/app-icon/`), 1024×500 feature graphic (crop rule in
`docs/STORE_LISTING.md`), and 6 phone screenshots at 1080×2400 from the JVM screenshot test (the list in
`STORE_LISTING.md`), each with one short caption in the brand voice. No "battery optimisation" banner in any shot.
**Done when:** files exist at Play's exact sizes and `STORE_LISTING.md` points to each one.

### A10. Battery-killer help: re-check the brand steps
> ✅ done 2026-12-22, PR #33. Samsung shortcut checked on a real S24; the other brands only against their help pages, no phone to try.

The setup guide covers Vivo, Xiaomi, Samsung, Oppo/Realme/OnePlus, Tecno/Infinix/itel, Huawei/Honor. Check each
brand's steps and shortcuts against current OS versions (HyperOS, OriginOS, ColorOS 15/16, One UI 8, etc.; sources
like dontkillmyapp.com and the makers' own help pages). Fix wrong menu names or dead shortcut intents. **Done when:**
each brand's text is current, each shortcut has a fallback to the app's settings page, unit tests cover the intents.

### A11. Docs refresh
> ✅ done 2026-12-22. `CONTEXT.md` rewritten, "Current state" and `RELEASE_CHECKLIST.md` current.

Rewrite `docs/CONTEXT.md` so it's true today (milestones, accounts, what's left). Trim `docs/HANDOFF.md`
"Current state" to what's current. Tick what's done in `docs/RELEASE_CHECKLIST.md`. If you have Graphify, note that
older Sunrex notes were filed under `ryqeun/shorts-render`; file new ones under `ryqeun/sunrex.`. **Done when:**
a new Claude could start from `CONTEXT.md` + "Current state" alone.

### A12. Branch list for the owner
> ✅ done 2026-12-22. Deleting is refused from cloud sessions (403), so the list with reasons is in "Current state". 12 unit tests recovered from `claude/perms`.

Earlier sessions couldn't delete branches. List every branch except `main`, and for each say: merged (by PR #), or
holds commits not on main (checked 2026-12-22: `ccr-d4f62ec0-14psw9` 1 ahead, `claude/deps-check` 2 ahead,
`claude/perms` 17 ahead; the rest are merged or fully behind). Look at those three: if anything in them is still
useful, bring it in through a PR; otherwise say why not. Try deleting merged branches with
`gh api -X DELETE repos/ryqeun/sunrex./git/refs/heads/NAME`; if refused, put the list in "Current state" for him.
**Done when:** every branch is either deleted or on that list with a reason.

### A13. Release rehearsal
> ✅ done 2026-12-22 on main `759fd49`: build 51079197648, Play bundle 51079197669, safety 51079197611, all green. Details in `docs/HANDOFF.md` "Current state".

Last step: full e2e green on main, `play.yml` produced a fresh `sunrex-play.aab` after your last merge,
`docs/RELEASE_NOTES.txt` says what's new in one or two plain lines, and `bash .github/play-check.sh` passes.
**Done when:** all four are true and written in "Current state".

---

## Part B: owner only (don't attempt; prepare and remind)

These need his accounts, keys, money, phones or judgement. Make each one as easy as possible, then list what's
still open in your final report.

1. Delete the plain copy of the upload key from Google Drive (and Drive's trash). Keep only the
   `UPLOAD_KEYSTORE_B64` secret and one encrypted offline backup.
2. Create the Play Console developer account under the Spry studio Gmail (developer name **Spry**; one-time fee,
   identity check).
3. Keep **Play App Signing** on when creating the app; check it after the first upload.
4. Host the privacy page and give the URL + public support email (then A6 finishes it).
5. Decide issue #7 (keep or drop StandbyService) after reading your A7 summary; run `docs/VIVO-TEST.md` steps 9–11
   on his Vivo.
6. First AAB upload by hand to Internal testing, plus the ReTrace mapping file.
7. Optional secrets: `PLAY_SA_JSON` (auto upload to internal testing), `FIREBASE_SA_JSON` + `FIREBASE_PROJECT`
   (Firebase Test Lab real phones), BrowserStack secrets for `browserstack.yml`/`realphones.yml`.
8. Paste the Play Console forms from `docs/STORE_LISTING.md`, `docs/DATA_SAFETY.md`, `docs/PLAY_POLICY.md`, and
   record the short screen video for the foreground-service declaration.
9. Closed test: new personal accounts need **12 testers for 14 days** before production (he has no testers yet).
   Launch gate from the plan: it rings every morning on 4 phones for a week.
10. Pick the exact brand maroon hex.

## Part C: not now (owner decides later)

From the roadmap, after launch: more missions (shake, typing, memory, photo, QR, mini-maze), a "Share my mission"
clip, themes, a one-time unlock. Note for later: Play Billing needs network access, which conflicts with
"no network in v1", so the unlock needs its own decision. Don't start any of these unless he asks.

---

## When you stop

1. Update the A-items above: tick what's done (`✅ done YYYY-MM-DD, PR #N`), note what's blocked and why.
2. Overwrite `docs/HANDOFF.md` "Current state" and add a dated `[code]` note.
3. Final report to the owner, under 10 lines: what changed, what to try on his phone, what's still his (Part B).
