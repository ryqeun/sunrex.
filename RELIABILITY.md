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
| 5 | Force-stop by the phone (Vivo "single-cleaner", swipe away) erases all alarms | On next start/boot: alarms missing from AlarmManager with no reboot (boot counter): our alarm PendingIntent gone, **or** (CORE-33, Android 8 keeps the PendingIntents) `getNextAlarmClock()` later than our earliest armed alarm / none. Re-arms run one at a time (CORE-33: two at once reported a missed alarm twice) | Re-arm everything, warning banner, "missed" notice for alarms that came due | U (`MissedAlarmTest`), E (`escape`: force-stop with alarms armed → re-armed, ERASED, missed once with the force-close reason, notification, banner; `resume`), D |
| 6 | Reboot | `BOOT_COMPLETED` | Re-arm from Room | E (reboot run, all API levels) |
| 7 | Reboot, phone not unlocked yet (direct boot) | `LOCKED_BOOT_COMPLETED`, user locked | Re-arm from device-protected snapshot; ring path is direct-boot aware; built-in sound (media storage locked); one-time alarms switched off after unlock; mission screen opened directly ("Display over other apps") since Android 14 holds full-screen alerts until unlock | E (API 34+, PIN set, rings and shows the mission before unlock) |
| 8 | Full-disk-encrypted phone with secure startup (Android ≤ 9) | — | None possible: Android itself waits for the PIN before starting. Alarms ring after the PIN | E (API 26 tests plain reboot) |
| 9 | Clock moved / time zone changed | `TIME_SET`, `TIMEZONE_CHANGED` | Re-arm for the new wall clock. **A2 (2026-12-11):** an alarm or snooze the clock jumped past rings at once (row 55); an alarm that really came due in real time and never rang → "missed" notice ("the clock or time zone changed") | U (edge cases, missed alarm, `ClockJumpTest`), E (`tz`) |
| 10 | App update | `MY_PACKAGE_REPLACED` | Re-arm; force-stop check skipped (updates may drop alarms legitimately) | E (upgrade over the previous release in M2) |
| 11 | Exact-alarm permission revoked (Android 12) | `SecurityException` when arming; Settings check | Logged; Settings and first-run lead to the system screen | Code path |
| 12 | DST gap / overlap | — | **Rule (CORE-17, unchanged code, this row corrected):** gap: the alarm rings once, moved forward by the gap length (02:30 → 03:30 EDT for New York's 1-h gap; 02:15 → 02:45 for Lord Howe's 30-min gap), never at a time that doesn't exist (the row used to say "first valid minute", i.e. 03:00: wrong, the code always did gap-length). Overlap: rings once, at the first (summer-time) occurrence; the repeated hour stays quiet. A zone change mid-ring doesn't stop or restart the ring | U (365-day simulation, 4 zones, all 128 day patterns; CORE-18 property test: 20k seeded cases over every zone, 2026–2045), E (`tz` scenario, API 34 + 37: New York gap + overlap, Dhaka → London → Kathmandu → Lord Howe, Lord Howe gap, zone change while ringing) |
| 13 | Two alarms in the same minute | Same trigger minute while ringing | One ring, one mission; both marked started | U (RingService), E |
| 14 | Alarm due while another rings | Different minute while ringing | Queued; rings right after the mission, same screen with a fresh mission | U, E |
| 15 | Mission screen closed / lost focus | `onStop` while ringing; watchdog every 10 s | Sound keeps going; screen relaunched or full-screen alert re-posted | E |
| 16 | App crash / process death mid-ring | Restart seen via redelivery flag or `RingLog` (ring started, not finished); every screen route logged | `START_REDELIVER_INTENT` restarts the service; a ring-guard alarm 30 s ahead (re-armed by the watchdog) restarts it if Android delays the restart (seen: 78 s on API 37); fresh full-screen alert + direct start + screen wake (≤ 13); mission progress kept on disk per ring | U (guard armed/cancelled), E (kill -9 mid-mission: sound, screen and progress back by themselves) |
| 17 | Rotation / dark mode mid-mission | — | Mission progress in saved state | E |
| 18 | Alarm volume too low | Volume < 50% at ring time | Raised to max while ringing, restored after; logged | U, E |
| 19 | Phone on silent / vibrate / DND | Mode logged at every ring | Alarm-usage sound and vibration ignore silent/vibrate; DND priority/alarms-only allow alarms. DND "total silence" mutes even alarms and no app can override it: logged as a warning | E (silent + DND priority) |
| 20 | Phone ringtone gone / unreadable / empty | `MediaPlayer` throws or has no audio | Built-in sound | U (sound plan) |
| 21 | Vivo "default alarm" plays silence | — | Built-in sounds are the default | D |
| 22 | Ring lasts past 30 min | — | Media player holds its own wake lock | Code review |
| 23 | Fell back asleep after the mission | "Still up?" 3 min later, 60 s to answer | Full re-ring with mission | E |
| 24 | Migration fails | Exception while opening Room | Pre-migration copy restored, error rethrown; data kept for a fixed update | U (failing migration restored) |
| 25 | Destructive migration added by mistake | CI grep | Build fails | CI (`checks.sh`) |
| 26 | New phone / restore | Restore agent | Only alarms restored; re-armed immediately; device state not restored | U (rules + re-arm + old-version restore), E `backup` |
| 27 | Event log grows forever | — | Rotates at 64 KB, two files max | U |
| 28 | Another app pokes the exported receiver | Action not in the system set | Ignored and logged | Code + CI (2 exported components) |
| 29 | Network permission sneaks in via a library | APK permission dump | Build fails | CI (`check-apk.sh`) |
| 30 | Uncaught crash anywhere | `UncaughtExceptionHandler` | Stack trace written synchronously to the event log, then the normal crash; Copy log says "Sunrex crashed last time". **While ringing (CORE-33):** not handed to Android (on Android 8 and phones with crash dialogs its handler froze the process behind "Sunrex has stopped": mission gone, ring guard blocked, e2e run 47432019937); the unsolved ring is re-armed ~1.5 s out via the ring-guard alarm and the process ends like a kill, so the ring and mission come back (row 16). Trade-off: such crashes don't reach Play vitals; the event log keeps them | U (`CrashLogTest`), E (`faults` crash) |
| 31 | Disk full / database broken while ringing | Exception from Room or the log write | Ring runs from the alarm's intent extras; next alarm re-armed from the device-protected snapshot; log writes never throw | U (throwing database, unwritable log) |
| 32 | Notifications or the "Ringing alarms" channel switched off | `areNotificationsEnabled`, channel importance `NONE` | Warning at every ring; banner, Settings check and first run lead to the system screen; a deleted channel is re-created | U |
| 33 | Exact-alarm permission granted later (Android 12) | `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` | Re-arm at once (no false force-stop warning) | U |
| 34 | Language changed | `LOCALE_CHANGED` | Channel and standby notice re-posted in the new language | U |
| 35 | Alarm during a phone or VoIP call | Audio mode checked every 2 s | Quiet tone (10%) + vibration during the call, full ramp after it; audio outputs (speaker, Bluetooth, wired) logged at every ring | U |
| 36 | App put in the "restricted" bucket or background-restricted | `appStandbyBucket`, `isBackgroundRestricted` | Logged at every ring and in Copy log; banner with a Fix button | U |
| 37 | Ring starts late | Event log records sound and screen delay after the alarm time | e2e fails above 5 s (sound) / 10 s (screen) | E |
| 38 | Crash or ANR under random input | — | — | E (monkey: 20k events + 5k on the ringing mission, weekly) |
| 39 | Room schema changed without a migration | Exported schema differs from the committed one | Build fails | CI |
| 40 | Release build (R8) strips something the ring path needs | Full e2e suite runs on the release APK | Keep rules | E |
| 41 | Phone hides the ring screen (Vivo/Xiaomi/Oppo own "lock screen" / "background pop-up" switches) | Screen check: ring screen not resumed with the display on 15 s after every ring or test ring; Vivo provider / MIUI app ops read where possible | Log "ring screen blocked by phone", banner → guide with the lock-screen steps marked, deep link to the maker's permission page; full-screen alert, direct start, retry when the display turns on | U (screen check, maker switches), E (routes blocked → detected) |
| 42 | Screen off + PIN at ring time | — | Full-screen alert + direct start; screen shown over the lock screen | E (API 34, 37: ring screen resumed while locked within 10 s) |
| 43 | Nobody solves the mission | Ring cycle checked every 10 s | 30 min continuous, then 5 min in every 10 min until 3 h after the alarm; stops early on ≤ 5% battery (not charging) after the first 30 min; missed notice + log either way; screen dims after 2 min | U (cycle timing), E (manual 60-min run) |

| 44 | Volume keys lower the ringing alarm | Alarm-stream volume change broadcast + every 10 s check while ringing | Ring screen eats the volume keys; from the lock screen or another app the alarm volume is put back at once (logged) | U (VolumeGuard, ring screen keys), E (`escape`: keys on the ring screen, alarm stream lowered from Home) |
| 45 | Phone clock changed during a ring (to end the 3 h cycle early) | — | Ring cycle counted on the monotonic clock, not the wall clock | U, E (`escape`: clock +3 h 5 min mid-ring, still ringing, no ring end) |
| 46 | Reboot or force-stop during an unsolved ring | Ring in progress kept in device-protected storage until solved, snoozed or ended | Rings again on boot (before first unlock too) or on the next app start, if within 3 h of the alarm time | U, E (`resume`: force-stop then reboot mid-ring; since CORE-2 the mission must come back by itself after the reboot, API 34 run 47165512374). Real phones (CORE-16): force-stop mid-ring by `.github/browserstack/forcestop.py` (`browserstack.yml`, `appium=true`); **reboot mid-ring can't be done on BrowserStack** (no reboot in App Automate or App Live): owner on the Vivo by hand |
| 47 | Another app's overlay answers the sums (tapjacking) | Touches arriving through another app's window | Dropped; the user is told once per ring to turn off the screen filter or bubble | U |
| 48 | Alarm rings within a minute or two of a reboot (Android 15+) | Android refuses to start a media-playback foreground service from the boot broadcast window | Ring service starts as system-exempted instead (allowed for exact-alarm apps); logged | U, E |
| 49 | **Default enforcement checked on the API 37 emulator (CORE-7, 2026-12-04); test mode `enable`/`throw` still to do on a real Android 17 phone:** background-audio hardening silences a ring whose service was started from the boot path (resume after reboot, rows 46/48) or without "while-in-use" rights | Android fails silently: no sound, `requestAudioFocus` returns FAILED, `setStreamVolume` ignored; `dumpsys audio` shows an `AudioHardening` entry | Docs waive it for apps with the exact-alarm permission playing `USAGE_ALARM` (Sunrex does both), but the same page says test mode `enable` enforces it even then: unclear. Check: `adb shell cmd audio set-enable-hardening enable` (and `throw`), then `resume` + `reboot` + `flow` e2e on API 37; log the focus result at every ring | e2e `AUDIO_HARDENING=enable` run 47194290302 and `throw` run 47194294950 (flow incl. kill -9 restart, resume after reboot, reboot before unlock): sound on, alarm player `mutedState:none`, no `AudioHardening` entry for Sunrex, no crash. **Test mode was NOT active:** the API 37 emulator's audio service has no shell commands (`cmd -l` omits it, even as root), so `set-enable-hardening` was a no-op (`mHardeningOverride=0`; runs 47217980003, 47219670465, 47221251376). What is proven: under Android 17's default enforcement (`autoPublicVolumeApiHardening:true`) the ring is not muted. Strict mode: real Android 17 phone. CORE-15: `RealPhoneHardeningTest` (androidTest) runs `enable`/`throw` from inside the test on a real phone (Test Lab newest Pixel + Samsung, BrowserStack artifact) and skips where the command is missing |
| 50 | **Default enforcement checked on the API 37 emulator (CORE-7); test mode not applied, see row 49:** alarm-volume raise and VolumeGuard (row 44) ignored in the background | Same hardening covers `setStreamVolume` on `STREAM_ALARM`; it fails silently | Log the alarm volume read back after each set (already logged at ring start: "alarm volume x/7"); e2e above | Same runs as row 49: every ring had sound on and an unmuted player; the e2e does not read the volume back (the ring log line "alarm volume x/7" does) |
| 51 | **Checked on the API 37 emulator as far as it goes (CORE-11, 2026-12-04); the limiter itself only on a real Android 17 phone:** memory limiter kills the ring process on low-RAM phones | `ApplicationExitInfo` reason OTHER, "MemoryLimiter:AnonSwap" (Copy log shows the last exit reason) | Ring guard + resume (rows 16, 46) bring it back. e2e `memlimit` scenario (manual): reads the limiter, rings, applies pressure, limits / kills the ringing process, checks it comes back | Runs 47278703771, 47281686853, 47283689616 (API 37, 0 FAIL): the limiter **exists** (`am memory-limiter status/ignore/manual <PID> <PERCENT>`, flags `memory_limiter_enable/swap/trigger/default_app_limits=true`) but **reports "disabled" on the emulator**, so even `manual <pid> 1` (1% of RAM) didn't kill: not testable here. Proven: a ringing Sunrex uses **27 MB PSS, 0 swap** (the limiter targets anon+swap growth); it keeps ringing through `send-trim-memory COMPLETE` and `memory-factor CRITICAL`; after the same abrupt end (SIGKILL) sound is back in < 25 s and the mission shows by itself. The `ram` input ("1024M" or "1024") didn't shrink the API 37 image (4 GB). Real phone: `adb shell am memory-limiter manual $(pidof spry.sunrex) 1` while ringing |
| 52 | **Checked (Android 17, target 37):** `IntentSender` background-start mode `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` deprecated | — | Not used: Sunrex sets no background-start mode on any PendingIntent (grep, 2026-12-03) | — |
| 53 | **Checked (Android 17):** large screens (≥ 600 dp) ignore orientation locks | — | Ring screen sets no orientation; it scrolls (D5) | — |
| 54 | **Checked on the API 37 emulator (CORE-21, 2026-12-04):** Sunrex installed in a **private space** (Android 15+) or second user, alarm armed, then the space is locked/stopped | The space's apps stop with it: Android drops its alarms (`dumpsys alarm` lost the RING alarm on `am stop-user`); nothing rings, nothing is shown at the time | No new UI. When the space runs again the space's own boot broadcast came late (> 2 min) on the emulator; at the latest when Sunrex is opened in the space, the existing paths run: the **missed-alarm notification** (channel `missed`) is posted in the space ("the phone never delivered it"), and the alarm is re-armed. **CORE-27:** Sunrex tells a locked space from a force-close (exit reason `USER_STOPPED`, or a profile with no exit record since arming): it logs `exit: space locked` and shows **no** "force-closed" banner (a force-stop, reason `USER_REQUESTED`, still does). Tests: `SpaceLockTest`, e2e `user2` checks | e2e `user2` (manual): run 47354367471 (private profile created with `pm create-user --profileOf 0 --user-type android.os.usertype.profile.PRIVATE`; rang 158 ms after its time while running; stopped while armed: no ring; missed notification in user 10 after opening). **Advice for users: keep the alarm app outside the private space** |
| 55 | **A2 (2026-12-11):** the clock is moved forward past an armed alarm or a pending snooze | `TIME_SET` / `TIMEZONE_CHANGED`, and the monotonic clock (same boot) says the alarm isn't due yet in real time | Rings at once, once, with the mission, on its own alarm-clock slot (so re-arming its next time can't replace it); log line "clock moved past #id … ringing it now". A real miss (due in real time, never rang), an app start or a reboot still give the missed notice. DST rules (row 12) unchanged | U `ClockJumpTest`; E `tz` (+15 min past an alarm and past a snooze: rings, mission, rang once, nothing reported missed) |
| 56 | **A1 (2026-12-11):** Android erased a pending snooze, "Still up?" check or its re-ring (force-stop, reboot, process loss) | Same as rows 5/6 | Every saved future ring is re-armed from the device-protected snapshot on app start / boot, then database alarms; the "Still up?" check is saved too (one overdue < 3 h shows at once, older is dropped and logged) | U `RestartRearmTest`; E `rearm` (force-stop → app start, reboot: snooze + check re-armed at their times, both fire) |
| 57 | **A4 (issue #9, 2026-12-11):** an alarm queued behind a ring is lost when the process dies mid-ring | — | The queue is saved next to the unsolved ring (device-protected) and restored by the next ring process; if the cut-off ring is past its 3 h window, the waiting one takes over | U `RingQueueTest`; E `queue` (two alarms 1 min apart, kill -9 and an injected crash mid-ring: the second still rings) |
| 58 | **A3 (2026-12-11):** a Sunrex task removed from recent apps while ringing (Vivo: that force-stops the app) | — | While ringing the main screen's task is hidden from recent apps (the ring screen never is listed), shown again after (Android 10+ may drop the hidden task meanwhile; the next app start lists Sunrex again); setup asks to lock Sunrex in recent apps on brands that need it, and asks again after a detected force-stop. The ring guard (row 16) still covers a kill | U `RecentsGuardTest`, `PermissionStateTest`; E `escape` (API 29+: main task not in the visible recent tasks while ringing, back after). **The OEM force-stop itself: real phone only** (VIVO-TEST steps 9–11) |
| 59 | **A5 (issue #7, 2026-12-11):** Play may not accept `systemExempted` for the idle "next alarm" notice | — | Build switch `STANDBY_SERVICE` (default on, as shipped); `off` builds the app without StandbyService for an A/B run | U `StandbyServiceTest`; E full suite with `standby=off` (HANDOFF notes). Real-phone A/B: owner |
| 60 | **A7 (issue #10, heads-up, 2026-12-11):** Android 18 applies RAM-tiered soft memory limits (cgroup v2 `memory.high`) to processes with no visible UI running `mediaPlayback` or `systemExempted` foreground services, for **all apps regardless of target SDK**; exceeding it can end the process under pressure (`ApplicationExitInfo.REASON_MEMORY_LIMITER`) | Exit reason in Copy log | Ring guard + resume (rows 16, 46) and the saved queue (row 57) bring the ring back; a ringing Sunrex used 27 MB PSS on API 37 (row 51). Source: developer.android.com/about/versions/18/features-and-changes | **TODO:** no API 38 emulator image exists yet (checked 2026-12-11, all SDK channels). When it does: add an API 38 shard (`memlimit`, `resume`, `queue`) and check with `am memory-limiter status`, `dumpsys meminfo spry.sunrex` (Limit row) and `am memory-limiter manual <PID> <MB>` on the R8 build |

## Permissions audit (PERMS-1, 2026-12-04)

Every permission the manifest held on 2026-12-04, what it is for, what breaks without it, and the call. Rule: drop one
only if nothing is lost and the full e2e (26/34/37) + `soak` + `resume` stay green without it.

| Permission | Why | Without it | Call |
|---|---|---|---|
| `SCHEDULE_EXACT_ALARM` (maxSdk 32) | Exact `setAlarmClock()` on Android 12 (API 31–32), where `USE_EXACT_ALARM` doesn't exist | Android 12 phones can't set any alarm (`SecurityException`) | Keep |
| `USE_EXACT_ALARM` | Exact alarms on Android 13+, granted at install for alarm clocks; also what makes `systemExempted` legal | No alarm rings on time on 13+; standby service and boot-window ring fallback lose their type | Keep |
| `POST_NOTIFICATIONS` | Ringing notification (Stop, full-screen intent), standby notice, missed/unsolved alerts | Android 13+: no ring notification, so no full-screen alarm screen; sound still plays | Keep |
| `USE_FULL_SCREEN_INTENT` | Ring screen over the lock screen | Locked phone: heads-up only, mission not shown | Keep |
| `SYSTEM_ALERT_WINDOW` | Opens the ring screen itself when the phone (Vivo) drops full-screen alerts, and before first unlock on Android 14 | On those phones the mission never appears by itself (H2, row 41) | Keep (user can skip) |
| `RECEIVE_BOOT_COMPLETED` | Re-arm after reboot, resume a ring cut by a reboot | Every alarm lost after a restart | Keep |
| `FOREGROUND_SERVICE` | Base permission for both foreground services | Ring service and standby service can't start | Keep |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Ring service type: plays the alarm until solved | Ring service can't start as media; `systemExempted` alone would misdescribe a playing service to Play and to Android 17 audio hardening (rows 49–50) | Keep |
| `FOREGROUND_SERVICE_SYSTEM_EXEMPTED` | Standby "next alarm" service (keeps the process eligible on Vivo/Xiaomi) and the ring service when Android 15+ refuses media playback right after boot (row 48, a real crash on API 37) | Alarm right after a reboot crashes the ring service; aggressive phones freeze Sunrex between alarms | Keep |
| `VIBRATE` | Vibration while ringing, quiet-in-a-call ring | No vibration; on silent/DND-alarms-only setups the phone only rings | Keep |
| `WAKE_LOCK` | Partial wake lock while ringing, `MediaPlayer.setWakeMode`, screen wake lock to light the display | CPU can sleep mid-ring (sound stops on some phones), display stays dark | Keep |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Only lets the app show the one-tap "Let app always run in background?" dialog | Nothing the alarm needs: `setAlarmClock()` alarms already wake the phone out of Doze, and the same "Unrestricted" setting is reachable without the permission (Android 12+: App info → App battery usage → Unrestricted; older: the battery optimisation list, `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`). Play restricts the permission to listed use cases and alarm clocks aren't on that list. Cost: one more tap for the user | **Drop** (PERMS-1); the setup step opens App info / the list instead |

Not a permission but read by the app with none: Vivo's lock-screen / background pop-up switches (`<queries>` for the
Vivo permission provider), MIUI's private app ops.

## Escape routes while ringing (H1 audit, 2026-12-03)

| Route | Result |
|---|---|
| Volume keys | **Blocked**: eaten on the ring screen; anywhere else the alarm volume is put back at once (row 44) |
| Power button | **Blocked**: the display goes off but the ring goes on; the screen comes back when the display turns on |
| Back | **Blocked**: ignored on the mission screen |
| Home, Recents, switching apps | **Blocked**: the ring goes on and the mission comes back within 10 s (over other apps with "Display over other apps", else as a full-screen alert) |
| Swipe away from Recents | **Blocked**: no Sunrex task is listed in Recents while ringing (the ring screen never; the main screen hidden for the ring, A3, row 58); if a phone kills the app, the ring guard rings again within 30 s with progress kept (E) |
| Notification shade | **Blocked**: the ring notification has no Stop or Snooze action; dismissing it (allowed on Android 14+) doesn't stop the ring service |
| Quick settings: airplane mode | **No effect**: alarms need no network |
| Quick settings: Do Not Disturb | **Can't block** if the user's DND settings exclude alarms (Android limit; overriding DND needs a permission Sunrex doesn't ask for). DND with alarms allowed (the default) still rings (E) |
| Changing the phone's clock | **Blocked**: the ring goes on and the 3 h cycle uses the monotonic clock (row 45) |
| Force-stop from App info | **Can't block** (Android limit): everything stops until Sunrex is opened; then the ring resumes if within 3 h (row 46) |
| Reboot | **Resumes**: the ring comes back on boot, even before the first unlock, within 3 h (row 46) |
| Safe mode | **Can't block** (Android limit): third-party apps don't run in safe mode; the ring resumes after a normal reboot within 3 h |
| Uninstall | **Can't block** without device-admin rights (not asked for): possible in the 10 s before the mission comes back |
| Screen pinning | **Can't block** (Android limit): a pinned app keeps the mission away, but the alarm keeps sounding; the mission comes back when unpinned |
| Another app answering for you (overlay) | **Blocked**: touches through other apps' windows are dropped (row 47) |

## Known limits (no code can fix these)

- **Force-stop** erases every alarm of any non-system app until it is opened again. Sunrex detects it and tells
  the user how to prevent it (lock in recents, allow background activity). The brand guide covers Vivo, Xiaomi,
  Samsung, Oppo/Realme/OnePlus, Tecno/Infinix/itel and Huawei/Honor.
- **Android 14 before the first unlock** does not show full-screen alerts until unlock (Android 16 does). Sunrex
  opens the mission itself when "Display over other apps" is allowed; without it, the alarm rings and the mission
  appears after unlock.
- **DND "total silence"** mutes alarms by design.
- **Background activity starts** are blocked on Android 14+, so the watchdog relies on full-screen alerts, which
  show over the lock screen but only as a heads-up while the phone is unlocked and in use.
- **Phone makers' own pop-up switches** (Vivo, Xiaomi, Oppo) can hide the ring screen whatever Android allows. Only
  the user can turn them on; Sunrex detects the hidden screen (row 41) and leads them to the switch.
- **"Turn screen on" (Android 14+)** wakes the display but does not bring the ring screen past a blocked route
  (measured, e2e run 47075709322), and has no public settings page, so Sunrex doesn't ask for it.

## Signing keys (C3)

Losing or changing a signing key means updates no longer install over the app, and uninstalling wipes alarms.

- **Test builds (debug, release from Actions):** signed with `app/debug.keystore`, committed on purpose (public key,
  password `android`). Every Actions APK installs over the previous one. Never use this key for Google Play.
- **Google Play (owner said yes, 2026-12-03; workflow `.github/workflows/play.yml`):**
  1. Enrol in **Play App Signing**: Google holds the real app-signing key; we only hold an **upload key**. A lost upload
     key can be reset by Google support; a lost app-signing key could not.
  2. The owner sets secret `UPLOAD_KEY_PASSWORD`, runs the workflow once with `create-key`, downloads the encrypted
     zip (same password), and pastes `upload.jks.base64.txt` as secret `UPLOAD_KEYSTORE_B64`. The key never touches
     git or a log; the job refuses to make a second key. After that, every push to main builds `sunrex-play.aab`
     signed with the upload key. The sideload `sunrex.apk` keeps the fixed test key.
  3. **Backup for the owner** (no PC needed): keep `upload.jks` plus its passwords in two places he controls, for example
     the private Gmail's Google Drive and an offline copy (USB stick or printed base64 + passwords in a safe
     place). Write down: keystore password, key alias, key password, and the SHA-256 fingerprint Play Console shows.
  4. The applicationId is `spry.sunrex` (decided 2026-12-03); the first Play upload fixes it forever.
  5. A phone with an Actions build (debug key) can't update to the Play build in place: it must be uninstalled first,
     which wipes alarms, so the owner re-creates them once after switching.
