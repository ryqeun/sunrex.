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

### `systemExempted` (StandbyService) — **VERIFY before the first upload** (issue #7)
> **Verify:** Android's documentation allows `systemExempted` for exact-alarm apps to *continue alarms in the
> background*; an idle "next alarm" notice may not fit that wording. Since A5 a build switch (`STANDBY_SERVICE=off`)
> builds Sunrex without this service; the emulators, a Galaxy S24 and a OnePlus 13R ring without it (issue #7); the Vivo test is the owner's. Keep
> or drop this declaration only after that decision; don't paste the text below unchanged until then.

**If the service is kept, paste this:**
**What it does:** While at least one alarm is set, Sunrex shows one quiet, low-priority notification with the time of
the next alarm. It plays no sound and does no other work. The notification goes away when no alarm is set.
**Why `systemExempted`:** Sunrex is an alarm clock whose core function is ringing at an exact time, and it holds
`USE_EXACT_ALARM`. Some phones stop alarm apps that have nothing running, and a stopped app can lose its alarms. The
service keeps the alarms the user set in effect in the background until they ring.
**User impact if stopped:** On phones with strict battery managers an alarm may not ring.

**If the service is dropped:** delete this whole section. The next one (RingService fallback) stays, and so does the
`FOREGROUND_SERVICE_SYSTEM_EXEMPTED` permission. The code to remove is listed on issue #7.

### `systemExempted` (RingService, fallback only)
**What it does:** The same ring as above. Android 15+ refuses a `mediaPlayback` service started in the first moments
after a reboot; an alarm due then (or a ring cut off by the reboot) starts as `systemExempted` instead, so it still rings.
**User impact if stopped:** An alarm right after a reboot would not ring.

## Special permissions

### `USE_EXACT_ALARM`
Sunrex is an alarm clock: its core function is ringing at the exact minute the user chose. Every alarm is set with
`AlarmManager.setAlarmClock()` and appears in the status bar. (Android 12 uses `SCHEDULE_EXACT_ALARM` instead.)

### `USE_FULL_SCREEN_INTENT`
Sunrex is an alarm clock. Every full-screen alert is part of one alarm, from the moment it goes off until the user
has woken up: the ringing alarm and its wake-up mission over the lock screen (like the system Clock app); the alarm's
"Still up?" wake-up check a few minutes after the mission, which rings the alarm again if not answered; and the
alarm's "mission not done" alert, which brings the still-ringing alarm's screen back if it was closed. No full-screen
alert is ever shown outside an alarm.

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
