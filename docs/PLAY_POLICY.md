# Google Play declarations for Sunrex

Texts to paste into Play Console (App content → declarations) at the first upload. CI (`.github/play-check.sh`)
fails if the release APK declares a foreground-service type or special permission that has no text here.
Keep each text true to what the code does; Play reviewers compare it with the app.

## Foreground service types (Play Console → App content → Foreground service permissions)

### `mediaPlayback` (RingService)
**What it does:** Plays the alarm sound and vibration from the moment the alarm goes off until the user solves the
wake-up mission. The user starts it by setting the alarm; it runs only while an alarm is ringing.
**Why it can't be deferred or interrupted:** An alarm clock must make sound at the exact minute and keep making it
until the user is awake. If the system paused or delayed it, the user would oversleep.
**User impact if stopped:** The alarm goes silent and the user misses their wake-up.
**Video:** screen recording of an alarm ringing over the lock screen, the mission, and the sound stopping when solved.

### `systemExempted` (StandbyService)
**What it does:** Shows one quiet, low-priority "Next alarm at 7:00" notification while at least one alarm is set,
so phones with aggressive battery managers don't freeze or kill the alarm app before the alarm time.
**Why `systemExempted`:** Sunrex is an alarm clock that holds `USE_EXACT_ALARM`; Android allows exact-alarm apps to
use this type. It plays nothing and does no work; it only keeps the process eligible to ring.
**User impact if stopped:** On some phones (Vivo, Xiaomi, Oppo and others) the alarm may not ring.

### `systemExempted` (RingService, fallback only)
**What it does:** The same ring as above. Android 15+ refuses a `mediaPlayback` service started in the first moments
after a reboot; an alarm due then (or a ring cut off by the reboot) starts as `systemExempted` instead, so it still rings.
**User impact if stopped:** An alarm right after a reboot would not ring.

## Special permissions

### `USE_EXACT_ALARM`
Sunrex is an alarm clock: its core function is ringing at the exact minute the user chose. Every alarm is set with
`AlarmManager.setAlarmClock()` and appears in the status bar. (Android 12 uses `SCHEDULE_EXACT_ALARM` instead.)

### `USE_FULL_SCREEN_INTENT`
Shows the ringing alarm and its wake-up mission over the lock screen when the alarm goes off, like the system Clock
app. Used only for ringing alarms, the "Still up?" check a few minutes after an alarm, and the "mission not done"
alert if the ringing screen was closed.

### `SYSTEM_ALERT_WINDOW` ("Display over other apps")
Some phones (for example Vivo) block full-screen alarm notifications while the screen is off, so the ringing screen
never appears. With this permission Sunrex opens its own ringing screen when an alarm goes off. It draws no overlay
windows. Optional: the user is asked in setup with a one-line explanation and can skip it.

### Battery optimisation (no permission since PERMS-1)
Sunrex no longer requests the restricted "ignore battery optimizations" permission. Setup opens the phone's own
App info page (Android 12+: App battery usage → Unrestricted) or the battery optimisation list, where the user
chooses. Nothing to declare. (CI fails if the permission comes back without a declaration here.)

## Other checks CI runs on every push

- **Target SDK:** at least 36 (Play's requirement for new apps and updates from Aug 31, 2026). Sunrex targets 37.
- **16 KB page size:** every native library must be 16 KB aligned. Sunrex currently ships no native libraries.
- **No INTERNET permission, no unapproved permission:** `.github/check-apk.sh`.

## Data safety form (for reference)

No data collected or shared. No network access at all (no INTERNET permission). Alarms are backed up only through
Android's own backup, and only the alarm list (`data_extraction_rules.xml`).
