# Sunrex architecture

Single-module Android app: Kotlin, Jetpack Compose, Material 3, Room. No network, no analytics.
Package `com.runes.sunrex`. Everything that rings lives in `alarm/`, storage in `data/`, screens in `ui/`.

## The pieces

| Piece | File | Job |
|---|---|---|
| Alarm data | `data/Alarm.kt`, `AlarmDao.kt`, `AppDatabase.kt` | Room table `alarms` (time, repeat days, label, sound, snooze, skip). Migrations only, never destructive. |
| Migration safety | `data/DbSafety.kt` | Copies the DB file before a migration, restores it if the migration throws. |
| Restore | `data/RestoreAgent.kt`, `res/xml/*rules.xml` | Auto Backup copies only `sunrex.db`; after a restore the agent re-arms alarms. |
| Scheduler | `alarm/AlarmScheduler.kt` | Computes the next ring (`nextTrigger`, `nextRing`), arms it with `AlarmManager.setAlarmClock` plus a backup 60 s later, keeps a snapshot in device-protected storage, detects force-stops and missed alarms. |
| Receivers | `alarm/AlarmReceiver.kt`, `alarm/RescheduleReceiver.kt` | Alarm fired → start ringing. Boot / locked boot / time / time zone / app update → re-arm everything. Both do their work off the main thread (`goAsync`). |
| Ringing | `alarm/RingService.kt` | Foreground service (`mediaPlayback`): sound with volume ramp, vibration, wake lock, audio focus, watchdog, queue. |
| Ring screen | `ui/RingActivity.kt`, `ui/Mission.kt` | Full-screen activity over the lock screen. Missions (sums, shake, memory, typing), snooze (1 sum), "Still up?" check. |
| Standby | `alarm/StandbyService.kt` | Quiet "Next alarm" notification (`systemExempted`) while any alarm is armed. |
| Direct boot | `alarm/DeviceStorage.kt` | Device-protected storage for everything the ring path needs before the first unlock. |
| Diagnostics | `alarm/EventLog.kt`, `alarm/RotatingLog.kt` | On-device event log (Settings → Something wrong? → None of these → Copy log), rotated at 64 KB. |
| Missed notice | `alarm/MissedNotice.kt` | "You missed your 7:00 alarm" with the reason. |
| Setup | `ui/FirstRun.kt`, `ui/SetupGuide.kt`, `ui/Permissions.kt` | One-time permission screens, brand-specific battery-saver steps. |

## Scheduling

1. Saving an alarm (UI) → `AlarmViewModel.save` → Room → `AlarmScheduler.schedule(alarm)`.
2. `nextRing(hour, minute, days, skipAt)` = the first wall-clock match strictly after now on an allowed day,
   passing over one skipped ring. In a DST gap the time moves forward by the gap; in an overlap the first one is used.
3. `scheduleAt(id, at, …)` arms two `setAlarmClock` alarms: RING at `at`, BACKUP at `at + 60 s`.
   The extras carry id, time, label, sound and snooze info. The same facts go into the snapshot
   (`scheduler` prefs in device-protected storage): `at_`, `label_`, `sound_`, `snz_`, `days_`, `hm_`.
4. When a ring starts, `RingService.scheduleNext` arms the next occurrence (repeating) or switches the alarm off (one-time).
   Before the first unlock the database is locked, so the snapshot is used instead (`scheduleNextLocked`),
   and one-time alarms are switched off after unlock (`disable_` flags, applied in `rescheduleAll`).

Special ids: `-1` test alarm, `-2` the re-ring after a missed "Still up?", `-1_000_000 - id` snoozes
(their own slot, so re-arming the real alarm never cancels a snooze).

## Re-arming

`RescheduleReceiver` handles `LOCKED_BOOT_COMPLETED`, `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED`,
`MY_PACKAGE_REPLACED` and ignores anything else. `AlarmScheduler.rescheduleAll`:

- phone still locked → `rearmFromSnapshot()` (future alarms only) and stop;
- apply pending one-time disables;
- force-stop detection: alarms missing from AlarmManager without a reboot → banner + log;
- missed-alarm detection: a snapshot entry that came due and never rang → one notification;
- re-arm the pending test alarm and every enabled alarm from Room; update the standby notification.

Opening the app runs the same `rescheduleAll` (cheap safety net).

## Ringing state machine

```mermaid
stateDiagram-v2
    [*] --> Armed: schedule()
    Armed --> Ringing: RING alarm (AlarmReceiver → RingService)
    Armed --> Ringing: BACKUP alarm, only if the ring never started
    Armed --> Fallback: service start blocked
    Fallback --> Ringing: user opens the insistent alarm notification
    Ringing --> Ringing: same-minute alarm (merged)
    Ringing --> Queued: different-minute alarm arrives
    Ringing --> Snoozed: 1 sum solved (snoozes left)
    Snoozed --> Ringing: snooze alarm (own slot)
    Ringing --> NextInLine: mission solved, queue not empty
    NextInLine --> Ringing: queued alarm rings, screen stays, mission resets
    Ringing --> WakeCheck: mission solved, queue empty (check in 3 min)
    WakeCheck --> Done: "I'm up" within 60 s
    WakeCheck --> Ringing: no answer → re-ring (id -2), full mission again
    Ringing --> Ringing: screen closed or lost → watchdog brings it back
    Done --> Armed: next occurrence (repeating)
    Done --> [*]: one-time alarm switched off
```

While ringing, `RingState` (a process-wide object) holds: `ringing`, `label`, `alarmId`, `sound`, `snooze`,
`serial` (bumped per ring so the mission resets), `queued`, `screenVisible`, `dismissing`.

## Missions

`MathMission.next()` = two-digit `a ± b` (10..89, subtraction never negative); `PROBLEMS = 3`;
`isCorrect(problem, typed)`. `Mission` keeps progress in `rememberSaveable`, so rotation, theme changes and
background process death don't lose it. Snoozing needs one sum, stopping needs all three.

`alarm/MissionPick.kt` keeps each alarm's mission and level in device-protected storage, so it is known before the first unlock;
anything missing or unknown means the normal sums. `alarm/MovesMissions.kt` holds shake and memory. Every mission offers sums as a way out.
`ui/AskedAlarm.kt` reads "set an alarm" requests from other apps: they only fill in the editor, the user saves.

## Build and test

- Build types: `debug` (the APK on the phone, fixed public debug key, versionCode = Actions run number),
  `e2e` (CI only: debug + an adb test hook `E2eHooks` + LeakCanary).
- Every push: ktlint, detekt, safety checks (`.github/checks.sh`), JVM + Robolectric tests, debug and e2e builds,
  permission audit of the APK (`.github/check-apk.sh`). Push to `main` also publishes the APK to the `latest` release.
- Emulator e2e (`.github/workflows/e2e.yml`, `.github/e2e/`): manual + nightly (newest API) + weekly (all levels).
