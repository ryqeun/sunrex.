# E2e flake ledger (CORE-42)

Rule: a check that fails and then passes on a re-run is a bug (in the app or in the test), never something to
re-run until green. Each row says what failed, where, and the fixed cause. Infra failures before any check ran
(e.g. Maven Central answering 429 while building the APKs) are listed separately: they say nothing about a check.

## Checks that went red without an app bug (overnight Dec 4 → 5, 2026)

| Check | API | Run / seed | Cause | Fix |
|---|---|---|---|---|
| `latency_ok` (ring screen latency) passed on the wrong line | all | sharded 47393604268 | Read an *older* ring's latency line when `overlay` wasn't the first scenario on its shard | `bf1cced`: waits for this ring's own line |
| Upgrade test: "Add alarm" not found | 26 | sharded 47393604268 | Ran on a just-booted emulator (one shard per emulator) | `bf1cced`: settle (boot done, auto-time off, display awake) before any scenario |
| PERMS "0 banners" passed for the wrong reason, then others failed | 34/37 | sharded 47393604268 | `uiautomator dump` printed ERROR (exit 0) and the previous dump was read | `99d9d4b`: a failed dump reads as empty; PERMS first checks the alarm list is on screen |
| tz `clock_plus` jumped by the zone offset | 26 | sharded run (CORE-22b) | No `date @N` on API 26; the local-time fallback was off by the zone offset | `ebc6645`: sets the clock in UTC |
| chaos: mission not solved after a random rotate | 34 | seeds 1796392820 (round 7), 527049984 (round 8) | The e2e driver lost the sum while scrolling the landscape keypad (the app rang and showed the mission) | `a595745`, `f889534`: type-then-verify, solve in portrait like the main scenario; replays 47400968497 / 47400974163 0 FAIL, fresh seed 1796412614 (47407908782) 0 FAIL |
| flow "rings-in shown" (the ~4 s "Rings in" message) | 34 | standby-off sharded 48751508565 (2 re-runs green: 48756471408) | Saving took ~12 s of screen dumps before the check began, so the message could be gone already | `editor_closed` notes the message in the same dump that sees the editor close |
| Upgrade test: "alarm saved in the published app" (editor never opened) | 34 | sharded 48758228043 | The tap on "+" was lost (screenshot: main screen, no editor); `flow` already retried it, the upgrade block did not | `open_editor` (up to 3 taps) moved to lib.sh, used by both; its own check |
| Upgrade test: "editor opens in the published app" ("Add alarm" not found) | 34 | sharded 48761996244 | The published app's setup flow came up after `open_app` had already seen the list (screenshot: "Setup 1/3") | `open_editor` skips a setup screen before each tap |
| monkey "app survives 20k events" | 37 | sharded 48765385280 | The **launcher** crashed (NPE in its search box) on a monkey key event at 15570/20000; monkey stops on any app's crash. No Sunrex crash/ANR (its own logcat check passed) | `run_monkey` goes on with the remaining events (next seed) after another app's crash; the check fails on any Sunrex crash/ANR, or a last part that did not finish |
| faults `prefs`: mission solved / quiet | 26 | 47417565479, 47432019937 | Knock-on of the `crash` case before it: the frozen crashed ring #8 resumed at that moment and took the screen | App fix CORE-33 `b2187d9` (crash mid-ring no longer freezes behind the crash dialog) |
| fuzz: "nothing else happened" | 26/34/37 | 47434928554 | Test spec: opening the launcher logs "app opened" and re-arms the same alarm (same time), which the first version counted as a change | `92b58d8`: receiver and launcher checked apart; the launcher may only log "app opened" + the unchanged schedule line. Green on all: 47437211111 |
| Upgrade test: "published app armed the alarm" (then "still armed/listed after the upgrade") | 34 | sharded 47440259366 | "Save" was tapped but the editor stayed open (screenshot), so no alarm existed; the check only proved the tap was sent. Passed on 34 in 47416102417 and the nightly | CORE-42 (session 05:37): `save_alarm` taps Save only once its place is stable and the check now requires the editor to close (stricter; also used by flow and RTL); on failure it logs the focused window |
| chaos: "solved" / "quiet" in the /data-fill rounds only | 37 | seeds 1314575797 (47448820333), 1089398935 (47448827994), 432875396 (47448835336) | The mission was on screen (screenshot) but every `uiautomator dump` read empty: with /data nearly full API 37 writes an empty ui.xml without an error | CORE-41 `0ae7c3d`: `ui()` streams the dump from /dev/tty when the file is empty; replays of the 3 seeds: 47454797075, 47454805244, 47454812923 |

None of these was fixed by re-running: each cause was found in the logs and fixed in the test or the app.
| `fuzz: not ringing` red, then "the armed alarm still rings" passed 17 s before the alarm time | 34, 37 | 47466036068 | `ringing()` grepped `dumpsys activity services` for the name RingService; the CORE-36 second app's refused start left a (never started) RingService record there. Nothing rang (event log). The early pass was the dangerous half | `1897d2e`: `ringing()` needs the record to say started |
| `backup: both alarms listed` | 34, 37 | 47465332387 | `solve_rest`'s look for a sum swiped down after the ring screen closed and pulled the quick-settings shade over the app | closes the shade before opening the app (CORE-35) |
| `fuzz: second app: 4 receiver intents logged as ignored` (8) | 34 | 47467548664 | Android created the second app's activity twice, so it sent everything twice (its own log shows two runs); Sunrex ignored all 8 correctly | the second app runs once per process |
| `queue crash: second alarm waits in line` / `line restored` | 34 | scoped 48849060849 | Test timing: the two alarms were added at 18:45:59 and 18:46:01, so the second landed on the next minute (18:48) and came due after the 100 s wait. The event log shows it queued at 18:48:00 and rang after the first mission, never reported missed | `queue_round` adds both alarms before second 45 of a minute (L1 run) |
| `SpaceLockTest.lockedSpaceIsNotAForceClose` (unit, ~1 in 3 full runs); once the test JVM exited with code 10 | JVM | android 48860248909, local | Every Robolectric test makes a new Application, and each installed the crash handler on top of the last one; one stray background exception (a direct `RescheduleReceiver.onReceive` call, where `goAsync()` is null) then went through hundreds of stacked handlers: hundreds of "CRASH" traces pushed the test's own lines out of the 300-line log tail, and with a ring flag left set, a layer ended the JVM | the crash handler replaces its own earlier copy instead of stacking (`CrashLogTest.installedAgainInTheSameProcessRecordsAndPassesOnOnce`), `finish()` is null-safe; SpaceLockTest checks only its own lines and prints the log tail if they are gone (L5) |
| `oldapk-db: database migrated to v3` | 26 | sharded 48960732886 | Checked right after "armed": the kill loop ended the upgrade's start before its first database open (the alarm is armed from the snapshot), and Room migrates on open. The alarm rang and was solved | the version is logged there and required after the ring (which opens the database), plus a new check that the alarm row survived the migration (L2) |

## Infra (no check ran)

| What | Run | Note |
|---|---|---|
| lifecycle shard 4: Maven Central 429 (8 shards resolving at once) | 48849055690 | `lifecycle` warm-up step with retries, at most 4 shards at a time (L1 run) |
| e2e APK build: Maven Central 429 | 47434928554 (first attempt) | Build job re-run (rerun-failed-jobs); no check had run |
| mutation group 2 + lifecycle shard 2: Maven Central 429 | 48939162330, 48959117856 | the warm-up now fails instead of passing silently (`2eb38e5`); mutation jobs start after the lifecycle shards, 6 tries with 1–7 min back-off, and still run if a shard failed (L3) |
| e2e oldapk 37: SDK download "Premature EOF" | 48860263297 | system image download cut off before any check ran |
