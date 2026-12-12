# Coverage: what proves each reliability promise (CORE-32, 2026-12-05)

One row per `RELIABILITY.md` row, escape route and still-open backlog item, with the automated check that proves it.
**U** = unit test class (`app/src/test/.../`), **E** = e2e scenario: check name (`.github/e2e/run.sh`), **I** =
instrumentation test (`app/src/androidTest`, run on the emulator by e2e `instr`, on real phones by `realphones.yml`),
**CI** = build gate. "Real phone only" names the place a human or `realphones.yml` proves it.
Rows marked **→ CORE-xx** are emulator-provable gaps handed to that overnight item; **CORE-32a** was done here.

**Open questions from the first `escape` run (47411826771), checks left exactly as written (never loosened):**
(1) *volume keys after Home*: outside the ring screen the keys move the media stream, so the alarm volume never drops and
"volume put back logged" fails on every API; an added check lowers the alarm stream itself. (2) *Recents → mission back*:
on API 34/37 the overview only pauses the ring screen (no "ring screen left" in the log), so it stays behind the overview
until the user leaves it; an added check leaves it for another app. (3) *force-stop erased the alarms (Android)*: `dumpsys
alarm` keeps delivered RING alarms in its history sections, so the grep can't tell pending from past (the e2e `armed()`
helper has the same weakness). Each needs a decision (rewrite the check or change the app) by chat/owner; they keep `escape`
red until then.

## RELIABILITY.md rows

| # | Promise | Proven by | Gap |
|---|---|---|---|
| 1 | Rings with the process dead / phone idle | E `doze`: rings in Doze + saver; E `flow`: ringing comes back after process death | — |
| 2 | Doze, saver, low battery | E `doze` (all 11 checks); E `chaos` (Doze steps, saver toggles) | — |
| 3 | Ring service blocked from starting | Code path only | Real phone only (OEM block). CORE-34: background-restricted (`appops RUN_ANY_IN_BACKGROUND ignore`, API 26 `RUN_IN_BACKGROUND`) does **not** block it: e2e `restrict` "bgrestricted: rings / sound / mission" (47452734688, 26/34/37). The refusal itself stays real-phone only |
| 4 | Backup ring 60 s later | U `RingServiceTest`, `SchedulerPathsTest`; E `two`: no extra rings from backups | — (L5: U `AlarmReceiverTest.backupAndCatchUpRingOnlyIfTheRingNeverStarted`: the backup rings when the main ring never started, and when the ring log can't be read) |
| 5 | Force-stop erases alarms → re-arm, banner, missed notice | U `MissedAlarmTest` (incl. CORE-33: Android 8 keeps the PendingIntents → `getNextAlarmClock` check; concurrent re-arms report once), `SpaceLockTest`; E `resume` (ringing case); **E `escape` (CORE-32a): force-stop erased the alarms, re-armed on app start, ERASED logged, missed logged once with the force-close reason, missed notification posted, force-closed banner shown** | Vivo swipe-away: VIVO-TEST step 6 / `realphones.yml` Appium force-stop |
| 6 | Reboot re-arms | E `reboot` (26/34/37), `soak` day 3 | — |
| 7 | Direct boot ring before unlock | E `reboot`: re-armed while locked, mission before first unlock (API 34+) | — |
| 8 | FDE secure startup (≤ 9) | None possible (Android waits for PIN) | Known limit |
| 9 | Clock / zone changed | U `MissedAlarmTest`, `EdgeCaseTest`; E `tz` (zone moves), `chaos` (clock ±10 min, zone) | — |
| 10 | App update re-arms | E top: alarm still armed after the upgrade (no app open) | — |
| 11 | Exact-alarm permission revoked | Code path; e2e `restrict` "exactop" | API 33+: USE_EXACT_ALARM can't be revoked; denying the SCHEDULE_EXACT_ALARM op while armed keeps the alarm armed, new alarms arm, it rings (47452734688, 34/37). API 31–32 revoke: no emulator image here, unit only |
| 12 | DST gap / overlap | U `YearSimulationTest`, `NextTriggerPropertyTest`; E `tz` (17 checks) | — |
| 13 | Two alarms same minute | U `RingServiceTest`; E `two`: same-minute alarms merged | — |
| 14 | Alarm due while ringing | U `RingServiceTest`; E `two`: queued alarm rings next … second mission solved | — |
| 15 | Ring screen closed / lost focus | E `flow` (process death), **E `escape`: Home / Recents → mission back by itself** | — |
| 16 | Crash / process death mid-ring | U `RingServiceTest` (ring guard), `CrashLogTest` (crash mid-ring → ring re-armed, process ends, no crash dialog); E `flow`: ringing comes back, mission back, progress kept; E `chaos` kill -9; E `faults` crash (main-thread exception) + "ring re-armed by the crash handler" | API 26 froze behind the crash dialog (runs 47417565479, 47432019937): **fixed in CORE-33 `b2187d9`**, e2e proof: faults run 47436662700. Activity and service share one process, so "activity killed while the service lives" can't happen |
| 17 | Rotation / dark mode | E `flow`: progress kept after rotation / dark mode; `chaos` rotate | — |
| 18 | Volume raised | U `VolumeGuardTest`, `RingServiceTest`; E `faults` volume (26 + 34 green, run 47417565479; on 37 a background app can't lower the alarm volume, so the fault can't be injected) | — |
| 19 | Silent / vibrate / DND | E `doze`: log: phone mode recorded; E `faults`: DND priority rings with sound, total silence rings + logged (34/37 green, run 47417565479; DND can't be set from the shell on API 26) | — |
| 20 | Ringtone gone → built-in | U `SoundPlanTest`; E `faults`: gone + unreadable ringtone → built-in beeps, logged (26/34/37 green, run 47412592675); L5: U `RingServiceEffectsTest` audio focus refused at ring start → rings anyway, logged; E `faults` "call" (focus held by the call); CI `check-apk.sh`: built-in sounds present in the release APK | — |
| 21 | Vivo default alarm silent | Built-in sound is the default | Real phone only (VIVO-TEST step 7 hears it) |
| 22 | Ring > 30 min keeps its wake lock | E `longring` (manual, 60 min: run 47190450435) | — |
| 23 | Still up? | E `flow`: Still up? shown, confirm, no re-ring; `tz`, `soak` | — |
| 24 | Migration fails → copy restored | U `DbSafetyTest`, `MigrationTest` | — (U `MigrationTest.v1AlarmsSurviveEveryUpgradeWithAllFields`, `everyPublishedVersionHasAnExportedSchemaAndATestDatabase`; E `oldapk` (L2): the pre-audit build upgraded mid-migration) |
| 25 | Destructive migration | CI `checks.sh` grep | — |
| 26 | Restore / new phone | U `BackupTest`, `MigrationTest` (every published DB version has a schema + test DB; a v1 backup restored over the open DB is migrated and armed); E `backup` (CORE-35, in `all`): `bmgr` backup on the local transport holds only `db/sunrex.db` (cloud rules; D2D rules on API 31+), uninstall, install restores at install, both alarms armed with the app never opened, it rings and is solved, labels kept | Real Google cloud backup / a real phone-to-phone transfer: real phone only |
| 27 | Log rotates at 64 KB | U `RotatingLogTest` | — |
| 28 | Exported receiver poked | CI: 2 exported components; E `fuzz` (CORE-36, in `all`): no action / garbage / our private RING and RESUME actions / wrong-typed and 30 KB extras at the receiver, garbage action/data/extras/flags at the launcher: no crash or ANR, each logged as ignored, nothing else happens, the armed alarm still rings; CI `check-apk.sh`: no E2eHooks receiver or actions in a shipped APK | Also from a second app (`.github/e2e/otherapp`, own uid, CORE-36): alien Serializable extras at the receiver and launcher, spoofed BOOT/TIME/PACKAGE_REPLACED (Android refuses), non-exported ring service/activity/receiver (refused / not delivered): no crash, schedule unchanged |
| 29 | INTERNET permission sneaks in | CI `check-apk.sh` | — |
| 30 | Uncaught crash logged | U `CrashLogTest` (incl. mid-ring path); E `chaos`: no crash line; E `faults` crash | — |
| 31 | Disk full / DB broken while ringing | U `DiskFailureTest`; E `chaos` (/data filled to ~45 MB); E `faults`: `scheduler.xml` garbled and `sunrex.db` overwritten while armed → rings, sound, solved (26/34/37 green); L5: U `FaultInjectionTest` (snapshot values of the wrong type: the rest re-arms, locked and unlocked), E `faults` "full disk" (a snooze saved with /data full still rings), CI `check-apk.sh` (the three built-in sounds survive R8 in the release APK, each > 10 KB) | DB *locked* by another process: not reproducible from the shell |
| 32 | Notifications / channel off | U `NotifyCheckTest`, `SchedulerPathsTest`; E `perms` (notifications revoked); E `faults` channel deleted → re-created, mission by itself (added `764a83c`) | Channel *silenced* by the user: no shell command sets a channel's importance; unit only |
| 33 | Exact alarm granted later (API 31–32) | U `RescheduleReceiverTest` | Emulator set is 26/34/37: no API 31–32 image; unit only |
| 34 | Locale changed | U `RescheduleReceiverTest` | `LOCALE_CHANGED` is protected; `cmd locale` isn't on every image: unit only (no ring-path effect) |
| 35 | Call during a ring | U `RingServiceTest`; E `faults` call: rings during an emulator call, quiet mode logged, full sound after it (26/34/37 green) | — |
| 36 | Restricted bucket / background-restricted | U `BackgroundStatusTest`; e2e `restrict` | Background-restricted: rings, logged at ring time, banner shown and gone once lifted. Buckets: on API 31+ Android holds Sunrex at working set (20) when asked for rare/restricted; rings and logs the bucket (47452734688). API 26: no buckets. API 28–30 (would take the bucket): no emulator here. Battery saver "extreme": OEM/Pixel only, real phone |
| 37 | Ring latency | E `flow`/`doze`/`overlay`: latency checks (5 s sound, 10 s screen); `soak`, `chaos` | Gate over time (p95): **→ CORE-38** |
| 38 | Monkey | E `monkey` (20k + 5k) | — |
| 39 | Schema changed without migration | CI | — |
| 40 | R8 strips the ring path | E: the whole suite runs on the release APK | — |
| 41 | OEM hides the ring screen | U `ScreenCheckTest`, `OemPermissionsTest`; E `screenoff` (screen check OK while locked), `overlay` (routes logged) | Vivo/Xiaomi switches: real phone only (VIVO-TEST step 5, `realphones.yml` Vivo screen-off ring) |
| 42 | Screen off + PIN | E `screenoff`: ring screen resumed while locked within 10 s | — |
| 43 | Nobody solves (30 min, then cycles to 3 h) | U `LongRingTest`; E `longring` (manual) | — |
| 44 | Volume keys | U `VolumeGuardTest`, `RingTouchTest`; **E `escape` (CORE-32a): volume keys on the ring screen → unchanged; after Home → put back + logged** | — |
| 45 | Clock changed mid-ring | U `LongRingTest`, `UnsolvedRingTest`; **E `escape` (CORE-32a): clock +3 h 5 min mid-ring → still ringing with sound, no ring end logged** | — |
| 46 | Reboot / force-stop mid-ring resumes | U `UnsolvedRingTest`; E `resume` (16 checks) | Reboot mid-ring on a real phone: VIVO-TEST step 8 (owner) |
| 47 | Tapjacking overlay | U `RingTouchTest` | Unit only (L5): an e2e overlay needs SYSTEM_ALERT_WINDOW on a second test APK; obscured touches are dropped by the view flag `RingTouchTest` checks, and the overlay cannot stop the sound or the ring |
| 48 | Ring right after boot (Android 15+) | U `RingForegroundTest`; E `resume`: sound playing after a resume at boot | — |
| 49–50 | Android 17 audio hardening | E `flow`/`reboot`/`resume`: audio hardening left the ring alone; I `RealPhoneHardeningTest` | Test mode `enable`/`throw`: real Android 17 phone (`realphones.yml` Test Lab) |
| 51 | Memory limiter | E `memlimit` (manual) | Limiter disabled on the emulator: real Android 17 phone |
| 52–53 | Android 17 API checks | grep / no orientation lock | — |
| 54 | Private space locked | U `SpaceLockTest`; E `user2` (manual, API 37) | — |
| 55 | Clock moved past an alarm / snooze (A2) | U `ClockJumpTest`; E `tz` "clock moved past an armed alarm / a pending snooze -> rings", "nothing reported missed" | — |
| 56 | Saved snooze / "Still up?" after force-stop or reboot (A1) | U `RestartRearmTest`; E `rearm` (force-stop → app start, reboot, both fire) | — |
| 57 | Queued alarm after a process death (A4, #9) | U `RingQueueTest`; E `queue` (kill -9, injected crash) | — |
| 58 | Sunrex task in Recents while ringing (A3) | U `RecentsGuardTest`, `PermissionStateTest`; E `escape` "main screen not in recent apps while ringing", "main screen in recent apps after the next app start" (API 29+; NOTE on 26) | **Real phone only:** the OEM force-stop on removing a task (emulators don't do it): VIVO-TEST steps 9–11 |
| 59 | StandbyService switch (A5, #7) | U `StandbyServiceTest`; E `flow` standby check; full suite with `standby=off` | Real-phone A/B: owner |
| 60 | Android 18 memory limits (A7, #10) | E `memlimit`, `resume`, `flow` on API 38 beta (16 KB pages), run 48933778835: the limiter ended the ringing process, the ring came back | Real Android 18 phones (RAM tiers differ per device): real phone only until they ship |
| 61 | Alarm in line not reported missed while it waits (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 62 | Solved ring stays solved across a process death (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 63 | Erased clock-change catch-up reported once (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 64 | Re-arm with the database down (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 65 | Catch-up that rang is never reported (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 66 | Alarm dropped from the line after 3 h reported once (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 67 | Queued repeating alarm keeps its next time (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 68 | Re-arm just after a due time keeps today's ring (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 69 | Ring that ended unsolved stays ended (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 70 | Clock moved back: solved time never rings again, snooze count kept (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 71 | Clock moved back: missed time reported once (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` (20 000 seeded sequences per CI run) | — |
| 72 | Clock-jump catch-up rings its full 3 h (L1) | U `RingLifecycleRegressionTest` + `RingLifecyclePropertyTest` | — |
| 73 | Update from the pre-audit build with pending rings; interrupted migration (L2) | E `oldapk` | The published 38dd6f8 artifact expires 2027-03-05; after that the job rebuilds that commit (reproducible, same key) |
| 74 | Armed under DND total silence: logged, banner, Settings check (L6) | U `PermissionStateTest`; E `dnd` (34/37) | API 26–27: no priority-mode alarm policy; total silence itself covered by row 19 (`faults`) |
| 75 | Garbled saved ring values re-arm what can be read (L5) | U `FaultInjectionTest` (locked and unlocked) | — |
| 76 | A ring that started and then waited in line counts as rung (L1) | U `RingLifecycleRegressionTest`, `RingLogTest`, property test | — |
| 77 | A migration killed midway is rolled back and redone (L2) | U `DbSafetyTest`; E `oldapk` (oldapk-db, kills during the upgrade) | — |

## Escape routes (H1)

| Route | Proven by |
|---|---|
| Volume keys | **E `escape`** (CORE-32a) |
| Power button | E `flow`/`screenoff` (screen off mid-ring, mission back on wake) |
| Back | **E `escape`: Back → still ringing, mission on top** (CORE-32a) |
| Home, Recents | **E `escape`: Home / Recents → still ringing, mission back by itself** (CORE-32a) |
| Swipe away (kill) | E `flow` kill -9; `chaos` kill / am kill |
| Notification shade / dismiss | U (no Stop action in `RingServiceTest`); dismiss on Android 14+: not driven by e2e (no shell command dismisses one notification) |
| Clock change | **E `escape`** (CORE-32a) |
| Force-stop / reboot | E `resume` |
| Overlay answering | U `RingTouchTest`; e2e → CORE-36 |
| Safe mode, uninstall, pinning, DND total silence | Android limits (RELIABILITY "Known limits") |

## Still-open backlog items (Milestones 4–6)

| Item | Status |
|---|---|
| G2 soak | **Done**: run 47210228458 (173 PASS / 0 FAIL, counters 21/21/0/0, 21 shown). Every-API soak → CORE-41 |
| I4 idle cost | **Done** as far as Actions allows: run 47204760507 (60 min: 0 wakeup alarms, 5 ms CPU, no wake lock). 24 h needs > the 6 h job limit |
| F1 a11y labels | **Open, UI (SKIN paused)**: `a11y_audit` stays a NOTE until the design pass labels the nodes (new UI text) |
| M1–M3 missions | Features (MOVES paused), not CORE |
