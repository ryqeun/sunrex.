# Coverage: what proves each reliability promise (CORE-32, 2026-12-05)

One row per `RELIABILITY.md` row, escape route and still-open backlog item, with the automated check that proves it.
**U** = unit test class (`app/src/test/.../`), **E** = e2e scenario: check name (`.github/e2e/run.sh`), **I** =
instrumentation test (`app/src/androidTest`, run on the emulator by e2e `instr`, on real phones by `realphones.yml`),
**CI** = build gate. "Real phone only" names the place a human or `realphones.yml` proves it.
Rows marked **→ CORE-xx** are emulator-provable gaps handed to that overnight item; **CORE-32a** was done here.

**`escape` questions settled (chat, DAY 1, 2026-12-05; applied in `38dd6f8`, each replacement checks what really
happens):** (a) after Home the volume keys move the media stream: the check is now "alarm level unchanged at once, still
ringing, no put-back logged for the keys", plus the alarm stream itself lowered → put back with a *new* log line.
(b) the overview only pauses the ring screen: in it the ring keeps sounding (RingService started, level held); leaving
it brings the mission back; "another app from Recents" kept. (c) `armed()` / "force-stop erased the alarms" read only
`dumpsys alarm`'s pending lists (`.github/e2e/pending_alarms.py`, self-tested in `checks.sh`); a dump with no pending
list fails both ways.

## RELIABILITY.md rows

| # | Promise | Proven by | Gap |
|---|---|---|---|
| 1 | Rings with the process dead / phone idle | E `doze`: rings in Doze + saver; E `flow`: ringing comes back after process death | — |
| 2 | Doze, saver, low battery | E `doze` (all 11 checks); E `chaos` (Doze steps, saver toggles) | — |
| 3 | Ring service blocked from starting | Code path only | Real phone only (OEM block). CORE-34: background-restricted (`appops RUN_ANY_IN_BACKGROUND ignore`, API 26 `RUN_IN_BACKGROUND`) does **not** block it: e2e `restrict` "bgrestricted: rings / sound / mission" (47452734688, 26/34/37). The refusal itself stays real-phone only |
| 4 | Backup ring 60 s later | U `RingServiceTest`, `SchedulerPathsTest`; E `two`: no extra rings from backups | Backup actually *ringing* when the main ring never started: **→ CORE-33** (ring activity/service fault) |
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
| 15 | Ring screen closed / lost focus | E `flow` (process death), **E `escape`: Home → mission back; Recents → keeps sounding, leaving it → mission back** | — |
| 16 | Crash / process death mid-ring | U `RingServiceTest` (ring guard), `CrashLogTest` (crash mid-ring → ring re-armed, process ends, no crash dialog); E `flow`: ringing comes back, mission back, progress kept; E `chaos` kill -9; E `faults` crash (main-thread exception) + "ring re-armed by the crash handler" | API 26 froze behind the crash dialog (runs 47417565479, 47432019937): **fixed in CORE-33 `b2187d9`**, e2e proof: faults run 47436662700. Activity and service share one process, so "activity killed while the service lives" can't happen |
| 17 | Rotation / dark mode | E `flow`: progress kept after rotation / dark mode; `chaos` rotate | — |
| 18 | Volume raised | U `VolumeGuardTest`, `RingServiceTest`; E `faults` volume (26 + 34 green, run 47417565479; **37 green since D1-5, run 47492057520**: the alarm stream is lowered with `cmd audio set-volume` (Android 15+), as neither `media` nor a background app can there) | — |
| 19 | Silent / vibrate / DND | E `doze`: log: phone mode recorded; E `faults`: DND priority rings with sound, total silence rings + logged; "DND applied by Android" is itself checked (`dumpsys notification` mZenMode). API 26: set through the e2e-only `SET_DND` hook with policy access granted from the shell (D1-5; green on 26/34/37 in faults 47489367661) | — |
| 20 | Ringtone gone → built-in | U `SoundPlanTest`; E `faults`: gone + unreadable ringtone → built-in beeps, logged (26/34/37 green, run 47412592675) | — |
| 21 | Vivo default alarm silent | Built-in sound is the default | Real phone only (VIVO-TEST step 7 hears it) |
| 22 | Ring > 30 min keeps its wake lock | E `longring` (manual, 60 min: run 47190450435) | — |
| 23 | Still up? | E `flow`: Still up? shown, confirm, no re-ring; `tz`, `soak` | — |
| 24 | Migration fails → copy restored | U `DbSafetyTest`, `MigrationTest` | Migration chain from every published schema with data: **→ CORE-35** |
| 25 | Destructive migration | CI `checks.sh` grep | — |
| 26 | Restore / new phone | U `BackupTest`, `MigrationTest` (every published DB version has a schema + test DB; a v1 backup restored over the open DB is migrated and armed); E `backup` (CORE-35, in `all`): `bmgr` backup on the local transport holds only `db/sunrex.db` (cloud rules; D2D rules on API 31+), uninstall, install restores at install, both alarms armed with the app never opened, it rings and is solved, labels kept | Real Google cloud backup / a real phone-to-phone transfer: real phone only |
| 27 | Log rotates at 64 KB | U `RotatingLogTest` | — |
| 28 | Exported receiver poked | CI: 2 exported components; E `fuzz` (CORE-36, in `all`): no action / garbage / our private RING and RESUME actions / wrong-typed and 30 KB extras at the receiver, garbage action/data/extras/flags at the launcher: no crash or ANR, each logged as ignored, nothing else happens, the armed alarm still rings; CI `check-apk.sh`: no E2eHooks receiver or actions in a shipped APK | Also from a second app (`.github/e2e/otherapp`, own uid, CORE-36): alien Serializable extras at the receiver and launcher, spoofed BOOT/TIME/PACKAGE_REPLACED (Android refuses), non-exported ring service/activity/receiver (refused / not delivered): no crash, schedule unchanged |
| 29 | INTERNET permission sneaks in | CI `check-apk.sh` | — |
| 30 | Uncaught crash logged | U `CrashLogTest` (incl. mid-ring path); E `chaos`: no crash line; E `faults` crash | — |
| 31 | Disk full / DB broken while ringing | U `DiskFailureTest`; E `chaos` (/data filled to ~45 MB); E `faults`: `scheduler.xml` garbled and `sunrex.db` overwritten while armed → rings, sound, solved (26/34/37 green); **D1-5 `dblock`: a second connection holds SQLite's exclusive lock (e2e-only `LOCK_DB` hook) → rings, sound, rang on time (≤ 5 s), failure + snapshot re-arm logged while still locked, solved while locked** (26/34 green 47489367661; 37 green too, its only reds were the volume row 18) | — |
| 32 | Notifications / channel off | U `NotifyCheckTest`, `SchedulerPathsTest`; E `perms` (notifications revoked); E `faults` channel deleted → re-created, mission by itself (added `764a83c`) | Channel *silenced* by the user: no shell command sets a channel's importance; unit only |
| 33 | Exact alarm granted later (API 31–32) | U `RescheduleReceiverTest` | Emulator set is 26/34/37: no API 31–32 image; unit only |
| 34 | Locale changed | U `RescheduleReceiverTest` | `LOCALE_CHANGED` is protected; `cmd locale` isn't on every image: unit only (no ring-path effect) |
| 35 | Call / music during a ring | U `RingServiceTest`; E `faults` call: rings during an emulator call, quiet mode logged, full sound after it (26/34/37 green); **D1-5 `music`: another app holds audio focus (GAIN, media) and plays on through focus loss → alarm rings, alarm sound plays, Sunrex granted focus, solved** (26/34/37 green 47489367661) | Bluetooth / wired output routing: real phone only (the emulator has one speaker route; no headset or BT device can be attached from the shell) |
| 36 | Restricted bucket / background-restricted | U `BackgroundStatusTest`; e2e `restrict` | Background-restricted: rings, logged at ring time, banner shown and gone once lifted. Buckets: on API 31+ Android holds Sunrex at working set (20) when asked for rare/restricted; rings and logs the bucket (47452734688). API 26: no buckets. API 28–30 (would take the bucket): no emulator here. Battery saver "extreme": OEM/Pixel only, real phone |
| 37 | Ring latency | E `flow`/`doze`/`overlay`: latency checks (5 s sound, 10 s screen); `soak`, `chaos` | Gate over time (p95): **→ CORE-38** |
| 38 | Monkey | E `monkey` (20k + 5k) | — |
| 39 | Schema changed without migration | CI | — |
| 40 | R8 strips the ring path | E: the whole suite runs on the release APK | — |
| 41 | OEM hides the ring screen | U `ScreenCheckTest`, `OemPermissionsTest`; E `screenoff` (screen check OK while locked), `overlay` (routes logged) | Vivo/Xiaomi switches: real phone only (VIVO-TEST step 5, `realphones.yml` Vivo screen-off ring) |
| 42 | Screen off + PIN | E `screenoff`: ring screen resumed while locked within 10 s | — |
| 43 | Nobody solves (30 min, then cycles to 3 h) | U `LongRingTest`; E `longring` (manual) | — |
| 44 | Volume keys | U `VolumeGuardTest`, `RingTouchTest`; **E `escape`: volume keys on the ring screen → unchanged; after Home → alarm level unchanged at once, no put-back logged; alarm stream lowered → put back + a new log line** | — |
| 45 | Clock changed mid-ring | U `LongRingTest`, `UnsolvedRingTest`; **E `escape` (CORE-32a): clock +3 h 5 min mid-ring → still ringing with sound, no ring end logged** | — |
| 46 | Reboot / force-stop mid-ring resumes | U `UnsolvedRingTest`; E `resume` (16 checks) | Reboot mid-ring on a real phone: VIVO-TEST step 8 (owner) |
| 47 | Tapjacking overlay | U `RingTouchTest` | Needs a second overlay APK: **→ CORE-36** (its second test APK can draw the overlay) |
| 48 | Ring right after boot (Android 15+) | U `RingForegroundTest`; E `resume`: sound playing after a resume at boot | — |
| 49–50 | Android 17 audio hardening | E `flow`/`reboot`/`resume`: audio hardening left the ring alone; I `RealPhoneHardeningTest` | Test mode `enable`/`throw`: real Android 17 phone (`realphones.yml` Test Lab) |
| 51 | Memory limiter | E `memlimit` (manual) | Limiter disabled on the emulator: real Android 17 phone |
| 52–53 | Android 17 API checks | grep / no orientation lock | — |
| 54 | Private space locked | U `SpaceLockTest`; E `user2` (manual, API 37) | — |

## Escape routes (H1)

| Route | Proven by |
|---|---|
| Volume keys | **E `escape`** (CORE-32a) |
| Power button | E `flow`/`screenoff` (screen off mid-ring, mission back on wake) |
| Back | **E `escape`: Back → still ringing, mission on top** (CORE-32a) |
| Home, Recents | **E `escape`: Home → mission back by itself; Recents → still sounding, RingService started, level held; leaving Recents → mission back** |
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
