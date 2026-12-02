# Sunrex reliability

The one rule: the alarm must ring every single time. This file lists every failure we know about,
how Sunrex detects it, how it recovers, and how that is tested. Tests: **U** = JVM/Robolectric unit test
(every push), **E** = emulator end-to-end (`.github/e2e/run.sh`, manual + nightly), **D** = verified on the owner's
Vivo V2453A (Android 16) via the event log.

| # | Failure | Detection | Recovery | Tested |
|---|---|---|---|---|
| 1 | App process killed / phone idle | — | `setAlarmClock` alarms wake the app; ringing runs as a foreground service | E (Doze run), D |
| 2 | Doze, battery saver, low battery | Battery level, charging, saver logged at every ring | Alarm-clock alarms are exempt; nothing to do but verify | E (deep Doze + saver + 5% battery) |
| 3 | Ringing service can't start (OEM blocks background start) | Exception from `startForegroundService` | Insistent full-screen notification that plays the alarm sound itself; opening it starts the service from the foreground | Code path; not reproducible on stock emulators |
| 4 | Main ring never started | Backup alarm 60 s later checks `RingLog` | Backup rings | U (merge/queue), E |
| 5 | Force-stop by the phone (Vivo "single-cleaner", swipe away) erases all alarms | On next start/boot: alarms missing from AlarmManager with no reboot (boot counter) | Re-arm everything, warning banner, "missed" notice for alarms that came due | U (missed alarm), E (force-stop), D |
| 6 | Reboot | `BOOT_COMPLETED` | Re-arm from Room | E (reboot run, all API levels) |
| 7 | Reboot, phone not unlocked yet (direct boot) | `LOCKED_BOOT_COMPLETED`, user locked | Re-arm from device-protected snapshot; ring path is direct-boot aware; built-in sound (media storage locked); one-time alarms switched off after unlock | E (API 34+, PIN set, rings before unlock) |
| 8 | Full-disk-encrypted phone with secure startup (Android ≤ 9) | — | None possible: Android itself waits for the PIN before starting. Alarms ring after the PIN | E (API 26 tests plain reboot) |
| 9 | Clock moved / time zone changed | `TIME_SET`, `TIMEZONE_CHANGED` | Re-arm for the new wall clock; alarms jumped over → "missed" notice ("the clock or time zone changed") | U (edge cases, missed alarm) |
| 10 | App update | `MY_PACKAGE_REPLACED` | Re-arm; force-stop check skipped (updates may drop alarms legitimately) | E (upgrade over the previous release in M2) |
| 11 | Exact-alarm permission revoked (Android 12) | `SecurityException` when arming; Settings check | Logged; Settings and first-run lead to the system screen | Code path |
| 12 | DST gap / overlap | — | Gap: ring at the first valid minute after it. Overlap: ring once, at the first | U (365-day simulation, 4 zones, all 128 day patterns) |
| 13 | Two alarms in the same minute | Same trigger minute while ringing | One ring, one mission; both marked started | U (RingService), E |
| 14 | Alarm due while another rings | Different minute while ringing | Queued; rings right after the mission, same screen with a fresh mission | U, E |
| 15 | Mission screen closed / lost focus | `onStop` while ringing; watchdog every 10 s | Sound keeps going; screen relaunched or full-screen alert re-posted | E |
| 16 | App crash / process death mid-ring | — | `START_REDELIVER_INTENT` restarts the service and the ring; mission progress kept if the screen was in the background | E (kill -9 mid-mission) |
| 17 | Rotation / dark mode mid-mission | — | Mission progress in saved state | E |
| 18 | Alarm volume too low | Volume < 50% at ring time | Raised to max while ringing, restored after; logged | U, E |
| 19 | Phone on silent / vibrate / DND | Mode logged at every ring | Alarm-usage sound and vibration ignore silent/vibrate; DND priority/alarms-only allow alarms. DND "total silence" mutes even alarms and no app can override it: logged as a warning | E (silent + DND priority) |
| 20 | Phone ringtone gone / unreadable / empty | `MediaPlayer` throws or has no audio | Built-in sound | U (sound plan) |
| 21 | Vivo "default alarm" plays silence | — | Built-in sounds are the default | D |
| 22 | Ring lasts past 30 min | — | Media player holds its own wake lock | Code review |
| 23 | Fell back asleep after the mission | "Still up?" 3 min later, 60 s to answer | Full re-ring with mission | E |
| 24 | Migration fails | Exception while opening Room | Pre-migration copy restored, error rethrown; data kept for a fixed update | U (failing migration restored) |
| 25 | Destructive migration added by mistake | CI grep | Build fails | CI (`checks.sh`) |
| 26 | New phone / restore | Restore agent | Only alarms restored; re-armed immediately; device state not restored | U (rules + re-arm) |
| 27 | Event log grows forever | — | Rotates at 64 KB, two files max | U |
| 28 | Another app pokes the exported receiver | Action not in the system set | Ignored and logged | Code + CI (2 exported components) |
| 29 | Network permission sneaks in via a library | APK permission dump | Build fails | CI (`check-apk.sh`) |

## Known limits (no code can fix these)

- **Force-stop** erases every alarm of any non-system app until it is opened again. Sunrex detects it and tells
  the user how to prevent it (lock in recents, allow background activity). The brand guide covers Vivo, Xiaomi,
  Samsung, Oppo/Realme/OnePlus, Tecno/Infinix/itel and Huawei/Honor.
- **Android 14 before the first unlock** plays the alarm but does not show full-screen alerts until unlock
  (Android 16 does). The test notes this instead of failing.
- **DND "total silence"** mutes alarms by design.
- **Background activity starts** are blocked on Android 14+, so the watchdog relies on full-screen alerts, which
  show over the lock screen but only as a heads-up while the phone is unlocked and in use.
