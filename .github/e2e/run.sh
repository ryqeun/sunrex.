#!/bin/bash
# Emulator end-to-end tests. Usage: run.sh <apk>. Exits non-zero if any check fails.
cd "$(dirname "$0")/../.." || exit 1
source .github/e2e/lib.sh
APK=$1
VARIANT=${VARIANT:-debug}
API=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
adb root >/dev/null; sleep 3
# No crash/ANR dialogs from slow emulator system apps covering the screen (our own ANRs are still caught in logcat).
adb shell settings put global hide_error_dialogs 1

# C2: the published APK (what the owner has) -> alarm set in the UI -> this build installed over it -> still armed.
# Skipped while the published APK still has the old applicationId (O2: the first spry.sunrex build installs as a new app).
OLD_PKG=$([ -f "${OLD_APK:-}" ] && "$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)"aapt2 dump packagename "$OLD_APK" 2>/dev/null)
[ -f "${OLD_APK:-}" ] && [ "$OLD_PKG" != "$P" ] && log "  upgrade test skipped: published APK is $OLD_PKG, this build is $P"
# Let the fresh emulator settle before any scenario, the upgrade test included (CORE-22b: with one shard per emulator
# the upgrade test ran on a just-booted emulator and missed "Add alarm", run 47393604268): boot fully done,
# no network time undoing the tests' clock changes, display awake and unlocked.
for _ in $(seq 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done
adb shell settings put global auto_time 0; adb shell settings put global auto_time_zone 0
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard >/dev/null 2>&1; sleep 20
if [ -f "${OLD_APK:-}" ] && [ "$OLD_PKG" = "$P" ] && { [ "${SCENARIOS:-all}" = all ] || [[ " $SCENARIOS " == *" upgrade "* ]]; }; then
  log "== C2: upgrade from the published APK keeps alarms armed =="
  check "published APK installs" adb install "$OLD_APK"
  [ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
  open_app
  check "editor opens in the published app" open_editor # one lost tap on "+": run 48758228043, API 34
  check "alarm saved in the published app" save_alarm
  check "published app armed the alarm" wait_for 10 armed
  check "new build installs over it" adb install -r "$APK"
  check "alarm still armed after the upgrade (no app open)" wait_for 30 armed
  open_app
  check "alarm still listed after the upgrade" list_has_alarm
  hook CLEAR
fi
adb install -r "$APK" >/dev/null || exit 1
log "standby service in this build: ${STANDBY_SERVICE:-on} (A5)"
[ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
if [ "$API" -ge 34 ]; then
  # Like a user who finished setup. Log the image's default first.
  log "full-screen intent default: $(adb shell appops get $P USE_FULL_SCREEN_INTENT | tr -d '\r')"
  adb shell appops set $P USE_FULL_SCREEN_INTENT allow
fi
adb shell appops set $P SYSTEM_ALERT_WINDOW allow # like a user who granted "Display over other apps" in setup
log "API $API, $VARIANT APK"
# CORE-7 / RELIABILITY rows 49-50: Android 17 background-audio hardening test mode (AUDIO_HARDENING=enable|throw).
# `enable` makes Android enforce it even for exact-alarm apps playing USAGE_ALARM; `throw` turns a silent failure into
# an exception. Re-applied after every reboot (may not persist; a ring resumed in the first seconds after boot can
# start before it is back on, so flow's kill -9 restart from the background is the strict case). Scenarios then check real sound (sound_on), not just the service.
harden() {
  [ -n "${AUDIO_HARDENING:-}" ] || return 0
  [ "$API" -ge 37 ] || { log "  audio hardening: needs API 37+, skipped on $API"; return 0; }
  # API 37 emulator (2026-12-04, runs 47217980003/47219670465/47221251376): the audio service has no shell commands (`cmd -l` omits it, even
  # as root; `dumpsys audio` works), so set-enable-hardening is a no-op there and mHardeningOverride stays 0. Rows 49-50 need a real phone.
  log "  cmd -l has audio: $(adb shell cmd -l 2>&1 | tr -d '\r' | grep -xE 'audio' || echo no)"
  log "  audio hardening $AUDIO_HARDENING: $(adb shell cmd audio set-enable-hardening "$AUDIO_HARDENING" 2>&1 | tr -d '\r' | head -c 200)"
  log "  dumpsys audio hardening lines: $(adb shell dumpsys audio 2>/dev/null | grep -iE 'harden' | tr -d '\r' | head -5 | tr '\n' '|')"
  # Android only counts the mode as on if the override changes; say so plainly instead of passing silently.
  adb shell dumpsys audio 2>/dev/null | grep -q 'mHardeningOverride=0' &&
    log "  WARNING: hardening override still 0 after set-enable-hardening: test mode NOT active, checks below do not prove rows 49-50"
}
alarm_player() { adb shell dumpsys audio 2>/dev/null | grep 'state:started' | grep -E 'USAGE_ALARM|usage=4 ' | head -1 | tr -d '\r'; }
not_muted() { # the started alarm player must not carry a mute reason (hardening mutes the player, it may stay "started")
  local l; l=$(alarm_player); log "  alarm player: ${l:0:300}"
  [ -n "$l" ] && ! echo "$l" | grep -qiE 'muted:\[[^]]+\]|muted=true'
}
hardening_hits() { # lines in dumpsys audio about hardening that name Sunrex (empty = Android didn't block us)
  adb shell dumpsys audio 2>/dev/null | grep -iE 'harden' | grep -iE "$P" | head -5
}
hardening_ok() { # after a ring: no hardening entry for Sunrex, no SecurityException / hardening throw in our log
  [ -n "${AUDIO_HARDENING:-}" ] && [ "$API" -ge 37 ] || return 0
  local h; h=$(hardening_hits); [ -n "$h" ] && log "  hardening hits: $h"
  adb logcat -d | grep -iE 'harden' | grep -iE 'sunrex|spry' | tail -5
  not_muted || return 1
  [ -z "$h" ] && ! adb logcat -d | grep -iE 'AndroidRuntime|FATAL' -A3 | grep -qiE 'spry.sunrex.*harden|harden.*spry.sunrex'
}
harden

quiet_standby_for() { local t=$1; while [ "$t" -gt 0 ]; do adb shell dumpsys activity services $P | grep -q StandbyService && return 1; sleep 2; t=$((t - 2)); done; return 0; }
scenario_flow() {
  log "== A1: create alarm in the UI -> it fires -> sound -> mission -> Still up? =="
  open_app; hook CLEAR
  check "editor opens from +" open_editor # the first tap on a just-booted emulator is sometimes lost
  SAW_RINGS_IN=; check "save alarm" save_alarm
  check "rings-in shown" wait_for 6 rings_in_seen
  # A5: the quiet "next alarm" service follows the build switch (STANDBY_SERVICE, default on as shipped).
  standby_running() { adb shell dumpsys activity services $P | grep -q 'StandbyService'; }
  if [ "${STANDBY_SERVICE:-on}" = off ]; then
    check "standby service not running (built without it)" quiet_standby_for 6
  else
    check "standby service running with an alarm armed" wait_for 10 standby_running
  fi
  set_clock 0659 40; screen_off
  check "rings at 07:00" wait_for 60 ringing
  check "alarm sound playing" wait_for 10 sound_on
  check "audio hardening left the ring alone" hardening_ok
  check "mission screen on top" wait_for 15 ring_screen_top
  shot "ringing"
  check "latency: sound within 5 s of alarm time" latency_ok "sound started" 5000
  check "latency: screen within 10 s of alarm time" latency_ok "ring screen shown" 10000
  log "-- F21: mission progress survives rotation, dark mode and background process death --"
  check "first sum solved" solve 1
  adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 3
  check "progress kept after rotation" wait_for 10 has_text "2/3"
  adb shell cmd uimode night yes >/dev/null 2>&1; sleep 3
  check "progress kept after dark mode" wait_for 10 has_text "2/3"
  adb shell cmd uimode night no >/dev/null 2>&1; adb shell settings put system user_rotation 0; sleep 3
  home; sleep 2; adb logcat -c; adb shell "kill -9 \$(pidof $P)"; sleep 2
  # Sound, not just a service record: Android lists a killed service long before it really restarts it.
  check "ringing comes back after process death" wait_for 60 sound_on
  screen_off
  # A1: the restarted service (or the 30 s ring guard) brings the screen back by itself. On failure, open it from the
  # notification so the rest of the run still tests something.
  if ! check "mission screen back by itself after process death" wait_for 90 ring_screen_top; then
    ring_diag
    screen_on; adb shell cmd statusbar expand-notifications; sleep 2; tap_text "Mission's not done" || tap_text "Rise and shine"; sleep 3
  fi
  note "mission screen reachable from the notification after process death" wait_for 20 ring_screen_top
  check "progress kept after process death" has_text "2/3"
  # The recreated screen can come back in landscape on the emulator; portrait again so the keypad fits.
  adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0; sleep 2
  check "mission solved" solve_rest || { hook CLEAR; sleep 3; } # don't let this cascade
  check "quiet after mission" wait_for 10 quiet
  check "A3: alarm list open after the mission (even after process death)" wait_for 10 list_top
  screen_off; clock_plus 200
  check "Still up? shown" wait_for 40 has_text "Still up?"
  shot "still-up"
  check "confirm awake" tap_text "I'm up"
  clock_plus 75
  check "no re-ring after confirming" quiet_for 10
  check "log: confirmed" evlog_has "user confirmed awake"
}

scenario_doze() {
  log "== A2: same flow in Doze, battery saver on, battery at 5% (real time, no clock jumps) =="
  open_app; hook CLEAR
  hook ADD --ei inMinutes 2 --es label doze
  home; screen_off
  adb shell dumpsys battery unplug; adb shell dumpsys battery set level 5
  # Deep Doze first (battery saver's quick doze would stop a forced deep idle), then battery saver on top.
  adb shell dumpsys deviceidle enable >/dev/null
  adb shell dumpsys deviceidle force-idle >/dev/null
  for _ in 1 2 3 4 5 6 7 8 9 10; do # walk the state machine if force-idle stopped early
    adb shell dumpsys deviceidle get deep | grep -qx IDLE && break
    adb shell dumpsys deviceidle step deep >/dev/null; sleep 1
  done
  log "  deep state: $(adb shell dumpsys deviceidle get deep | tr -d '\r')"
  DEEP=$(adb shell dumpsys deviceidle get deep | tr -d '\r')
  adb shell settings put global low_power 1; adb shell cmd power set-mode 1 >/dev/null 2>&1
  # Also silent + Do Not Disturb (priority): alarms must still ring.
  adb shell cmd notification set_dnd priority >/dev/null 2>&1; adb shell cmd audio set-ringer-mode SILENT >/dev/null 2>&1
  note "device reached deep Doze (emulator often refuses to force it; ringing in Doze/saver is still checked)" sh -c "echo '$DEEP' | grep -q IDLE"
  check "battery saver on" sh -c "adb shell settings get global low_power | grep -q 1"
  check "rings in Doze + saver" wait_for 200 ringing
  check "sound playing (Doze)" wait_for 10 sound_on
  check "mission screen on top (Doze)" wait_for 20 ring_screen_top
  check "latency: sound within 5 s (Doze)" latency_ok "sound started" 5000
  check "latency: screen within 10 s (Doze)" latency_ok "ring screen shown" 10000
  shot "doze-ringing"
  check "mission solved (Doze)" solve 3
  check "quiet after mission (Doze)" wait_for 10 quiet
  adb shell dumpsys deviceidle unforce >/dev/null; adb shell dumpsys battery reset
  adb shell settings put global low_power 0; adb shell cmd power set-mode 0 >/dev/null 2>&1
  adb shell cmd notification set_dnd off >/dev/null 2>&1; adb shell cmd audio set-ringer-mode NORMAL >/dev/null 2>&1
  check "log: phone mode recorded" evlog_has "phone mode: ringer"
  check "log: battery level at ring time" evlog_has "battery 5%"
  hook CLEAR
}

locked() { adb shell dumpsys user | grep -q "RUNNING_LOCKED"; }
unlock_pin() {
  for _ in 1 2 3; do
    screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1; sleep 2
    adb shell input text 1234; adb shell input keyevent KEYCODE_ENTER; sleep 5
    locked || return 0
    adb shell input keyevent 82; sleep 2
  done
  return 1
}
# CORE-2: AppOpsService saves app-op changes to disk lazily (up to 30 min later) and `adb reboot` skips the
# framework shutdown that would save them, so an op set by `appops set` just before (overlay, full-screen alert)
# came back "off" after boot and Android blocked the ring screen (BAL_BLOCK). A phone whose user granted it in
# Settings long before has it on disk. Save the ops first, like a normal shutdown does.
# CORE-41 diag (run 47454849094, API 37 resume: no boot broadcast until the app was opened 4 min after boot, as if
# Sunrex was still "stopped"): log the stopped flag Android has saved to disk for Sunrex just before rebooting.
saved_stopped() { adb shell "abx2xml /data/system/users/0/package-restrictions.xml - 2>/dev/null || cat /data/system/users/0/package-restrictions.xml" | grep -o "<pkg name=\"$P\"[^>]*>" | head -1; }
reboot_dev() { adb shell appops write-settings >/dev/null 2>&1 || true; log "  saved before reboot: $(saved_stopped)"; adb reboot; }
# boot_wait below calls harden at the end, so hardening survives every reboot in the test.
boot_wait() { # wait for the device to actually go down, then for a full boot
  local d=60; while [ $d -gt 0 ] && adb shell getprop sys.boot_completed 2>/dev/null | grep -q 1; do sleep 1; d=$((d - 1)); done
  adb wait-for-device; local t=480; while [ $t -gt 0 ]; do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; t=$((t - 3)); done; adb root >/dev/null; sleep 4; adb wait-for-device; sleep 6; harden; }

scenario_reboot() {
  log "== A3: alarm set -> reboot -> rings, even before the first unlock =="
  open_app; hook CLEAR
  # A PIN only makes sense with file-based encryption (direct boot). Full-disk-encrypted images stop before
  # Android starts ("To start Android, enter your PIN"): no app can run there, so test a plain reboot instead.
  FBE=0; [ "$(adb shell getprop ro.crypto.type | tr -d '\r')" = file ] && FBE=1
  [ "$FBE" = 1 ] && { adb shell locksettings set-pin 1234 >/dev/null 2>&1 || adb shell cmd lock_settings set-pin 1234 >/dev/null 2>&1; }
  hook ADD --ei inMinutes "$([ "$API" -lt 30 ] && echo 9 || echo 4)" --es label reboot
  reboot_dev; boot_wait
  if [ "$FBE" = 1 ] && locked; then
    log "  user is locked (file-based encryption): testing before-first-unlock"
    check "alarm re-armed while still locked" wait_for 30 armed
    LOCKED_TEST=1
  else
    log "  no locked state on this image; testing normal boot re-arm"
    LOCKED_TEST=0
  fi
  check "rings after reboot" wait_for 600 ringing
  check "sound playing after reboot" wait_for 10 sound_on
  check "audio hardening left the ring alone (reboot)" hardening_ok
  if [ "$LOCKED_TEST" = 1 ] && [ "$API" -lt 35 ]; then
    check "mission screen on top before first unlock" wait_for 30 ring_screen_top # A3: overlay route, not the full-screen alert
  else
    check "mission screen on top after reboot" wait_for 30 ring_screen_top
  fi
  shot "reboot-ringing"
  # UI inspection doesn't work before the first unlock: enter the PIN on the real bouncer, then solve.
  [ "$FBE" = 1 ] && unlock_pin
  [ "$LOCKED_TEST" = 1 ] && check "unlocked with PIN" sh -c "! adb shell dumpsys user | grep -q RUNNING_LOCKED"
  screen_on
  check "mission solved after reboot" solve 3
  check "quiet after mission (reboot)" wait_for 10 quiet
  [ "$LOCKED_TEST" = 1 ] && check "one-time alarm switched off after unlock" wait_for 20 evlog_has "switched off one-time alarm"
  [ "$FBE" = 1 ] && { adb shell locksettings clear --old 1234 >/dev/null 2>&1 || adb shell cmd lock_settings clear --old 1234 >/dev/null 2>&1; }
  hook CLEAR
}

scenario_two_alarms() {
  log "== B8: two alarms in one minute ring once; one due mid-ring waits, then rings =="
  open_app; hook CLEAR
  hook ADD --ei hour 8 --ei minute 0 --es label first
  hook ADD --ei hour 8 --ei minute 0 --es label twin
  hook ADD --ei hour 8 --ei minute 1 --es label second
  home; screen_off; set_clock 0759 50
  check "rings at 08:00" wait_for 60 ringing
  check "same-minute alarms merged" wait_for 10 evlog_has "merged #"
  check "08:01 alarm queued while ringing" wait_for 100 evlog_has "queued #"
  check "first mission solved" solve 3
  check "queued alarm rings next" wait_for 20 evlog_has "next alarm in line"
  check "still ringing for the queued alarm" ringing
  screen_off
  check "mission screen back for the queued alarm" wait_for 40 ring_screen_top || ring_diag # A2: all API levels
  check "label of the queued alarm shown" has_text "second"
  check "second mission solved" solve 3
  check "quiet after both" wait_for 10 quiet
  check "no extra rings from backups" quiet_for 70
  hook CLEAR
}

scenario_overlay() {
  log "== Ring screen opens by itself while the phone is awake and on another app (display over other apps) =="
  open_app; hook CLEAR
  hook ADD --ei hour 6 --ei minute 30 --es label overlay
  home; set_clock 0629 50 # screen stays on and unlocked: full-screen alerts only show as a heads-up here
  check "rings (screen on, other app)" wait_for 60 ringing
  check "mission screen opened directly" wait_for 15 ring_screen_top
  check "latency: sound within 5 s (overlay)" latency_ok "sound started" 5000
  check "latency: screen within 10 s (overlay)" latency_ok "ring screen shown" 10000
  check "log: screen routes recorded" evlog_has "screen routes:"
  check "mission solved (overlay)" solve 3
  check "quiet (overlay)" wait_for 10 quiet
  hook CLEAR
}

# Clean = no Sunrex crash or ANR, and the last part ran to the end. A crash in another app (the launcher crashed on a
# key event at 15570 of 20000, run 48765385280, API 37) stops monkey early: the rest of the events then go on with the
# next seed (run_monkey), so Sunrex still gets the full count.
MONKEY_GO_ON="// (run_monkey: another app stopped the run; continuing)"
monkey_clean() { # no Sunrex crash/ANR anywhere; the last part has no abort and ran to its end
  local last; last=$(awk -v m="$MONKEY_GO_ON" '$0 == m { buf = ""; next } { buf = buf $0 "\n" } END { printf "%s", buf }' "$1")
  ! grep -qE "// (CRASH|NOT RESPONDING): $P " "$1" && ! grep -q 'Monkey aborted' <<< "$last" &&
    [ "$(tail -1 <<< "$last")" = "// Monkey finished" ]
}
run_monkey() { # run_monkey SEED EVENTS OUT
  local seed=$1 left=$2 out=$3 at
  : > "$out"
  for _ in 1 2 3 4; do
    adb shell monkey -p $P -s "$seed" --throttle 25 --pct-syskeys 0 --pct-appswitch 0 --ignore-security-exceptions -v "$left" > monkey-part.txt 2>&1
    tr -d '\r' < monkey-part.txt >> "$out"
    grep -q '^// Monkey finished' monkey-part.txt && return 0
    grep -qE "// (CRASH|NOT RESPONDING): $P " monkey-part.txt && return 1 # Sunrex itself: no second chance
    grep -qE '^// (CRASH|NOT RESPONDING): ' monkey-part.txt || return 1 # stopped for another reason
    at=$(grep -oE 'crashed at event [0-9]+' monkey-part.txt | grep -oE '[0-9]+$' | tail -1)
    [ -n "$at" ] || return 1
    left=$((left - at)); seed=$((seed + 1000))
    log "  monkey stopped by another app ($(grep -m1 -oE '^// (CRASH|NOT RESPONDING): [^ ]+' monkey-part.txt)); $left events left, seed $seed"
    echo "$MONKEY_GO_ON" >> "$out"
    [ "$left" -gt 0 ] || return 0
  done
  return 1
}
scenario_monkey() { # D1: 20k random events (fixed seed) on the app, then 5k on the ringing mission; no crash, no ANR
  log "== D1: monkey (seed 4242) =="
  open_app; hook CLEAR; adb logcat -c
  run_monkey 4242 20000 monkey1.txt
  tail -3 monkey1.txt
  check "monkey: app survives 20k events (no crash/ANR)" monkey_clean monkey1.txt
  hook CLEAR; hook ADD --ei inMinutes 1 --es label monkey
  check "monkey: alarm rings" wait_for 150 ringing
  run_monkey 4243 5000 monkey2.txt
  tail -3 monkey2.txt
  check "monkey: mission survives 5k events (no crash/ANR)" monkey_clean monkey2.txt
  adb logcat -d -b crash > monkey-crash.txt; adb logcat -d | grep "ANR in $P" >> monkey-crash.txt
  check "monkey: no Sunrex crash or ANR in logcat" sh -c "! grep -qE 'Process: $P|ANR in $P' monkey-crash.txt"
  head -30 monkey-crash.txt
  # Keep the raw monkey output: a failed check above can come from another process or an injection error
  # ("System appears to have crashed" = a RemoteException injecting an event), not only from Sunrex.
  grep -nE 'CRASH|NOT RESPONDING|Monkey aborted|appears to have crashed' monkey1.txt monkey2.txt | head -20
  cp monkey1.txt monkey2.txt monkey-crash.txt shots/ 2>/dev/null || true
  hook CLEAR; sleep 3
}

locked_ring_top() { ring_screen_top && adb shell dumpsys activity activities | grep -qiE 'mKeyguardShowing=true|keyguardShowing=true'; }
scenario_screenoff() { # S6: screen off + PIN: the ring screen is up over the lock screen; S4: measure "turn screen on"
  [ "$API" -lt 34 ] && { log "  screen-off + PIN scenario runs on API 34+ only"; return 0; }
  log "== S6: screen off + PIN set: ring screen resumed while locked =="
  open_app; hook CLEAR
  adb shell locksettings set-pin 1234 >/dev/null 2>&1 || adb shell cmd lock_settings set-pin 1234 >/dev/null 2>&1
  hook ADD --ei hour 5 --ei minute 10 --es label screenoff
  # 40 s ahead: right after boot Android can deliver the clock change late (17 s seen on API 34)
  home; screen_off; set_clock 0509 20
  check "rings (screen off, PIN)" wait_for 90 ringing
  check "ring screen resumed while locked within 10 s" wait_for 10 locked_ring_top || ring_diag
  check "screen check OK while locked" wait_for 20 evlog_has "screen check: OK: ring screen shown .*(screen off, locked)"
  check "mission solved over the lock screen" solve 3 || { hook CLEAR; sleep 3; }
  check "quiet (screen off)" wait_for 10 quiet
  # S4: a phone that drops full-screen alerts and direct starts (like the Vivo). Does "turn screen on" change anything?
  adb shell appops set $P USE_FULL_SCREEN_INTENT deny; adb shell appops set $P SYSTEM_ALERT_WINDOW deny
  log "  TURN_SCREEN_ON app op by default: $(adb shell appops get $P TURN_SCREEN_ON 2>&1 | tr -d '\r')"
  local m=20 mode awake top
  for mode in deny allow; do
    adb shell appops set $P TURN_SCREEN_ON $mode >/dev/null 2>&1
    hook CLEAR; hook ADD --ei hour 5 --ei minute $m --es label "s4-$mode"
    screen_off; set_clock 05$((m - 1)) 20
    wait_for 90 ringing; sleep 20 # past the first try, one watchdog retry and the 15 s screen check
    awake=$(adb shell dumpsys power | grep -q 'mWakefulness=Awake' && echo yes || echo no)
    top=$(ring_screen_top && echo yes || echo no)
    log "  S4 measure, routes blocked, TURN_SCREEN_ON $mode: display on: $awake, ring screen on top: $top"
    note "S4: screen-off ring with routes blocked, turn-screen-on $mode: display woke" [ "$awake" = yes ]
    hook CLEAR; sleep 3; m=$((m + 10))
  done
  evlog | grep -E "screen wake|screen check|screen routes|display turned on|bringing the ring" | tail -16
  adb shell appops set $P USE_FULL_SCREEN_INTENT allow; adb shell appops set $P SYSTEM_ALERT_WINDOW allow
  adb shell appops reset $P TURN_SCREEN_ON >/dev/null 2>&1 || true
  screen_on; unlock_pin
  adb shell locksettings clear --old 1234 >/dev/null 2>&1 || adb shell cmd lock_settings clear --old 1234 >/dev/null 2>&1
}

scenario_memlimit() { # manual only (CORE-11, RELIABILITY row 51): Android 17 memory limiter vs. a ringing Sunrex
  log "== Row 51: memory limiter (API $API, RAM $(adb shell cat /proc/meminfo | grep -m1 MemTotal | tr -s ' ' | tr -d '\r')) =="
  log "  am help, memory lines: $(adb shell am help 2>&1 | grep -iE 'memory|limiter' | tr -d '\r' | head -8 | tr '\n' '|')"
  log "  am help, limiter block: $(adb shell am help 2>&1 | grep -A6 'memory-limiter' | tr -d '\r' | tr -s ' ' | tr '\n' '|')"
  log "  am memory-limiter status (idle): $(adb shell am memory-limiter status 2>&1 | tr -d '\r' | tr -s ' ' | head -20 | tr '\n' '|')"
  log "  device_config limiter flags: $(adb shell device_config list 2>/dev/null | grep -iE 'limiter|anon_swap|memory_limit' | tr -d '\r' | head -8 | tr '\n' '|')"
  log "  dumpsys activity, Memory limiter section: $(adb shell dumpsys activity 2>/dev/null | grep -A12 'Memory limiter' | tr -d '\r' | tr -s ' ' | tr '\n' '|')"
  open_app; hook CLEAR; hook ADD --ei inMinutes 1 --es label mem; home; screen_off
  check "memlimit: rings" wait_for 150 ringing
  check "memlimit: sound" wait_for 10 sound_on
  sleep 20
  local mi; mi=$(adb shell dumpsys meminfo $P | tr -d '\r')
  log "  ringing Sunrex meminfo: $(echo "$mi" | grep -E 'TOTAL PSS|TOTAL RSS|TOTAL SWAP|Java Heap|Native Heap|Private Other' | tr -s ' ' | head -8 | tr '\n' '|')"
  # Memory pressure like a low-RAM phone: trim, then kill the process the way the limiter does (no clean shutdown).
  log "  am memory-limiter status (ringing): $(adb shell am memory-limiter status 2>&1 | grep -iE "$P|limit|swap|anon" | tr -d '\r' | tr -s ' ' | head -12 | tr '\n' '|')"
  adb shell am send-trim-memory $P COMPLETE >/dev/null 2>&1 || true; sleep 3
  check "memlimit: still ringing after COMPLETE trim" sound_on
  adb shell am memory-factor set CRITICAL >/dev/null 2>&1; sleep 20
  log "  memory factor: $(adb shell am memory-factor show 2>&1 | tr -d '\r'); limiter: $(adb shell am memory-limiter status 2>&1 | grep -iE "$P|kill" | tr -d '\r' | tr -s ' ' | head -6 | tr '\n' '|')"
  check "memlimit: still ringing under CRITICAL memory pressure" sound_on
  adb shell am memory-factor reset >/dev/null 2>&1
  # The limiter's own test hook: a manual limit of 1% of RAM on the ringing process (Sunrex rings at ~27 MB PSS).
  local pid; pid=$(adb shell pidof $P | tr -d '\r')
  log "  manual limit 1% on pid $pid: $(adb shell am memory-limiter manual "$pid" 1 2>&1 | tr -d '\r' | head -c 200)"
  log "  limiter status: $(adb shell am memory-limiter status 2>&1 | tr -d '\r' | tr -s ' ' | head -12 | tr '\n' '|')"
  limited() { [ "$(adb shell pidof $P | tr -d '\r')" != "$pid" ]; }
  if wait_for 60 limited; then
    log "  the limiter ended pid $pid (exit info below)"
  else
    note "memlimit: limiter killed the ringing process at a 1% limit" false
    adb shell am memory-limiter manual "$pid" none >/dev/null 2>&1
    adb shell "kill -9 $pid" # same abrupt end, so the comeback is still tested
  fi
  sleep 2
  check "memlimit: sound back after the process is killed" wait_for 60 sound_on
  check "memlimit: mission back by itself" wait_for 90 ring_screen_top
  log "  exit reasons: $(adb shell dumpsys activity exit-info $P 2>/dev/null | grep -E 'reason=|description=' | head -6 | tr -d '\r' | tr '\n' '|')"
  check "memlimit: mission solved" solve_rest
  check "memlimit: quiet" wait_for 10 quiet
  hook CLEAR
}

scenario_longring() { # manual only (B8): one unsolved 60-min ring; CPU, wake locks, modelled power, still ringing?
  log "== B8: 60-minute unsolved ring =="
  open_app; hook CLEAR; hook ADD --ei inMinutes 1 --es label long; home; screen_off
  adb shell dumpsys battery unplug; adb shell dumpsys batterystats --reset >/dev/null
  check "long ring starts" wait_for 150 ringing
  local pid t0 tk; pid=$(adb shell pidof $P | tr -d '\r'); tk=$(adb shell getconf CLK_TCK | tr -d '\r'); tk=${tk:-100}
  cpu() { adb shell cat /proc/"$pid"/stat | awk '{print $14 + $15}'; }
  t0=$(cpu)
  # O1 timeline: dim after 2 min; sound for 30 min; then 5 min pause / 5 min ring (30-35 off, 35-40 on, ...).
  local start; start=$(date +%s)
  until_min() { local w=$(( start + $1 * 60 - $(date +%s) )); [ "$w" -gt 0 ] && sleep "$w"; }
  dimmed() { adb shell dumpsys window windows | grep -A40 RingActivity | grep -qE 'sbrt=0\.01'; }
  for m in 3 10 20 29 32 37 42 47 62; do # 62, not 60: 60:00 is the edge of the 60–65 pause
    until_min $m
    log "  minute $m: ringing=$(ringing && echo yes || echo NO) sound=$(sound_on && echo yes || echo no) app CPU $(( ($(cpu) - t0) / tk ))s total, $(adb shell dumpsys power | grep -m1 -oE 'mWakefulness=[A-Za-z]+' | tr -d '\r')"
    case $m in
      3) check "screen dimmed after 2 min without a touch" dimmed ;;
      29|37|47) check "minute $m: sound on" sound_on ;;
      32|42|62) check "minute $m: paused (silent, mission still up)" sh -c "! adb shell dumpsys audio | grep 'state:started' | grep -qE 'USAGE_ALARM|usage=4 '" && check "minute $m: ring not ended" ringing ;;
    esac
  done
  check "long-ring pause logged" evlog_has "long ring: unsolved for 30 min, sound paused"
  check "long-ring re-ring logged" evlog_has "long ring: ringing again"
  log "  app CPU over 60 min: $(( ($(cpu) - t0) / tk )) s"
  adb shell dumpsys batterystats --charged $P | grep -iE 'Estimated power use|Uid u0a|Computed drain|screen|audio|vibrator|cpu:|Wake lock' | head -40
  adb shell dumpsys thermalservice | grep -iE 'Temperature\{' | head -5
  screen_on; check "mission solved after 60 min" solve_rest
  adb shell dumpsys battery reset; hook CLEAR
}

# SCENARIOS (space-separated) runs a subset for quick checks; default "all".
alarm_vol() { # STREAM_ALARM index on the speaker: dumpsys audio (API 34+), else the media / media_session shell command
  local v
  v=$(adb shell dumpsys audio | sed -n '/- STREAM_ALARM:/,/- STREAM_/p' | grep -m1 -oE '\(speaker\): [0-9]+' | grep -oE '[0-9]+$')
  [ -z "$v" ] && v=$(adb shell media volume --stream 4 --get 2>/dev/null | grep -oE 'volume is [0-9]+' | grep -oE '[0-9]+')
  [ -z "$v" ] && v=$(adb shell cmd media_session volume --stream 4 --get 2>/dev/null | grep -oE 'volume is [0-9]+' | grep -oE '[0-9]+')
  echo "$v"
}
set_alarm_vol() { # shell first (what a user-level change looks like); the e2e hook where the shell can't (API 34/37)
  local out want=$1
  out=$(adb shell media volume --stream 4 --set "$1" 2>&1 || adb shell cmd media_session volume --stream 4 --set "$1" 2>&1)
  [ "$want" -lt 1 ] && want=1 # STREAM_ALARM's minimum is 1
  [ "$(alarm_vol)" = "$want" ] || { log "  shell volume set didn't take ($(echo "$out" | tr -d '\r' | head -c 150)): e2e hook"; hook SET_VOLUME --ei level "$1"; }
  # API 37 (run 48933776432): one try read back 6 right after; give the audio service a moment and try each route again
  local try
  for try in 1 2 3; do
    sleep 2; [ "$(alarm_vol)" = "$want" ] && break
    log "  alarm volume still $(alarm_vol) (try $try): cmd audio, then the e2e hook again"
    adb shell cmd audio set-volume 4 "$1" >/dev/null 2>&1; sleep 1
    [ "$(alarm_vol)" = "$want" ] || hook SET_VOLUME --ei level "$1"
  done
  log "  alarm volume now $(alarm_vol)"
}
set_zen() { # set_zen 0|1|2 (off, priority, total silence): the shell command, then the global setting where it didn't take (API 26)
  local name; name=$(echo "off priority none" | cut -d' ' -f$(($1 + 1)))
  adb shell cmd notification set_dnd "$name" >/dev/null 2>&1
  [ "$(adb shell settings get global zen_mode | tr -d '\r')" = "$1" ] || adb shell settings put global zen_mode "$1"
  sleep 1; log "  zen_mode now $(adb shell settings get global zen_mode | tr -d '\r') (want $1)"
}
put_backs() { evlog | grep -c 'alarm volume lowered to .* while ringing: put back to'; } # count, not contains: the log is shared by every check
put_backs_above() { [ "$(put_backs)" -gt "$1" ]; }
ringing_with_sound() { ringing && sound_on; }
vol_is() { local v; v=$(alarm_vol); log "  alarm volume $v (want $1)"; [ "$v" = "$1" ]; }
vol_down() { for _ in 1 2 3 4 5 6 7; do adb shell input keyevent KEYCODE_VOLUME_DOWN; done; sleep 1; }
missed_posted() { adb shell dumpsys notification --noredact | grep "pkg=$P" -A3 | grep -q 'channel=missed'; }
# A3: tasks Android would show in recent apps ("Visible recent tasks" in dumpsys, API 29+). Exit 2 when the dump has no
# such list (older API): then nothing can be said either way.
visible_recents() { local d; d=$(adb shell dumpsys activity recents | tr -d '\r'); grep -q 'Visible recent tasks' <<< "$d" || return 2; sed -n '/Visible recent tasks/,$p' <<< "$d"; }
main_in_recents() { local v; v=$(visible_recents) || return 2; grep -q "$P/$C.MainActivity\|$P/.MainActivity" <<< "$v"; }
main_not_in_recents() { main_in_recents; [ $? = 1 ]; }
scenario_escape() { # CORE-32: escape routes + force-stop that only unit tests or the H1 audit covered (RELIABILITY 5, 44, 45, H1)
  log "== CORE-32: Back / volume keys / Home / Recents / clock jump while ringing; force-stop erases armed alarms =="
  open_app; hook CLEAR; home
  visible_recents >/dev/null && check "escape: main screen in recent apps before the ring" main_in_recents
  hook ADD --ei hour 10 --ei minute 0 --es label escape; set_clock 0959 40; screen_off
  check "escape: rings" wait_for 60 ringing || { ring_diag; hook CLEAR; return; }
  check "escape: mission screen on top" wait_for 20 ring_screen_top
  if visible_recents >/dev/null; then # A3: no Sunrex task to swipe away while ringing (Vivo force-stops on a swipe)
    check "escape: main screen not in recent apps while ringing" main_not_in_recents
  else
    note "escape: recent apps list readable (API $API)" false || true
  fi
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1; sleep 2
  wait_for 10 ring_screen_top
  adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 2
  check "escape: Back -> still ringing with sound" sound_on
  check "escape: Back -> mission still on top" ring_screen_top
  local v0; v0=$(alarm_vol)
  check "escape: alarm volume readable while ringing" test -n "$v0" # an empty read would make the next checks pass blind
  vol_down # row 44: the ring screen eats the volume keys
  check "escape: volume keys on the ring screen -> alarm volume unchanged" vol_is "$v0"
  # Row 44, DAY 1 (a): outside the ring screen the volume keys move the media stream, never the alarm stream (runs
  # 47417560802, 47470993782 on 26/34/37), so there is nothing to put back: the alarm level must read unchanged at once
  # (no wait that would hide a drop put back later) and no put-back line may appear for the key presses.
  local pb0; pb0=$(put_backs)
  home; vol_down
  check "escape: volume keys after Home -> alarm volume unchanged" vol_is "$v0"
  check "escape: volume keys after Home -> still ringing with sound" ringing_with_sound
  check "escape: volume keys after Home -> alarm stream never dropped (no put-back logged)" test "$(put_backs)" = "$pb0"
  set_alarm_vol 1 # the alarm stream itself, as the volume panel's alarm slider moves it (34: shell; 26/37: e2e hook)
  check "escape: alarm stream lowered from Home -> put back" wait_for 6 vol_is "$v0"
  check "escape: alarm stream put back logged (a new line)" wait_for 6 put_backs_above "$pb0"
  check "escape: Home -> still ringing with sound" sound_on
  check "escape: Home -> mission back by itself" wait_for 20 ring_screen_top
  # DAY 1 (b): the overview only pauses the ring screen (it is not "left", so nothing brings it back while the overview
  # is up). What must hold there: the ring keeps sounding at its level; leaving the overview brings the mission back.
  adb shell input keyevent KEYCODE_APP_SWITCH; sleep 3
  check "escape: Recents -> still ringing with sound" sound_on
  check "escape: Recents -> RingService still started" ringing
  check "escape: Recents -> alarm stream level held" vol_is "$v0"
  home # leave the overview to the home screen: the ring screen is now left, the watchdog must bring it back
  check "escape: leaving Recents -> mission back by itself" wait_for 20 ring_screen_top
  adb shell input keyevent KEYCODE_APP_SWITCH; sleep 3
  adb shell am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 2 # from Recents into another app
  check "escape: another app -> still ringing with sound" sound_on
  check "escape: another app -> mission back by itself" wait_for 20 ring_screen_top || ring_diag
  clock_plus 11100 # row 45: +3 h 5 min on the wall clock must not end the 3 h ring cycle (monotonic)
  sleep 25 # the ring cycle is checked every 10 s
  check "escape: clock +3 h mid-ring -> still ringing with sound" sound_on
  check "escape: clock +3 h mid-ring -> no ring end logged" sh -c "! adb shell cat /data/user_de/0/$P/files/events.log | sed -n '/escape/,\$p' | grep -q 'ring ended unsolved'"
  wait_for 20 ring_screen_top
  adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0; sleep 2
  check "escape: mission solved" solve_rest
  check "escape: quiet after mission" wait_for 10 quiet
  if visible_recents >/dev/null; then
    # Android trims a task hidden from recent apps once it falls behind Home (run 48750868473, API 34/37), so the old
    # main screen may be gone after the ring; the next app start must list Sunrex again.
    note "escape: old main screen still listed right after the ring" main_in_recents || true
    open_app; home
    check "escape: main screen in recent apps after the next app start" wait_for 10 main_in_recents
  fi
  hook CLEAR # also drops the "Still up?" check
  # Row 5: a force-stop erases armed alarms; the next app start re-arms them, warns, and reports the one that came due.
  hook ADD --ei inMinutes 1 --es label stopped; hook ADD --ei hour 4 --ei minute 0 --es label later; home
  check "escape: two alarms armed" armed
  local m0; m0=$(evlog | grep -c 'MISSED #')
  adb shell am force-stop $P; sleep 3
  check "escape: force-stop erased the alarms (Android)" not_armed
  clock_plus 240 # the 1-min alarm came due while stopped (missed = due + backup 60 s + 60 s)
  open_app
  check "escape: re-armed on app start" wait_for 20 armed
  check "escape: force-stop logged as ERASED" evlog_has "alarms were ERASED without a reboot"
  check "escape: missed alarm logged once" sh -c "[ \$((\$(adb shell cat /data/user_de/0/$P/files/events.log | grep -c 'MISSED #') - $m0)) = 1 ]"
  check "escape: missed reason is the force-close" evlog_has "MISSED #.*force-closed Sunrex"
  check "escape: missed notification posted" wait_for 10 missed_posted
  check "escape: force-closed banner shown" wait_for 10 has_text "force-closed Sunrex"
  check "escape: nothing ringing after the re-arm" quiet_for 10
  hook CLEAR
}

crash_diag() { # CORE-33: why Android didn't bring Sunrex back after a crash (process state, restarts, alarm delivery)
  log "  crash diag: $(adb shell pidof $P | tr -d '\r') = pid now"
  adb shell dumpsys activity processes | grep -iE 'bad process|Process crash|sunrex' | head -15
  adb shell dumpsys activity services $P | grep -iE 'RingService|restart|crashCount' | head -10
  adb shell dumpsys alarm | grep -B1 -A3 'RESUME' | head -20
  adb logcat -d | grep -E 'ActivityManager|AlarmManager|BroadcastQueue|ActiveServices' | grep -iE 'sunrex|crash|restart|bad' | tail -40
}
fault_ring() { # fault_ring NAME HOUR [hook args]: alarm at HOUR:00, clock to 20 s before, screen off
  hook ADD --ei hour "$2" --ei minute 0 --es label "$1" "${@:3}"; set_clock "$(printf %02d $(($2 - 1)))59" 40; screen_off
}
fault_solve() { # fault_solve NAME: mission up, solved, quiet, nothing left armed
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1
  check "faults $1: mission screen on top" wait_for 20 ring_screen_top
  check "faults $1: mission solved" solve_rest
  check "faults $1: quiet" wait_for 10 quiet
  hook CLEAR
}
since() { evlog | awk -v k="$1" '$0 ~ k {b = ""; f = 1} f {b = b $0 "\n"} END {printf "%s", b}'; } # log from the LAST line matching $1
log_since_has() { since "$1" | grep -q "$2"; } # log_since_has MARK REGEX: REGEX logged since the last MARK line
scenario_faults() { # CORE-33: ring-time faults; each still rings audibly with the documented fallback, mission solvable, log explains it
  log "== CORE-33: faults: sound gone/unreadable, volume at minimum, DND, incoming call, prefs and database corrupted, disk full at a snooze =="
  open_app; hook CLEAR; home
  # Row 20: the chosen ringtone is gone (MediaStore entry deleted) -> built-in beeps, logged
  local gone=content://media/external/audio/media/987654321
  fault_ring gone 11 --es sound "$gone"
  check "faults gone: rings" wait_for 60 ringing
  check "faults gone: sound playing (built-in fallback)" wait_for 10 sound_on
  check "faults gone: log names the failed sound" log_since_has "added #.* at 11:00" "sound '$gone' failed"
  check "faults gone: log says built-in plays" log_since_has "added #.* at 11:00" "sound playing: builtin:beeps"
  fault_solve gone
  # Row 20: unreadable file (no permission to it) -> built-in beeps
  adb shell "echo junk > /data/local/tmp/sunrex-unreadable.mp3; chmod 600 /data/local/tmp/sunrex-unreadable.mp3"
  fault_ring unreadable 12 --es sound file:///data/local/tmp/sunrex-unreadable.mp3
  check "faults unreadable: rings" wait_for 60 ringing
  check "faults unreadable: sound playing (built-in fallback)" wait_for 10 sound_on
  check "faults unreadable: log says built-in plays" log_since_has "added #.* at 12:00" "sound playing: builtin:beeps"
  fault_solve unreadable
  # Row 18: alarm volume at its minimum -> raised to max while ringing, restored after
  set_alarm_vol 0
  local vmin; vmin=$(alarm_vol); log "  alarm volume before the ring: $vmin"
  fault_ring volume 13
  check "faults volume: rings" wait_for 60 ringing
  check "faults volume: sound playing" wait_for 10 sound_on
  check "faults volume: raise logged" log_since_has "added #.* at 13:00" "alarm volume was .*, raised to"
  check "faults volume: alarm volume above the minimum while ringing" sh -c "[ \"\$(adb shell dumpsys audio | sed -n '/- STREAM_ALARM:/,/- STREAM_/p' | grep -m1 -oE '\(speaker\): [0-9]+' | grep -oE '[0-9]+\$')\" -gt '${vmin:-99}' ]"
  fault_solve volume
  check "faults volume: restored after the ring" wait_for 6 vol_is "$vmin"
  # Row 19: DND priority (alarms allowed by default) rings with sound; total silence still rings (screen, mission) and is logged
  if adb shell cmd notification set_dnd priority 2>&1 | grep -qiE 'unknown|error|usage'; then
    note "faults dnd: 'cmd notification set_dnd' exists on API $API" false
  else
    set_zen 1
    fault_ring dndpriority 14
    check "faults dnd priority: rings" wait_for 60 ringing
    check "faults dnd priority: sound playing" wait_for 10 sound_on
    check "faults dnd priority: mode logged" log_since_has "added #.* at 14:00" "Do Not Disturb priority"
    fault_solve "dnd priority"
    set_zen 2 # total silence (filter NONE)
    fault_ring dndnone 15
    check "faults dnd total silence: rings (service, vibration, screen)" wait_for 60 ringing
    check "faults dnd total silence: logged as a warning" log_since_has "added #.* at 15:00" "TOTAL SILENCE"
    fault_solve "dnd total silence"
    set_zen 0
  fi
  # Row 35: a phone call when the alarm fires -> quiet with vibration during the call, full sound after it
  if adb emu gsm call 5551234 >/dev/null 2>&1; then
    sleep 5
    fault_ring call 16
    check "faults call: rings during the call" wait_for 60 ringing
    check "faults call: quiet mode logged" wait_for 10 log_since_has "added #.* at 16:00" "in a call: alarm plays quietly"
    adb emu gsm cancel 5551234 >/dev/null 2>&1; sleep 5
    check "faults call: sound playing after the call" wait_for 15 sound_on
    fault_solve call
  else
    note "faults call: emulator console takes 'gsm call'" false
  fi
  # Row 32: the ringing channel deleted -> re-created at the ring, full-screen alert and mission still come
  hook DELETE_CHANNEL
  check "faults channel: ringing channel deleted" sh -c "! adb shell dumpsys notification --noredact | grep \"mId='ringing'\" | grep -q 'mDeleted=false'"
  fault_ring channel 17
  check "faults channel: rings" wait_for 60 ringing
  check "faults channel: sound playing" wait_for 10 sound_on
  check "faults channel: channel re-created" sh -c "adb shell dumpsys notification --noredact | grep \"mId='ringing'\" | grep -q 'mDeleted=false'"
  check "faults channel: mission screen by itself (screen off)" wait_for 20 ring_screen_top
  fault_solve channel
  # Row 30/16: an uncaught exception on the main thread mid-mission -> crash logged, ring and mission come back
  fault_ring crash 18
  check "faults crash: rings" wait_for 60 ringing
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1; wait_for 20 ring_screen_top
  check "faults crash: first sum solved" solve 1
  hook CRASH_MAIN; sleep 3
  check "faults crash: crash logged" evlog_has "e2e: injected crash on the main thread"
  check "faults crash: ring re-armed by the crash handler (no crash dialog freeze)" evlog_has "RESUMING unsolved ring #[0-9]* after a crash mid-ring"
  check "faults crash: sound back by itself" wait_for 60 sound_on
  screen_off
  check "faults crash: mission back by itself" wait_for 90 ring_screen_top || crash_diag
  check "faults crash: progress kept" has_text "2/3"
  fault_solve crash
  # Row 31: prefs file corrupted while armed (process dies, file garbled, alarm comes due) -> still rings
  fault_ring prefs 19; adb shell "kill -9 \$(pidof $P)" 2>/dev/null; sleep 1
  adb shell "echo '<map><garbage' > /data/user_de/0/$P/shared_prefs/scheduler.xml"
  check "faults prefs: rings with scheduler.xml garbled" wait_for 60 ringing
  check "faults prefs: sound playing" wait_for 10 sound_on
  fault_solve prefs
  # Row 31: database file corrupted while armed -> still rings from the alarm intent; the log says what happened
  fault_ring db 20; adb shell "kill -9 \$(pidof $P)" 2>/dev/null; sleep 1
  adb shell "dd if=/dev/urandom of=/data/data/$P/databases/sunrex.db bs=1024 count=4 conv=notrunc" 2>/dev/null
  check "faults db: rings with sunrex.db corrupted" wait_for 60 ringing
  check "faults db: sound playing" wait_for 10 sound_on
  log "  log after the corruption: $(evlog | awk 'index($0, "at 20:00") {f = 1} f' | head -12 | tr '\n' '|')"
  fault_solve db
  # L5: the disk is full when a snooze is saved (its snapshot and the log cannot be written) -> it still rings
  hook CLEAR; open_app; home
  adb shell "dd if=/dev/zero of=/data/local/tmp/sunrex-fill bs=4194304 2>/dev/null; sync"
  log "  /data after filling: $(adb shell df /data | tail -1 | tr -s ' ')"
  hook SNOOZE --ei minutes 2 --es label fullsnz
  check "faults full disk: snooze armed" wait_for 15 pending_has RING
  screen_off; clock_plus 100
  check "faults full disk: snooze rings" wait_for 60 ringing
  check "faults full disk: sound playing" wait_for 10 sound_on
  adb shell rm -f /data/local/tmp/sunrex-fill
  fault_solve "full disk"
  check "faults: no crash line in the event log but the injected one" sh -c "! adb shell cat /data/user_de/0/$P/files/events.log | grep 'CRASH' | grep -qv 'e2e: injected crash'"
  check "faults: no Sunrex crash in logcat but the injected one" sh -c "! adb logcat -d -b crash | grep -A3 'Process: $P' | grep -E 'Exception|Error' | grep -qv 'e2e: injected crash'"
  hook CLEAR
}

# L4 (CORE-39): cold start of this build vs main's, both plain release APKs (same signing key) on the same emulator.
# Each install gets its shipped profile applied (ProfileInstaller, then a speed-profile compile, as a phone does a while
# after install), then PERF_N cold starts (process killed in the background). A B B A order cancels emulator drift.
perf_prepare() { # perf_prepare APK
  adb uninstall $P >/dev/null 2>&1; adb install "$1" >/dev/null || return 1
  [ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
  adb shell am start -W -n $P/$C.MainActivity >/dev/null; sleep 8; home
  adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE -n $P/androidx.profileinstaller.ProfileInstallReceiver >/dev/null 2>&1
  sleep 3; adb shell am force-stop $P
  adb shell cmd package compile -f -m speed-profile $P >/dev/null 2>&1
}
perf_starts() { # perf_starts N: N cold start times (ms), one per line
  for _ in $(seq "$1"); do
    home; adb shell am kill $P; sleep 2
    adb shell am start -W -n $P/$C.MainActivity | grep -oE 'TotalTime: [0-9]+' | grep -oE '[0-9]+'
  done
}
pct() { sort -n | awk -v p="$1" '{a[NR] = $1} END {i = int((NR - 1) * p / 100 + 0.5) + 1; print a[i]}'; } # pct P < values
scenario_perf() {
  log "== L4: cold start p50/p95, this build vs main =="
  if [ ! -f "${BASE_APK:-}" ] || [ ! -f "${PLAIN_APK:-}" ]; then note "perf: main's APK and this build's plain release APK present" false; return; fi
  local n=${PERF_N:-10} base="" cand=""
  # A B, then B A: whichever build is measured first after the emulator settles is slower (seen with two identical
  # profiles, run 48933780891), so each build goes first once.
  perf_prepare "$BASE_APK" && base="$base $(perf_starts "$n" | tr '\n' ' ')"
  perf_prepare "$PLAIN_APK" && cand="$cand $(perf_starts "$n" | tr '\n' ' ')"
  perf_prepare "$PLAIN_APK" && cand="$cand $(perf_starts "$n" | tr '\n' ' ')"
  perf_prepare "$BASE_APK" && base="$base $(perf_starts "$n" | tr '\n' ' ')"
  local b50 b95 c50 c95
  b50=$(echo $base | tr ' ' '\n' | pct 50); b95=$(echo $base | tr ' ' '\n' | pct 95)
  c50=$(echo $cand | tr ' ' '\n' | pct 50); c95=$(echo $cand | tr ' ' '\n' | pct 95)
  log "perf: main cold start ms p50 $b50 p95 $b95 (n=$(echo $base | wc -w)):$base"
  log "perf: this build cold start ms p50 $c50 p95 $c95 (n=$(echo $cand | wc -w)):$cand"
  echo "perf API $API: main p50 $b50 / p95 $b95 ms; this build p50 $c50 / p95 $c95 ms" >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
  check "perf: $(( 2 * n )) cold starts measured for each build" sh -c "[ $(echo $base | wc -w) -ge $(( 2 * n )) ] && [ $(echo $cand | wc -w) -ge $(( 2 * n )) ]"
  check "perf: this build's p50 no more than 10 % slower than main's" sh -c "[ ${c50:-999999} -le $(( ${b50:-0} * 110 / 100 )) ]"
  adb uninstall $P >/dev/null 2>&1; adb install "$APK" >/dev/null # back to the e2e build for anything after
  [ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
}

# L4 (CORE-39): record what app start, the editor and a full ring (sound, ring screen, mission) execute, as an ART
# profile with real names (profileGen build: release without R8). The text lands in shots/ for baseline-prof.txt.
scenario_profilegen() {
  log "== L4: record the app-start and ring-path profile =="
  if [ ! -f "${PROFILE_APK:-}" ]; then note "profilegen: profileGen APK present" false; return; fi
  adb uninstall $P >/dev/null 2>&1; check "profilegen: profileGen APK installs" adb install "$PROFILE_APK" || return
  [ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
  adb shell cmd package compile --reset $P >/dev/null 2>&1
  for _ in 1 2 3; do home; adb shell am kill $P; sleep 2; adb shell am start -W -n $P/$C.MainActivity >/dev/null; sleep 3; done
  open_editor; save_alarm; hook CLEAR
  hook ADD --ei inMinutes 1 --es label profile; home; screen_off
  check "profilegen: rings" wait_for 150 ringing
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1; wait_for 20 ring_screen_top
  check "profilegen: mission solved" solve_rest
  check "profilegen: quiet" wait_for 10 quiet
  open_app; sleep 3
  local pid; pid=$(adb shell pidof $P | tr -d '\r')
  [ -n "$pid" ] && adb shell kill -s SIGUSR1 "$pid"; sleep 5 # ART writes the profile now
  adb shell cmd package dump-profiles --dump-classes-and-methods $P >/dev/null 2>&1 || adb shell cmd package dump-profiles $P >/dev/null 2>&1
  mkdir -p shots; adb pull "/data/misc/profman/$P-primary.prof.txt" shots/profile-raw.txt >/dev/null 2>&1
  check "profilegen: profile recorded" sh -c "[ \$(grep -c 'com/runes/sunrex' shots/profile-raw.txt 2>/dev/null || echo 0) -gt 50 ]"
  log "  profile lines: $(wc -l < shots/profile-raw.txt 2>/dev/null), own code: $(grep -c 'com/runes/sunrex' shots/profile-raw.txt 2>/dev/null)"
  hook CLEAR; adb uninstall $P >/dev/null 2>&1; adb install "$APK" >/dev/null
  [ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
}

set_tz() { # G2: change the time zone like Settings does (alarm service), fall back to prop + broadcast
  adb shell service call alarm 3 s16 "$1" >/dev/null 2>&1; sleep 2
  if [ "$(adb shell getprop persist.sys.timezone | tr -d '\r')" != "$1" ]; then
    adb shell setprop persist.sys.timezone "$1"; adb shell am broadcast -a android.intent.action.TIMEZONE_CHANGED --es time-zone "$1" >/dev/null; sleep 2
  fi
  log "  time zone now $(adb shell getprop persist.sys.timezone | tr -d '\r')"
}
# set_dt MMDDhhmmYYYY.ss in the phone's zone (CORE-17: converted on the host with that zone's rules and set as UTC,
# so it's right even where the shell's `date` ignores the zone and prints UTC).
set_dt() {
  local z u; z=$(adb shell getprop persist.sys.timezone | tr -d '\r')
  u=$(python3 -c 'import sys,datetime as d,zoneinfo as zi; s=sys.argv[1]; t=d.datetime(int(s[8:12]),int(s[0:2]),int(s[2:4]),int(s[4:6]),int(s[6:8]),int(s[13:15]),tzinfo=zi.ZoneInfo(sys.argv[2] or "UTC")); print(t.astimezone(d.timezone.utc).strftime("%m%d%H%M%Y.%S"))' "$1" "$z")
  adb shell "date -u $u" >/dev/null; sleep 2
}
set_utc() { adb shell "date -u $(python3 -c 'import sys,datetime as d; print(d.datetime.fromisoformat(sys.argv[1]).strftime("%m%d%H%M%Y.%S"))' "$1")" >/dev/null; sleep 2; } # set_utc 2027-03-14T06:59:30
utc_ms() { python3 -c 'import sys,datetime as d; print(int(d.datetime.fromisoformat(sys.argv[1]).replace(tzinfo=d.timezone.utc).timestamp()) * 1000)' "$1"; }
next_at() { # earliest armed ring time (ms) of a real alarm, from the scheduler's device-protected prefs
  adb shell cat /data/user_de/0/$P/shared_prefs/scheduler.xml 2>/dev/null | grep -oE 'name="at_[0-9]+" value="[0-9]+"' |
    grep -oE 'value="[0-9]+"' | grep -oE '[0-9]+' | sort -n | head -1
}
armed_for() { # armed_for 2027-03-14T07:30 : the next ring is exactly that UTC instant
  local want got; want=$(utc_ms "$1"); got=$(next_at)
  log "  next ring $(python3 -c 'import sys,datetime as d; print(d.datetime.fromtimestamp(int(sys.argv[1] or 0)/1000, d.timezone.utc).isoformat())' "${got:-0}") UTC, want $1"
  [ "$got" = "$want" ]
}
tz_ring() { # tz_ring NAME: rings now, solved, quiet
  check "$1: rings" wait_for 90 ringing || { ring_diag; return 1; }
  screen_on; check "$1: solved" solve 3; check "$1: quiet" wait_for 10 quiet
  screen_off; clock_plus 200 # answer "Still up?", or its re-ring fires at the test's next clock jump (as in soak_ring)
  check "$1: Still up? shown" wait_for 40 has_text "Still up?"
  check "$1: confirmed awake" tap_text "I'm up"
  screen_off
}
stats() { # G2: sums of the G1 counters (DUE ON_TIME LATE MISSED SHOWN BLOCKED) from device-protected prefs
  adb shell cat /data/user_de/0/$P/shared_prefs/ring_stats.xml 2>/dev/null | grep -o '>[0-9,]*<' | tr -d '<>' |
    awk -F, '{for (i = 1; i <= 6; i++) s[i] += $i} END {printf "%d %d %d %d %d %d", s[1], s[2], s[3], s[4], s[5], s[6]}'
}
soak_ring() { # soak_ring MMDD hhmm name: clock to 20 s before, rings, screen up, solved, "Still up?" answered
  set_dt "$1$(printf %04d $((10#$2 - 1)))2027.40"
  check "$3: rings" wait_for 90 ringing || { ring_diag; hook CLEAR; return 1; }
  check "$3: mission screen on top" wait_for 30 ring_screen_top || ring_diag
  check "$3: sound within 5 s" latency_ok "sound started" 5000
  screen_on
  check "$3: solved" solve 3
  check "$3: quiet" wait_for 10 quiet
  # CORE-7: like flow. Run 47190441776 left "Still up?" unanswered (screen on: no full-screen page), so its re-ring
  # fired at the next clock jump and every later ring overlapped the one before (cascade of FAILs, counters off).
  screen_off; clock_plus 200
  check "$3: Still up? shown" wait_for 40 has_text "Still up?"
  check "$3: confirmed awake" tap_text "I'm up"
  clock_plus 75
  check "$3: no re-ring after confirming" quiet_for 10
  screen_off
}
scenario_soak() { # G2, manual only: 7 alarm days stepped on the clock, 3 alarms a day, 21 rings, ~60 emulator minutes
  log "== G2: 7-day soak: Doze + saver (day 2), reboot (day 3), DST (day 5, New York), time-zone change (day 5) =="
  open_app; hook CLEAR
  adb shell rm -f /data/user_de/0/$P/shared_prefs/ring_stats.xml
  set_tz America/New_York
  set_dt 031005002027.00 # Wed 10 Mar 2027; US clocks go forward on Sun 14 Mar (day 5)
  for t in "6 30" "13 15" "22 45"; do set -- $t; hook ADD --ei hour $1 --ei minute $2 --ei days 127 --es label "soak$1"; done
  home; screen_off
  local d day before="" extra="" skip_log=0
  for d in 1 2 3 4 5 6 7; do
    day=$(printf "03%02d" $((9 + d)))
    log "-- day $d ($day) --"
    if [ $d = 2 ]; then
      adb shell dumpsys battery unplug; adb shell dumpsys battery set level 15
      adb shell dumpsys deviceidle force-idle >/dev/null; adb shell settings put global low_power 1
    fi
    if [ $d = 3 ]; then
      before=$(stats); set_dt "${day}05002027.00"; reboot_dev; boot_wait
      # CORE-7: the emulator boots with the host's real clock (December 2026), so put 2027 back at once; else the
      # alarms re-armed for the real date fire on the next jump and overlap the soak rings (run 47200698617).
      adb shell settings put global auto_time 0; set_dt "${day}05012027.00"; screen_off
      log "  clock after reboot: $(adb shell date | tr -d '\r')"
      check "day 3: re-armed after reboot" wait_for 60 armed
      # CORE-17: the emulator comes back from the reboot in UTC (run 47350803897), so day 5 never crossed New York's
      # DST gap. Put the zone back like a phone would keep it; the app re-arms on TIMEZONE_CHANGED.
      set_tz America/New_York
      check "day 3: zone back to New York after the reboot" sh -c "adb shell date +%Z | grep -qE 'EST|EDT'"
      if ! quiet_for 20; then
        # The boot re-arm ran on the host's December clock; the jump to 2027 then fires those times at once (the newest
        # latency line is days long). That is the test's clock, not a boot bug: stop it and go on. Anything else fails.
        # Its own "sound started" line comes a few seconds after the service shows up (run 47284632043 read day 2's).
        local n0 lat; n0=$(evlog | grep -c "latency: sound started")
        newer_latency() { [ "$(evlog | grep -c "latency: sound started")" -gt "$n0" ]; }
        wait_for 30 newer_latency
        lat=$(evlog | grep "latency: sound started" | tail -1 | grep -oE '[0-9]+ms' | tr -d 'ms')
        log "  ringing after the clock fix, newest sound latency ${lat:-none} ms"
        if [ "${lat:-0}" -gt 86400000 ]; then
          note "day 3: nothing ringing before the first alarm (boot ran on the host clock)" false
          hook STOP; check "day 3: stray clock-jump ring stopped" wait_for 20 quiet; sleep 5
          # Its counters and log lines are the test's, not the soak's: remember them to take them out at the end.
          extra=$(paste -d' ' <(echo "$(stats)" | tr ' ' '\n') <(echo "$before" | tr ' ' '\n') | awk 'NF == 2 {printf "%d ", $1 - $2}' | sed 's/ $//')
          skip_log=$(evlog | wc -l); log "  stray ring counters (due on-time late missed shown blocked): $extra"
        else
          check "day 3: nothing ringing before the first alarm" false
        fi
      fi
    fi
    if [ $d = 5 ]; then # live across the DST gap: 01:59 -> 03:00
      set_dt "${day}01592027.00"; sleep 70
      log "  after the DST gap: $(adb shell date | tr -d '\r')"
      check "day 5: phone clock crossed the DST gap (03:xx EDT)" sh -c "adb shell date +%H%Z | grep -q '^03EDT'"
    fi
    soak_ring "$day" 0630 "day $d 06:30"
    soak_ring "$day" 1315 "day $d 13:15"
    [ $d = 5 ] && set_tz Europe/Berlin
    soak_ring "$day" 2245 "day $d 22:45"
    if [ $d = 2 ]; then
      adb shell dumpsys deviceidle unforce >/dev/null; adb shell dumpsys battery reset; adb shell settings put global low_power 0
    fi
  done
  local s; s=$(stats); log "  counters (due on-time late missed shown blocked): $s"
  if [ -n "$extra" ]; then # day 3's stray clock-jump ring taken out
    s=$(paste -d' ' <(echo "$s" | tr ' ' '\n') <(echo "$extra" | tr ' ' '\n') | awk 'NF == 2 {printf "%d ", $1 - $2}' | sed 's/ $//')
    log "  counters without the stray ring: $s"
  fi
  check "counters: 21 due, 21 on time, 0 late, 0 missed" sh -c "echo '$s' | grep -q '^21 21 0 0 '"
  check "counters: 21 screens shown, 0 blocked" sh -c "echo '$s' | grep -q ' 21 0$'"
  adb shell cat /data/user_de/0/$P/files/events.log | grep -n -B4 -A1 MISSED | head -30 # shown when the check below fails
  # Day 3's reboot runs on the host's December clock; putting 2027 back makes the app report those December times as
  # missed "because the clock changed" (right for a real clock jump; run 47301631815). Only those lines are excused.
  local boot_jump='^03-12 05:0[0-2]:[0-9]{2} MISSED #[0-9]+ at [^:]+:[0-9]{2}( [AP]M)?: the clock or time zone changed'
  check "no MISSED in the log (day 3 boot-clock lines excused)" sh -c "! adb shell cat /data/user_de/0/$P/files/events.log | tail -n +$((${skip_log:-0} + 1)) | grep MISSED | grep -qvE '$boot_jump'"
  [ "$FAILS" -gt 0 ] && { log "  event log tail:"; adb shell cat /data/user_de/0/$P/files/events.log | tail -80 | sed 's/^/    /'; }
  set_tz UTC; hook CLEAR
}

scenario_resume() { # H2: an unsolved ring cut off by force-stop, then by a reboot, rings again (app start / boot)
  log "== H2: unsolved ring resumes after force-stop (on app start) and after reboot (on boot) =="
  open_app; hook CLEAR
  hook ADD --ei inMinutes 2 --es label resume
  home; screen_off
  check "rings" wait_for 200 ringing
  adb shell am force-stop $P; sleep 3
  check "quiet after force-stop" quiet
  open_app
  check "rings again on app start" wait_for 30 ringing
  # Killed within 3 s of ringing, a slow phone may not have saved "it is ringing" yet: then the late-ring rescue brings it
  # back instead (runs 50097253157, 51185186311). Either way it rang again, and the log says why.
  check "log: resumed after app start" evlog_has "RESUMING unsolved ring .* after app start\|not ringing yet at a re-arm .*ringing it now" ||
    { log "  event log tail:"; evlog | tail -25 | sed 's/^/    /'; } # PR #14 run 50097253157 (API 34): rang again, other line
  reboot_dev; boot_wait
  check "rings again after reboot" wait_for 120 ringing
  check "log: resumed after boot" evlog_has "RESUMING unsolved ring .* after [A-Z_]*BOOT"
  check "sound playing after a resume at boot" wait_for 20 sound_on # rows 46/48/49: the boot-path ring must be audible
  check "audio hardening left the ring alone (resume)" hardening_ok
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1
  # Right after boot the screen is on and unlocked, where Android shows a full-screen alert only as a banner and
  # may refuse the direct start; a real phone that rebooted overnight is off and locked. Screen off, then on, is that case.
  if ! wait_for 30 ring_screen_top; then
    note "ring screen on top right after boot (banner only)" false || true
    screen_off; sleep 3; screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1
  fi
  # CORE-2: was a NOTE (API 34: overlay read as off after boot = the e2e's own app op lost by `adb reboot`, see
  # reboot_dev). With the op saved, the ring screen must come back by itself.
  if ! wait_for 30 ring_screen_top; then
    check "ring screen by itself after a resume at boot" false || true
    ring_diag; open_app
  fi
  check "log: overlay still allowed after boot" sh -c "! adb shell cat /data/user_de/0/$P/files/events.log | sed -n '/RESUMING unsolved ring .* after [A-Z_]*BOOT/,\$p' | grep -q 'display over apps off'"
  check "mission screen on top after resume" wait_for 30 ring_screen_top
  # CORE-2: run 47162368396 (API 34): the ring screen came back by itself after boot but drew black (no sums in the
  # UI tree) while the emulator's GPU logged "invalid color buffer". Collect evidence, then do what a user would:
  # power off and on. NOTE if only that helps (emulator rendering), FAIL below if the mission never draws.
  if ! wait_for 20 has_sum; then
    note "mission drawn right after a resume at boot" false || true
    log "  ui: $(ui | head -c 600)"
    adb shell dumpsys window windows | grep -E 'Window #|mHasSurface|isOnScreen|mDrawState' | grep -A3 RingActivity | head -12
    adb logcat -d | grep -iE 'RingActivity|OpenGLRenderer|HWUI|EGL|SurfaceFlinger.*sunrex' | tail -20
    screen_off; sleep 3; screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1
    wait_for 10 ring_screen_top || open_app
  fi
  check "mission solved after resume" solve_rest
  check "quiet after mission (resume)" wait_for 10 quiet
  open_app
  check "not resumed again once solved" quiet_for 20
  hook CLEAR
}

# A1: pending one-off rings (a snooze, the "Still up?" check) are saved like alarms and come back after Android erased
# them: force-stop -> app start, and reboot. Then they still fire.
pending_has() { local d; d=$(adb shell dumpsys alarm | python3 .github/e2e/pending_alarms.py) || return 2; grep -q "com.runes.sunrex.$1" <<< "$d"; }
not_pending() { pending_has "$1"; [ $? = 1 ]; }
snooze_at() { adb shell cat /data/user_de/0/$P/shared_prefs/scheduler.xml 2>/dev/null | grep -oE 'name="at_-1000900" value="[0-9]+"' | grep -oE '[0-9]{10,}'; }
scenario_rearm() {
  log "== A1: pending snooze + Still up? check re-armed after force-stop (app start) and after reboot =="
  open_app; hook CLEAR
  hook SNOOZE --ei minutes 12 --es label rearmsnz
  hook WAKE_CHECK
  home
  check "rearm: snooze armed" pending_has RING
  check "rearm: Still up? check armed" pending_has WAKE_CHECK
  local at; at=$(snooze_at); log "  snooze due at ${at:-none}"
  adb shell am force-stop $P; sleep 3
  check "rearm: force-stop erased the snooze (Android)" not_pending RING
  check "rearm: force-stop erased the Still up? check (Android)" not_pending WAKE_CHECK
  open_app
  check "rearm: snooze re-armed on app start" wait_for 20 pending_has RING
  check "rearm: Still up? check re-armed on app start" wait_for 20 pending_has WAKE_CHECK
  check "rearm: snooze keeps its time" sh -c "[ '$(snooze_at)' = '$at' ]"
  home
  reboot_dev; boot_wait
  check "rearm: snooze re-armed after reboot" wait_for 120 pending_has RING
  check "rearm: Still up? check re-armed after reboot" wait_for 60 pending_has WAKE_CHECK
  check "rearm: snooze keeps its time after reboot" sh -c "[ '$(snooze_at)' = '$at' ]"
  screen_off; clock_plus 200
  check "rearm: Still up? shown after the restarts" wait_for 40 has_text "Still up?"
  check "rearm: confirmed awake" tap_text "I'm up"
  screen_off
  if [ -n "$at" ]; then # to 20 s before the snooze
    adb shell "date -u $(python3 -c 'import sys,datetime as d; print(d.datetime.fromtimestamp(int(sys.argv[1]) / 1000 - 20, d.timezone.utc).strftime("%m%d%H%M%Y.%S"))' "$at")" >/dev/null; sleep 2
  fi
  check "rearm: snooze rings after the restarts" wait_for 90 ringing
  check "rearm: snooze sound on" wait_for 10 sound_on
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1; wait_for 20 ring_screen_top || open_app
  check "rearm: snooze label on the mission" wait_for 10 has_text "rearmsnz"
  check "rearm: mission solved" solve_rest
  check "rearm: quiet after mission" wait_for 10 quiet
  hook CLEAR
  adb shell date -u "$(date -u +%m%d%H%M%Y.%S)" >/dev/null # real time again
}

# A4 (issue #9): alarms waiting behind a ring are saved, so a process death mid-ring (kill -9, a crash) can't drop them.
queue_round() { # queue_round kill|crash
  local k=$1 q0 r0
  hook CLEAR
  # Both alarms in the same minute of adding (run 48849060849: added at :59 and :01, the second landed a minute late).
  while [ "$(adb shell date +%S | tr -d '\r')" -ge 45 ] 2>/dev/null; do sleep 2; done
  hook ADD --ei inMinutes 1 --es label "qfirst$k"; hook ADD --ei inMinutes 2 --es label "qsecond$k"
  home; screen_off
  q0=$(evlog | grep -c 'queued #'); r0=$(evlog | grep -c 'alarm(s) waiting in line')
  check "queue $k: first alarm rings" wait_for 150 ringing
  queued_more() { [ "$(evlog | grep -c 'queued #')" -gt "$q0" ]; }
  check "queue $k: second alarm waits in line" wait_for 100 queued_more
  if [ "$k" = kill ]; then
    adb shell "kill -9 \$(pidof $P)"; sleep 2
  else
    screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1; wait_for 20 ring_screen_top
    hook CRASH_MAIN; sleep 3
    check "queue crash: crash logged" evlog_has "e2e: injected crash on the main thread"
  fi
  check "queue $k: first alarm back after the process died" wait_for 90 sound_on
  restored_more() { [ "$(evlog | grep -c 'alarm(s) waiting in line')" -gt "$r0" ]; }
  check "queue $k: line restored in the new process" wait_for 30 restored_more
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1
  wait_for 30 ring_screen_top || open_app
  adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0; sleep 2
  # The second alarm rings the moment the first mission is done, so solve_rest (which runs until quiet) would go
  # on into its sums: solve the first mission only, until the second alarm's label is on the ring screen.
  first_solved() {
    for _ in 1 2 3 4 5 6; do
      has_text "qsecond$k" && return 0
      if wait_for 8 has_sum; then has_text "qsecond$k" && return 0; solve 1 || return 1; fi
    done
    wait_for 20 has_text "qsecond$k"
  }
  check "queue $k: first mission solved" first_solved
  check "queue $k: second alarm rings next" wait_for 20 ringing
  check "queue $k: second alarm's mission shown" wait_for 30 has_text "qsecond$k"
  check "queue $k: second mission solved" solve_rest
  check "queue $k: quiet after both" wait_for 10 quiet
  check "queue $k: second not reported missed" sh -c "! adb shell cat /data/user_de/0/$P/files/events.log | tail -60 | grep -q 'MISSED'"
}
scenario_queue() {
  log "== A4: a queued alarm survives kill -9 and a crash mid-ring =="
  open_app
  queue_round kill
  queue_round crash
  hook CLEAR
}

scenario_idle() { # I4, manual only: standby cost with alarms armed and no ring, IDLE_MIN minutes (default 30)
  local mins=${IDLE_MIN:-30}
  log "== I4: idle cost over $mins min (3 alarms armed, standby notification, screen off, unplugged, Doze) =="
  open_app; hook CLEAR
  for h in 6 7 8; do hook ADD --ei hour $h --ei minute 30 --ei days 127 --es label "idle$h"; done
  set_clock 1200 00; sleep 5 # alarms are 18+ hours away
  if [ "${STANDBY_SERVICE:-on}" = off ]; then log "  standby service built off (A5): idle cost measured without it"
  else check "standby service running" sh -c "adb shell dumpsys activity services $P | grep -q StandbyService"; fi
  home; screen_off; adb shell dumpsys battery unplug
  adb shell dumpsys batterystats --reset >/dev/null
  local start; start=$(date +%s)
  while [ $(( $(date +%s) - start )) -lt $(( mins * 60 )) ]; do
    adb shell dumpsys deviceidle step deep >/dev/null; sleep 60
  done
  # CORE-7: run 47190446375 read no uid (API 37 prints appId=) and judged the system's own wake locks
  # (deviceidle_maint, AnyMotionDetector) as Sunrex's. Find the uid, then keep only Sunrex's uid section.
  local uid; uid=$(adb shell cmd package list packages -U $P | tr -d '\r' | grep -m1 -oE 'uid:[0-9]+' | cut -d: -f2)
  [ -z "$uid" ] && uid=$(adb shell dumpsys package $P | grep -m1 -oE '(userId|appId)=[0-9]+' | cut -d= -f2)
  local u0a="u0a$(( uid - 10000 ))"
  adb shell dumpsys batterystats $P > idle-all.txt
  awk -v u="$u0a:" '$1 == u {on = 1; print; next} on && /^  [^ ]/ {on = 0} on' idle-all.txt > idle-stats.txt
  [ -s idle-stats.txt ] || { log "  no $u0a section found, using the whole dump"; cp idle-all.txt idle-stats.txt; }
  log "  app uid $uid ($u0a), batterystats for $P over $mins min:"
  grep -E "Wakeup alarm|Wake lock|wake lock|Cpu:|Total cpu|Foreground services|Jobs|Sync|Wifi|Mobile network|Estimated power" idle-stats.txt | sed 's/^/    /' | head -30
  local wakeups cpu
  wakeups=$(grep -oE 'Wakeup alarm [^:]*: [0-9]+' idle-stats.txt | grep -oE '[0-9]+$' | paste -sd+ | bc 2>/dev/null); wakeups=${wakeups:-0}
  cpu=$(grep -m1 -oE 'Cpu: [0-9hms ]+usr' idle-stats.txt | head -1)
  log "  wakeup alarms: $wakeups, cpu: ${cpu:-none}"
  check "no wakeup alarms while idle" [ "$wakeups" -eq 0 ]
  check "no partial wake lock held over 1 s" sh -c "! grep -E 'Wake lock .* ([0-9]+m |[1-9][0-9]*s )' idle-stats.txt | grep -q partial"
  adb shell dumpsys battery reset; hook CLEAR
}

# PERMS-2/3/4 + LITE: everything allowed -> no banner anywhere; an optional extra off (stock phone) -> no banner, marked
# optional in Settings; notifications revoked -> one banner, no wall; saving an alarm asks with Android's dialog.
BANNERS='needs notifications to ring|show the alarm over your lock screen|so the mission shows even when|Battery optimization is still on|Exact alarms are off|switch is off for Sunrex|Set up Sunrex for your|battery mode. Alarms may not ring|hid the alarm screen|force-closed Sunrex'
# Nodes (not text= attributes: the dump showed a banner's text elsewhere in its node, run 47283603972) with a banner phrase.
banner_count() { ui | grep -oE '<node [^>]*>' | grep -cE "($BANNERS)"; }
banners_are() {
  local n; n=$(banner_count); log "  banners on screen: $n (want $1)"
  [ "$n" = "$1" ] || log "  banner nodes: $(ui | grep -oE '<node [^>]*>' | grep -E "($BANNERS)" | cut -c1-300 | tr '\n' '|')"
  [ "$n" = "$1" ]
}
grant_all() {
  [ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
  [ "$API" -ge 34 ] && adb shell appops set $P USE_FULL_SCREEN_INTENT allow
  adb shell appops set $P SYSTEM_ALERT_WINDOW allow
  adb shell dumpsys deviceidle whitelist +$P >/dev/null
}
no_fix_buttons() { ! ui | grep -qE 'text="(Fix it|Turn it off)"'; }
front() { home; adb shell am start -W -n $P/$C.MainActivity >/dev/null; wait_for 20 app_ready; sleep 2; }
# The checks have their own page behind the gear, "Can I ring?"; two steps back to the list.
open_checks() { tap_desc "Settings" && wait_for 10 has_text "Can I ring" && tap_settled "Can I ring" && sleep 2 && no_text "Default alarm settings"; }
close_checks() { adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1; }
scenario_perms() {
  log "== PERMS: grant all -> no banners; extras off -> still none; notifications revoked -> banner, asked at save =="
  # With no alarm yet the list doesn't warn (nothing to miss): one alarm, so "no banner" below means something.
  hook CLEAR; hook ADD --ei hour 9 --ei minute 0 --es label perms; grant_all
  open_app
  # The banner counts below read 0 on any screen that isn't the alarm list: be on it first (run 47397407577, API 34:
  # PERMS was the shard's first scenario and every dump came back empty, so "0 banners" passed for the wrong reason)
  check "PERMS: alarm list on screen" wait_for 30 list_up
  check "PERMS: all allowed -> no banner on the main screen" wait_for 10 banners_are 0
  shot "perms-all-allowed"
  check "PERMS: settings opens" open_checks
  check "PERMS: all allowed -> nothing to fix in settings" no_fix_buttons
  close_checks
  check "PERMS: state logged as all allowed" evlog_has "): all allowed"
  # LITE (2026-12-18): on a stock phone (the emulator) overlay and battery are optional extras: no banner, no flow,
  # and Settings marks them optional. Vivo/Xiaomi/Oppo and the like still get both (unit tests: PermissionUiTest).
  adb shell appops set $P SYSTEM_ALERT_WINDOW deny; front
  check "PERMS: overlay revoked on a stock phone -> no banner" wait_for 10 banners_are 0
  check "PERMS: ... and no setup flow at launch" no_text "Skip setup"
  check "PERMS: settings opens (overlay off)" open_checks
  # The row may be below the fold. Slow drags of ~30% (no fling): a 300 ms swipe flung past it on API 26 and 34.
  opt_seen() {
    local w h; read -r w h < <(adb shell dumpsys window displays | grep -m1 -oE 'cur=[0-9]+x[0-9]+' | grep -oE '[0-9]+x[0-9]+' | tr x ' ')
    for _ in 1 2 3 4 5 6 7 8; do
      has_text "Optional on this phone" && return 0
      adb shell input swipe $((${w:-1080} / 2)) $((${h:-2000} * 7 / 10)) $((${w:-1080} / 2)) $((${h:-2000} * 4 / 10)) 1500; sleep 1
    done
    has_text "Optional on this phone"
  }
  check "PERMS: ... and marks the overlay optional here" opt_seen ||
    ui | grep -oE 'text="[^"]{2,}"' | head -30 | sed 's/^/  [settings] /' # what the screen showed instead
  shot "perms-overlay-optional"
  close_checks
  adb shell appops set $P SYSTEM_ALERT_WINDOW allow; front
  adb shell dumpsys deviceidle whitelist -$P >/dev/null; front
  check "PERMS: battery optimisation on, stock phone -> still no banner" wait_for 10 banners_are 0
  adb shell dumpsys deviceidle whitelist +$P >/dev/null; front
  if [ "$API" -ge 33 ]; then
    adb shell pm revoke $P android.permission.POST_NOTIFICATIONS; sleep 2 # Android kills the app on a revoke
    adb shell am start -W -n $P/$C.MainActivity >/dev/null
    check "PERMS: revoked notifications -> no wall, the list opens" wait_for 20 list_up
    check "PERMS: ... with exactly the notifications banner" wait_for 10 banners_are 1
    check "PERMS: ... and it is that banner" has_text "needs notifications to ring"
    shot "perms-notifications-banner"
    # LITE: saving an alarm asks just in time, with Android's own dialog (no page of ours in front of it).
    check "PERMS: editor opens with notifications off" open_editor
    check "PERMS: alarm saved with notifications off" save_alarm
    check "PERMS: save asks for notifications right away" wait_for 10 has_text "permission_allow_button"
    shot "perms-ask-at-save"
    # shellcheck disable=SC2046 # two words on purpose: x y
    adb shell input tap $(bounds resource-id "com.android.permissioncontroller:id/permission_allow_button" | awk '{print int(($1+$3)/2), int(($2+$4)/2)}') 2>/dev/null
    check "PERMS: granted -> back on the alarm list" wait_for 20 list_up
    check "PERMS: ... with no banner" wait_for 10 banners_are 0
    check "PERMS: ... and no setup flow (nothing else needed here)" no_text "Skip setup"
    hook CLEAR
  fi
  adb shell dumpsys deviceidle whitelist -$P >/dev/null # the doze scenarios need Sunrex optimised, like a fresh install
  adb shell am force-stop $P; open_app
  check "PERMS: battery optimised again -> list, no flow (an extra on this phone)" list_up
}

instr_ok() { echo "$INSTR_OUT" | grep -q "^OK (" && ! echo "$INSTR_OUT" | grep -q "Process crashed"; }
scenario_instr() { # CORE-15, manual only: the real-phone instrumentation tests (Test Lab / BrowserStack) on the emulator
  log "== CORE-15: RealPhoneRingTest + RealPhoneHardeningTest (am instrument) =="
  [ -f plain-debug.apk ] && [ -f test.apk ] || { check "instrumentation APKs present" false; return; }
  adb uninstall $P >/dev/null 2>&1
  check "debug app installs" adb install -r plain-debug.apk
  check "test APK installs" adb install -r test.apk
  INSTR_OUT=$(adb shell am instrument -w \
    -e class com.runes.sunrex.RealPhoneRingTest,com.runes.sunrex.RealPhoneHardeningTest \
    $P.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | tr -d '\r')
  echo "$INSTR_OUT" | grep -E 'INSTRUMENTATION_STATUS: (test|stack)=|INSTRUMENTATION_STATUS_CODE|^OK |FAILURES|Tests run' | head -60
  adb logcat -d -s SunrexRealPhone:* | grep -E 'SKIPPED|players|limiter|hardening' | head -20
  check "instrumentation: all passed or skipped (OK line)" instr_ok
  [ "$API" -ge 37 ] && note "API 37: hardening + limiter tests skip on the emulator (no shell command / limiter disabled), see logcat above" true
  adb uninstall $P >/dev/null 2>&1; adb install -r "$APK" >/dev/null # back to the e2e build for anything after
}

scenario_tz() { # CORE-17: DST gap/overlap, travel across zones (incl. +5:45 and Lord Howe's 30-min DST), zone change mid-ring
  log "== CORE-17: time zones and DST =="
  local orig; orig=$(adb shell getprop persist.sys.timezone | tr -d '\r')
  open_app; hook CLEAR; home
  # Rule (RELIABILITY): a wall time that doesn't exist that day rings moved forward by the gap; a repeated one rings once (the first).
  set_tz America/New_York; set_utc 2027-03-14T06:00:00 # Sun 14 Mar 2027 01:00 EST; at 02:00 clocks go to 03:00
  log "  phone: date=$(adb shell date | tr -d '\r'); alarm service: $(adb shell dumpsys alarm | grep -m1 -oE 'nowRTC=[0-9]+=[^ ]+ [^ ]+' | tr -d '\r')"
  hook ADD --ei hour 2 --ei minute 30 --es label gap
  check "tz: 02:30 in the spring gap armed for 03:30 EDT" armed_for 2027-03-14T07:30:00
  screen_off; set_utc 2027-03-14T06:59:30
  check "tz: nothing rings across the gap (01:59 EST -> 03:00 EDT)" quiet_for 50
  set_utc 2027-03-14T07:29:40; tz_ring "tz: spring gap"
  check "tz: rang once (no backup ring)" quiet_for 70
  hook CLEAR
  set_utc 2027-11-07T04:00:00 # Sun 7 Nov 2027 00:00 EDT; at 02:00 EDT clocks go back to 01:00 EST
  hook ADD --ei hour 1 --ei minute 30 --ei days 127 --es label overlap
  check "tz: daily 01:30 armed for the first 01:30 (EDT)" armed_for 2027-11-07T05:30:00
  screen_off; set_utc 2027-11-07T05:29:40; tz_ring "tz: first 01:30"
  check "tz: next ring is tomorrow 01:30 EST, not the repeated hour" armed_for 2027-11-08T06:30:00
  screen_off; set_utc 2027-11-07T06:29:40
  check "tz: the repeated 01:30 (EST) stays quiet" quiet_for 70
  hook CLEAR
  # Travel with a daily 07:00 alarm armed: the next ring follows the new local 07:00.
  set_tz Asia/Dhaka; set_utc 2027-06-01T00:00:00 # 06:00 in Dhaka
  hook ADD --ei hour 7 --ei minute 0 --ei days 127 --es label travel
  check "tz: Dhaka 07:00 (+6)" armed_for 2027-06-01T01:00:00
  set_tz Europe/London; check "tz: London 07:00 BST (+1)" wait_for 20 armed_for 2027-06-01T06:00:00
  set_tz Asia/Kathmandu; check "tz: Kathmandu 07:00 (+5:45)" wait_for 20 armed_for 2027-06-01T01:15:00
  screen_off; set_utc 2027-06-01T01:14:40; tz_ring "tz: Kathmandu 07:00"
  set_tz Australia/Lord_Howe; check "tz: Lord Howe 07:00 (+10:30 in June)" wait_for 20 armed_for 2027-06-01T20:30:00
  hook CLEAR
  # Lord Howe's 30-min DST gap: Sun 3 Oct 2027 02:00 -> 02:30. 02:15 rings at 02:45 (+11).
  set_utc 2027-10-02T14:00:00 # 00:30 +10:30
  hook ADD --ei hour 2 --ei minute 15 --es label lordhowe
  check "tz: Lord Howe 02:15 in its 30-min gap armed for 02:45" armed_for 2027-10-02T15:45:00
  # Zone change while ringing: the ring goes on (its 3 h cycle counts from the alarm instant, not the wall clock).
  screen_off; set_utc 2027-10-02T15:44:40
  check "tz: rings (Lord Howe gap)" wait_for 90 ringing
  set_tz Asia/Kathmandu; sleep 30
  check "tz: still ringing after a zone change mid-ring" ringing
  check "tz: sound still on" sound_on
  check "tz: no ring end logged" sh -c "! adb shell cat /data/user_de/0/$P/files/events.log | tail -20 | grep -q 'ring ended unsolved'"
  screen_on; check "tz: solved after the zone change" solve 3; check "tz: quiet" wait_for 10 quiet
  hook CLEAR
  # A2: the clock moved forward past an armed alarm, then past a pending snooze: each rings at once (once, with the
  # mission) and is not reported missed.
  set_utc 2027-06-02T00:00:00
  local m0; m0=$(evlog | grep -c 'MISSED #')
  hook ADD --ei inMinutes 3 --es label jumped; home; screen_off
  clock_plus 900
  check "tz: clock moved past an armed alarm -> rings" wait_for 60 ringing
  check "tz: clock jump -> sound on" wait_for 10 sound_on
  note "tz: clock jump logged as the cause" evlog_has "clock moved past #"
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1; wait_for 20 ring_screen_top || open_app
  check "tz: clock jump -> mission shown" wait_for 10 has_text "jumped"
  check "tz: clock jump -> solved" solve_rest; check "tz: clock jump -> quiet" wait_for 10 quiet
  check "tz: clock jump -> rang once" quiet_for 70
  hook CLEAR
  hook SNOOZE --ei minutes 5 --es label jumpsnz; home; screen_off
  clock_plus 900
  check "tz: clock moved past a pending snooze -> rings" wait_for 60 ringing
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1; wait_for 20 ring_screen_top || open_app
  check "tz: snooze after the jump -> mission shown" wait_for 10 has_text "jumpsnz"
  check "tz: snooze after the jump -> solved" solve_rest; check "tz: snooze after the jump -> quiet" wait_for 10 quiet
  check "tz: snooze after the jump -> rang once" quiet_for 70
  check "tz: clock jumps -> nothing reported missed" sh -c "[ \$((\$(adb shell cat /data/user_de/0/$P/files/events.log | grep -c 'MISSED #') - $m0)) = 0 ]"
  hook CLEAR
  set_tz "${orig:-UTC}"; adb shell date -u "$(date -u +%m%d%H%M%Y.%S)" >/dev/null
}

# CORE-19 chaos: one disruption, chosen by the seeded $RANDOM. Leaves the phone usable (each one is undone, except
# battery saver, screen and rotation, which stay as chosen until the next pick).
chaos_fill=""
chaos_step() {
  local pid
  case $((RANDOM % 11)) in
    0) pid=$(adb shell pidof $P | tr -d '\r'); log "  chaos: kill -9 ($pid)"; [ -n "$pid" ] && adb shell kill -9 "$pid" ;;
    1) log "  chaos: am kill"; adb shell am kill $P ;;
    2) log "  chaos: battery saver $([ $((RANDOM % 2)) = 0 ] && echo on || echo off)"; adb shell cmd power set-mode $((RANDOM % 2)) >/dev/null 2>&1 ;;
    3) log "  chaos: airplane on then off"; adb shell cmd connectivity airplane-mode enable >/dev/null 2>&1; sleep 5; adb shell cmd connectivity airplane-mode disable >/dev/null 2>&1 ;;
    4) log "  chaos: clock -10 min and back"; clock_plus -600; sleep 5; clock_plus 600 ;;
    5) log "  chaos: zone to Asia/Kathmandu and back"; local z; z=$(adb shell getprop persist.sys.timezone | tr -d '\r'); set_tz Asia/Kathmandu; sleep 5; set_tz "${z:-UTC}" ;;
    6) [ -n "$chaos_fill" ] && return 0
       local free; free=$(adb shell df -k /data | awk 'NR==2 {print $4}' | tr -d '\r')
       chaos_fill=$((free / 1024 - 45)); log "  chaos: /data filled to ~45 MB free (${chaos_fill} MB file)"
       [ "$chaos_fill" -gt 0 ] && adb shell fallocate -l "${chaos_fill}M" /data/local/tmp/chaos.fill 2>/dev/null ||
         adb shell dd if=/dev/zero of=/data/local/tmp/chaos.fill bs=1048576 count="$chaos_fill" 2>/dev/null ;;
    7) log "  chaos: Doze step"; screen_off; adb shell dumpsys deviceidle step deep >/dev/null ;;
    8) log "  chaos: screen off/on"; screen_off; sleep 3; screen_on ;;
    9) log "  chaos: rotate"; adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation $((RANDOM % 4)) ;;
    *) log "  chaos: force Doze"; screen_off; adb shell dumpsys deviceidle force-idle >/dev/null ;;
  esac
  return 0
}
chaos_undo_fill() { [ -n "$chaos_fill" ] && { adb shell rm -f /data/local/tmp/chaos.fill; log "  chaos: /data freed"; chaos_fill=""; }; return 0; }
chaos_solve() { # a rotation or kill may recreate the screen mid-mission
  # CORE-28: portrait before solving, as the main scenario does (line ~113). Chaos seeds 1796392820 (round 7) and
  # 527049984 (round 8) rang and showed the mission after a random rotate, then the solver lost the sum while scrolling
  # the landscape keypad: a test-driver limit (owner decision a), not an app fault. The rotation itself still hits the
  # ringing screen (recreated mid-ring), and landscape typing stays covered by type_answer's verify.
  adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0; sleep 2
  wait_for 15 ring_screen_top
  solve 3 || solve_rest
}
no_crash_line() { ! evlog | grep -q 'CRASH'; }
scenario_chaos() { # CORE-19, manual + weekly (API 34): CHAOS_MIN minutes (30) of alarms every 3-4 min with random disruptions
  local seed=${CHAOS_SEED:-$(date +%s)} end n=0 inmin wait t
  RANDOM=$seed
  log "== CORE-19: chaos, seed $seed (rerun: CHAOS_SEED=$seed), ${CHAOS_MIN:-30} min =="
  open_app; hook CLEAR; home
  end=$(($(date +%s) + ${CHAOS_MIN:-30} * 60))
  while [ "$(date +%s)" -lt "$end" ]; do
    n=$((n + 1)); inmin=$((3 + RANDOM % 2))
    hook ADD --ei inMinutes "$inmin" --es label "chaos $n"
    check "chaos $n: armed" wait_for 10 armed
    t=$(($(date +%s) + inmin * 60 - 75)) # disruptions until ~75 s before the earliest possible ring
    while [ "$(date +%s)" -lt "$t" ]; do chaos_step; sleep $((10 + RANDOM % 30)); done
    adb shell dumpsys deviceidle unforce >/dev/null
    screen_off
    wait=$((inmin * 60 + 90))
    check "chaos $n: rang" wait_for "$wait" ringing || { ring_diag; hook CLEAR; chaos_undo_fill; continue; }
    check "chaos $n: mission screen showed" wait_for 30 ring_screen_top || ring_diag
    check "chaos $n: sound within 10 s of the alarm time" latency_ok "sound started" 10000
    screen_on
    check "chaos $n: solved" chaos_solve
    check "chaos $n: quiet" wait_for 10 quiet
    chaos_undo_fill
    check "chaos $n: no crash line in the event log" no_crash_line
    hook CLEAR # also drops the "Still up?" check, so it can't ring into the next round
  done
  adb shell cmd power set-mode 0 >/dev/null 2>&1; adb shell settings put system user_rotation 0; adb shell settings put system accelerometer_rotation 1
  log "  chaos: $n alarms, seed $seed"
  adb logcat -d -b crash | grep -E "Process: $P" | head -5
  check "chaos: no Sunrex crash in logcat" sh -c "! adb logcat -d -b crash | grep -q 'Process: $P'"
}

u_missed() { u_evlog "$1" | grep -q 'MISSED'; }
u_evlog() { adb shell cat /data/user_de/$1/$P/files/events.log 2>/dev/null; }
scenario_user2() { # CORE-21, manual only (API 35+): Sunrex in a private space (or a second user); lock/stop it while armed
  log "== CORE-21: private space / second user =="
  [ "$API" -ge 35 ] || { log "  needs API 35+"; return; }
  local u kind=private
  u=$(adb shell pm create-user --profileOf 0 --user-type android.os.usertype.profile.PRIVATE sunrex-private 2>&1 | tr -d '\r' | grep -oE '[0-9]+$')
  if [ -z "$u" ]; then kind=secondary; u=$(adb shell pm create-user sunrex-second 2>&1 | tr -d '\r' | grep -oE '[0-9]+$'); fi
  log "  created $kind user/profile: ${u:-none}"
  check "user2: $kind user created" test -n "$u" || return
  adb shell am start-user -w "$u" >/dev/null 2>&1; sleep 10
  check "user2: Sunrex installed in user $u" sh -c "adb shell pm install-existing --user $u $P | grep -q installed"
  adb shell pm grant --user "$u" $P android.permission.POST_NOTIFICATIONS 2>/dev/null
  adb shell appops set --user "$u" $P USE_FULL_SCREEN_INTENT allow 2>/dev/null
  # 1) running space: the alarm rings like in the main user
  adb shell am broadcast --user "$u" -n $P/$C.E2eHooks -a com.runes.sunrex.e2e.ADD --ei inMinutes 2 --es label space >/dev/null; sleep 3
  log "  alarm service lines for user $u: $(adb shell dumpsys alarm | grep -B1 -A3 'com.runes.sunrex.RING' | grep -oE 'uid=[0-9]+|u[0-9]+a[0-9]+' | sort -u | tr '\n' ' ')"
  check "user2: armed in the $kind user (log)" wait_for 10 sh -c "adb shell cat /data/user_de/$u/$P/files/events.log 2>/dev/null | grep -q 'scheduled #'"
  check "user2: rings while the space is running" wait_for 200 ringing
  log "  ring log: $(u_evlog "$u" | grep -E 'sound started|latency' | tail -2 | tr '\n' '|')"
  adb shell am broadcast --user "$u" -n $P/$C.E2eHooks -a com.runes.sunrex.e2e.CLEAR >/dev/null; sleep 3
  check "user2: quiet after clear" wait_for 20 quiet
  # 2) armed, then the space is locked/stopped (private space "lock" stops the profile): what happens to the alarm?
  adb shell am broadcast --user "$u" -n $P/$C.E2eHooks -a com.runes.sunrex.e2e.ADD --ei inMinutes 2 --es label locked >/dev/null; sleep 3
  local due; due=$(($(adb shell date +%s | tr -d '\r') + 180))
  log "  before stop: RING alarms listed $(adb shell dumpsys alarm | grep -c 'com.runes.sunrex.RING')"
  adb shell am stop-user -w -f "$u" 2>&1 | tr -d '\r' | head -2
  sleep 5
  log "  after stop: RING alarms listed $(adb shell dumpsys alarm | grep -c 'com.runes.sunrex.RING'); user state: $(adb shell am get-started-user-state "$u" 2>&1 | tr -d '\r')"
  while [ "$(adb shell date +%s | tr -d '\r')" -lt "$due" ]; do ringing && break; sleep 5; done
  if ringing; then note "user2: alarm rang although the $kind user was stopped" true; else
    note "user2: stopped $kind user: alarm did NOT ring (Android stops its apps and alarms)" false; fi
  # 3) unlock/start the space again: does the existing missed-alarm path tell the user?
  adb shell am start-user -w "$u" >/dev/null 2>&1; adb shell am unlock-user "$u" >/dev/null 2>&1
  if wait_for 120 u_missed "$u"; then log "  missed reported by the boot broadcast of the space"
  else
    log "  nothing after 2 min of the space running (boot broadcast late or not sent): opening Sunrex in it"
    adb shell am start --user "$u" -W -n $P/$C.MainActivity >/dev/null 2>&1
    wait_for 30 u_missed "$u"
  fi
  log "  user $u log tail: $(u_evlog "$u" | tail -6 | tr '\n' '|')"
  check "user2: missed alarm reported once the space runs again (boot broadcast or app start)" u_missed "$u"
  # CORE-27: a locked space is not a force-close: logged as such, no force-closed flag/banner, the missed notice stays
  check "user2: locked space logged ('exit: space locked')" sh -c "adb shell cat /data/user_de/$u/$P/files/events.log | grep -q 'exit: space locked'"
  check "user2: no force-closed flag for a locked space" sh -c "! adb shell cat /data/user_de/$u/$P/files/events.log | grep -q 'ERASED'"
  adb shell am start --user "$u" -W -n $P/$C.MainActivity >/dev/null 2>&1; sleep 4
  check "user2: no force-closed banner on screen" no_text "force-closed Sunrex"
  shot "user2-after-lock"
  log "  missed notification in user $u: $(adb shell dumpsys notification --noredact 2>/dev/null | grep -A2 "pkg=$P" | grep -iE 'userId=$u|missed' | head -3 | tr -d '\r' | tr '\n' '|')"
  adb shell pm remove-user "$u" >/dev/null 2>&1
}

# CORE-34 / RELIABILITY 11, 36: standby buckets, background restriction and the exact-alarm app-op. setAlarmClock
# alarms are exempt from bucket and background limits, so each one must still ring, log the state at ring time, and
# (background restriction) show the "Restricted" banner until it is lifted.
restrict_ring() { # restrict_ring NAME HOUR: alarm at HOUR:00 set from adb (app in the background), clock to 20 s before, screen off
  hook ADD --ei hour "$2" --ei minute 0 --es label "$1"; home; set_clock "$(printf %02d $(($2 - 1)))59" 40; screen_off
}
restrict_rings() { # restrict_rings NAME HOUR: rings, sound, mission solved, quiet
  check "restrict $1: rings" wait_for 60 ringing
  check "restrict $1: sound playing" wait_for 10 sound_on
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1
  check "restrict $1: mission screen on top" wait_for 20 ring_screen_top
  check "restrict $1: mission solved" solve_rest
  check "restrict $1: quiet" wait_for 10 quiet
}
bucket() { adb shell am get-standby-bucket $P | tr -d '\r'; }
bucket_name() { case $1 in 5) echo exempted ;; 10) echo active ;; 20) echo "working set" ;; 30) echo frequent ;; 40) echo rare ;; 45) echo RESTRICTED ;; *) echo "$1" ;; esac; }
restricted_banner() { has_text 'battery mode. Alarms may not ring'; }
no_restricted_banner() { ! restricted_banner; }
scenario_restrict() {
  log "== CORE-34: restrict: standby bucket rare / restricted, background-restricted, exact-alarm app-op denied =="
  adb logcat -c; open_app; hook CLEAR; home
  # Buckets (API 28+; restricted API 30+). On 34/37 `am set-standby-bucket` rare/restricted leaves Sunrex at working set
  # or better (run 47450066681: "bucket set" red on both; Android holds exact-alarm apps at working set at least), so
  # the check is that guarantee, then the ring and the log line naming that state. API 28-30 (no emulator here) must
  # take the bucket as asked.
  local word want b
  for word in rare restricted; do
    want=40; [ $word = restricted ] && want=45
    [ "$API" -ge 28 ] || { log "  restrict: no standby buckets on API $API (Android 9+), bucket cases not run"; break; }
    [ $word = restricted ] && [ "$API" -lt 30 ] && break
    adb shell am set-standby-bucket $P $word
    b=$(bucket); log "  bucket after 'set-standby-bucket $word': $b"
    if [ "$API" -ge 31 ]; then
      check "restrict $word: Android keeps Sunrex at working set or better" [ "${b:-99}" -le 20 ]
    else
      check "restrict $word: bucket set" [ "$b" = $want ]
    fi
    local h=15; [ $word = restricted ] && h=16
    restrict_ring $word $h
    log "  bucket just before the ring: $(bucket)"
    restrict_rings $word $h
    if [ "$API" -ge 31 ]; then
      check "restrict $word: bucket logged at ring time" log_since_has "added #.* at $h:00" "standby bucket: \\(exempted\\|active\\|working set\\)"
    else
      check "restrict $word: bucket logged at ring time" log_since_has "added #.* at $h:00" "standby bucket: $(bucket_name $want)"
    fi
    hook CLEAR
  done
  # Background-restricted by the user (Settings > Battery > Restricted): API 28+ op RUN_ANY_IN_BACKGROUND, API 26 RUN_IN_BACKGROUND.
  local op=RUN_ANY_IN_BACKGROUND; [ "$API" -lt 28 ] && op=RUN_IN_BACKGROUND
  adb shell cmd appops set $P $op ignore
  restrict_ring bgrestricted 17
  restrict_rings bgrestricted 17
  if [ "$API" -ge 28 ]; then
    check "restrict bgrestricted: logged at ring time" log_since_has "added #.* at 17:00" "background restricted: true"
    front
    check "restrict bgrestricted: banner shown" wait_for 10 restricted_banner
    shot "restrict-banner"
  fi
  hook CLEAR
  adb shell cmd appops set $P $op allow
  if [ "$API" -ge 28 ]; then
    front
    check "restrict bgrestricted: banner gone once lifted" wait_for 10 no_restricted_banner
  fi
  # Row 11: exact alarms. Android 13+ grants USE_EXACT_ALARM at install (users can't revoke it): denying the
  # SCHEDULE_EXACT_ALARM op while armed must change nothing; new alarms still arm, and it rings.
  if [ "$API" -ge 33 ]; then
    hook ADD --ei hour 18 --ei minute 0 --es label exactop; home
    adb shell cmd appops set $P SCHEDULE_EXACT_ALARM deny
    check "restrict exactop: alarm still armed after the op is denied" wait_for 6 armed
    hook CLEAR; hook ADD --ei hour 18 --ei minute 0 --es label exactop; home
    check "restrict exactop: a new alarm arms with the op denied" wait_for 6 armed
    set_clock 1759 40; screen_off
    restrict_rings exactop 18
    adb shell cmd appops set $P SCHEDULE_EXACT_ALARM default
    hook CLEAR
  fi
  check "restrict: no crash" sh -c "! adb logcat -d | grep -E 'FATAL EXCEPTION|ANR in' | grep -q '$P'"
}

scenario_fuzz() { # CORE-36: garbage intents at the two exported components (from adb, as another app would): no crash, no alarm change
  log "== CORE-36: exported surface fuzz (RescheduleReceiver + launcher activity) =="
  open_app; hook CLEAR; home
  hook ADD --ei hour 11 --ei minute 0 --es label fuzz; sleep 1
  local pid0 n0 n1 sched0 big r=$P/$C.alarm.RescheduleReceiver a=$P/$C.MainActivity
  sched0=$(evlog | grep 'scheduled #' | tail -1 | tr -d '\r' | cut -d' ' -f3-) # "scheduled #N for <date time>" from the ADD
  pid0=$(adb shell pidof $P | tr -d '\r'); n0=$(evlog | wc -l); adb logcat -c
  big=$(head -c 30000 /dev/zero | tr '\0' 'x') # ~30 KB extra
  # Receiver: no action, garbage action, our own private RING/RESUME actions (must not ring), wrong-typed and huge extras.
  adb shell am broadcast -n $r >/dev/null
  adb shell am broadcast -n $r -a fuzz.GARBAGE --es id notanumber --ei at -1 >/dev/null
  adb shell am broadcast -n $r -a com.runes.sunrex.RING --el id 1 --el at 0 >/dev/null
  adb shell am broadcast -n $r -a com.runes.sunrex.RESUME --ez test true --el at 9223372036854775807 >/dev/null
  adb shell am broadcast -n $r -a fuzz.BIG --es label "$big" >/dev/null
  adb shell am broadcast -n $r -d 'content://fuzz/../../x' -t 'x/y' -c fuzz.CAT -f 0x10000000 >/dev/null
  adb shell am broadcast -a com.runes.sunrex.RING >/dev/null # implicit: must reach nothing of ours (receiver not exported)
  sleep 2; n1=$(evlog | wc -l)
  # Launcher activity: garbage action/data/extras, huge extra, odd flags; it reads no intent data.
  adb shell am start -n $a -a fuzz.GARBAGE -d 'sunrex://x?y=%00' --es alarm drop --ei id -5 >/dev/null
  adb shell am start -n $a --es big "$big" >/dev/null
  adb shell am start -n $a -a android.intent.action.VIEW -t image/png -f 0x00008000 >/dev/null # clear task
  adb shell am start -n $a -a android.intent.action.SEND --eu android.intent.extra.STREAM content://fuzz/x >/dev/null
  sleep 3; home
  check "fuzz: process never died" sh -c "[ \"\$(adb shell pidof $P | tr -d '\r')\" = '$pid0' ]"
  check "fuzz: no crash in logcat" sh -c "! adb logcat -d -b crash | grep -q 'Process: $P'"
  check "fuzz: no ANR" sh -c "! adb logcat -d | grep -q 'ANR in $P'"
  evlog | sed -n "$((n0 + 1)),${n1}p" > fuzz-receiver.txt; evlog | tail -n +"$((n1 + 1))" > fuzz-launcher.txt
  cp fuzz-receiver.txt fuzz-launcher.txt shots/ 2>/dev/null || true
  check "fuzz: 6 receiver intents logged as ignored" sh -c "[ \$(grep -c 'ignored unexpected broadcast' fuzz-receiver.txt) -eq 6 ]"
  check "fuzz: receiver: nothing else happened (no ring, no reschedule)" sh -c "! grep -v 'ignored unexpected broadcast' fuzz-receiver.txt | grep -q ."
  # Opening the app (any launcher intent) logs "app opened" and re-arms the list as it is: the same schedule line, nothing else.
  check "fuzz: launcher: only 'app opened' and the unchanged schedule ($sched0)" \
    sh -c "[ -n '$sched0' ] && ! cut -d' ' -f3- fuzz-launcher.txt | tr -d '\r' | grep -vxF -e 'app opened' -e '$sched0' | grep -q ."
  # CORE-36: the same from a second, unprivileged app (its own uid, no shell rights): alien Serializable extras that
  # Sunrex can't unparcel, spoofed system broadcasts, its non-exported ring service/activity/receiver.
  local other=${OTHER_APK:-otherapp.apk} fz n2 n3
  check "fuzz: second app installs" adb install -r "$other" && {
    n2=$(evlog | wc -l); adb logcat -c
    adb shell am start -n fuzz.otherapp/.Go >/dev/null; sleep 6 # no -W: API 26 jobs hung past 40 min here (47466036068, 47467548664)
    check "fuzz: second app: its launcher intent (alien extra) opened Sunrex" sh -c "adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -1 | grep -q '$C.MainActivity'"
    log "  RingService record after the second app: $(ring_record | head -4 | tr '\n' '|')"
    home
    fz=$(adb logcat -d -s SunrexFuzz:I | tr -d '\r'); echo "$fz" | grep SunrexFuzz | sed 's/^/    /'; echo "$fz" > fuzz-otherapp-log.txt
    evlog | tail -n +"$((n2 + 1))" > fuzz-otherapp.txt; cp fuzz-otherapp.txt fuzz-otherapp-log.txt shots/ 2>/dev/null || true
    check "fuzz: second app: 6 sent, 5 refused by Android, 0 errors" grep -q 'done sent=6 blocked=5 errors=0' fuzz-otherapp-log.txt
    for x in receiver-spoof-boot receiver-spoof-time receiver-spoof-replaced ring-service ring-activity; do
      check "fuzz: second app: $x refused" grep -q "blocked $x:" fuzz-otherapp-log.txt
    done
    check "fuzz: second app: process never died" sh -c "[ \"\$(adb shell pidof $P | tr -d '\r')\" = '$pid0' ]"
    check "fuzz: second app: no crash" sh -c "! adb logcat -d -b crash | grep -q 'Process: $P'"
    check "fuzz: second app: 4 receiver intents logged as ignored" sh -c "[ \$(grep -c 'ignored unexpected broadcast' fuzz-otherapp.txt) -eq 4 ]"
    check "fuzz: second app: only those, 'app opened' and the unchanged schedule ($sched0)" sh -c "[ -n '$sched0' ] && ! cut -d' ' -f3- fuzz-otherapp.txt | tr -d '\r' | grep -v 'ignored unexpected broadcast' | grep -vxF -e 'app opened' -e '$sched0' | grep -q ."
    n3=$(grep -c 'app opened' fuzz-otherapp.txt); log "  second app: launcher opened Sunrex $n3 time(s)"
    adb uninstall fuzz.otherapp >/dev/null
  }
  check "fuzz: not ringing" quiet
  # The alarm itself still rings on time, untouched.
  set_clock 1059 40; screen_off
  check "fuzz: the armed alarm still rings" wait_for 60 ringing
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1
  check "fuzz: mission screen on top" wait_for 20 ring_screen_top
  check "fuzz: mission solved" solve_rest
  check "fuzz: quiet after the mission" wait_for 10 quiet
  hook CLEAR
}

bk_transport() { adb shell bmgr list transports 2>/dev/null | tr -d '\r* ' | grep -im1 'localtransport'; }
bk_file() { # the local transport's full-backup file for Sunrex (system_server's /cache or /data/cache on old APIs, the
  # com.android.localtransport app's own data on newer ones): search /data and /cache for it
  adb shell "find /data /cache -xdev -type f -name $P 2>/dev/null" | tr -d '\r' | grep '/_full/' | head -1
}
bk_entries() { # bk_entries OUT: the file names inside Sunrex's full backup on the local transport (a tar stream)
  local f; f=$(bk_file); [ -n "$f" ] || { log "  no full-backup file for $P (_full/$P) under /data or /cache" >&2; return 1; }
  log "  full backup file: $f" >&2
  adb exec-out cat "$f" > "$1"
  python3 -c '
import re, sys, tarfile
p = sys.argv[1]
try:
    with tarfile.open(p, ignore_zeros=True) as t:
        names = t.getnames()
except Exception:
    names = sorted(set(m.decode() for m in re.findall(rb"apps/[A-Za-z0-9._]+/[^\x00]+", open(p, "rb").read())))
print("\n".join(names))' "$1"
}
bk_only_db() { # every entry is the manifest or the alarms database (nothing from prefs, files, user_de, no_backup)
  local n; n=$(bk_entries "$1") || return 1
  log "  backup ($1): $(echo "$n" | tr '\n' ' ')" >&2
  echo "$n" | grep -q "^apps/$P/db/sunrex.db$" && ! echo "$n" | grep -vxE "apps/$P/(_manifest|db/sunrex\.db(-journal)?)" | grep -q .
}
bk_now() { local o; o=$(adb shell bmgr backupnow $P 2>&1 | tr -d '\r'); log "  bmgr backupnow: $(echo "$o" | tail -2 | tr '\n' ' ')"; echo "$o" | grep -q 'Success'; }
scenario_backup() { # CORE-35, RELIABILITY 26: backup -> uninstall (new phone) -> install restores the alarms, armed without opening the app
  log "== CORE-35: backup / restore: only the alarms DB leaves the phone, restored alarms are armed at install =="
  adb logcat -c; open_app; hook CLEAR
  # bkweek at 23:30, after the 12:59 clock jump below: at 08:30 it was due today on a weekday whenever the restore ran
  # before 08:30 (an earlier scenario set the clock to 06:30), so the jump rang it as a catch-up first (correctly) and
  # bkone waited in line behind it: 3 sums more than this test solves (run 50081745464, Thursday Dec 17).
  hook ADD --ei hour 13 --ei minute 0 --es label bkone; hook ADD --ei hour 23 --ei minute 30 --ei days 31 --es label bkweek
  home
  adb shell bmgr enable true >/dev/null; adb shell bmgr activate true >/dev/null 2>&1 || true
  local tr; tr=$(bk_transport); log "  transports: $(adb shell bmgr list transports | tr -d '\r' | tr '\n' ' ')"
  check "backup: local transport available" [ -n "$tr" ] || return 0
  adb shell bmgr transport "$tr" >/dev/null
  adb shell settings put secure backup_auto_restore 1
  if [ "$API" -ge 31 ]; then # Android 12+: the device-transfer rules (D2D) are their own section; the local transport can act as D2D
    adb shell settings put secure backup_local_transport_parameters is_device_transfer=true; sleep 2
    check "backup D2D: bmgr backupnow" bk_now
    check "backup D2D: only the alarms database is transferred" bk_only_db bk-d2d.tar
    adb shell settings delete secure backup_local_transport_parameters >/dev/null; sleep 2
  fi
  check "backup: bmgr backupnow" bk_now
  check "backup: only the alarms database is backed up" bk_only_db bk-cloud.tar
  # A new phone: the app is gone (no prefs, no event log, no alarms), then installed; Android restores at install.
  adb uninstall $P >/dev/null
  check "backup: app gone (no scheduler state)" sh -c "[ -z \"\$(adb shell pm list packages $P | tr -d '\r')\" ]"
  check "backup: installs again (restore at install)" adb install "$APK"
  check "backup: restored alarms armed without opening the app" wait_for 60 sh -c "[ -n \"\$(adb shell cat /data/user_de/0/$P/shared_prefs/scheduler.xml 2>/dev/null | grep -oE 'name=\"at_[0-9]+\"')\" ]"
  check "backup: log says restored and re-armed" wait_for 10 evlog_has "restored from backup: alarms re-armed"
  check "backup: app never opened before the re-arm" sh -c "! adb shell cat /data/user_de/0/$P/files/events.log | grep -q 'app opened'"
  # Like a user who set the phone up: the grants the install wiped (run.sh's start does the same).
  [ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
  [ "$API" -ge 34 ] && adb shell appops set $P USE_FULL_SCREEN_INTENT allow
  adb shell appops set $P SYSTEM_ALERT_WINDOW allow
  set_clock 1259 40; screen_off
  check "backup: restored alarm rings" wait_for 60 ringing
  check "backup: sound playing" wait_for 10 sound_on
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1
  check "backup: mission screen on top" wait_for 20 ring_screen_top
  check "backup: mission solved" solve_rest || { log "  event log:"; adb shell cat /data/user_de/0/$P/files/events.log | tail -40 | tr -d '\r'; }
  check "backup: quiet" wait_for 10 quiet
  # solve_rest's look for a sum swipes down once the ring screen is gone: on 34/37 that pulled the shade over the app
  # (run 47465332387). Close it, then open the app.
  adb shell cmd statusbar collapse >/dev/null 2>&1 || adb shell service call statusbar 2 >/dev/null
  home; open_app
  check "backup: both alarms listed with their labels" sh -c "has_text() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml | grep -q \"\$1\"; }; has_text bkone && has_text bkweek"
  cp bk-*.tar shots/ 2>/dev/null || true
  check "backup: no crash" sh -c "! adb logcat -d -b crash | grep -q 'Process: $P'"
  hook CLEAR
}

# L2: the build published before the audit (38dd6f8) -> a snoozed ring, a pending "Still up?" check and an armed
# alarm made in its UI -> this build installed over it (app not opened) -> every one of them still rings. Then the
# same upgrade with the database one schema back (v2), the app killed again and again while it migrates.
OLD38=${OLD38_APK:-old38.apk}
db_path=/data/data/$P/databases/sunrex.db
db_version() { adb shell "cat $db_path" > db-now.db 2>/dev/null; python3 -c 'import sqlite3,sys; print(sqlite3.connect(sys.argv[1]).execute("PRAGMA user_version").fetchone()[0])' db-now.db; }
any_snooze_at() { adb shell cat /data/user_de/0/$P/shared_prefs/scheduler.xml 2>/dev/null | grep -oE 'name="at_-100000[0-9]+" value="[0-9]+"' | grep -oE '[0-9]{10,}' | head -1; }
clock_to() { # clock_to EPOCH_MS SECONDS_BEFORE
  adb shell "date -u $(python3 -c 'import sys,datetime as d; print(d.datetime.fromtimestamp(int(sys.argv[1]) / 1000 - int(sys.argv[2]), d.timezone.utc).strftime("%m%d%H%M%Y.%S"))' "$1" "$2")" >/dev/null; sleep 2
}
fresh_old() {
  adb uninstall $P >/dev/null 2>&1
  check "oldapk: 38dd6f8 APK installs" adb install "$OLD38" || return 1
  [ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
  [ "$API" -ge 34 ] && adb shell appops set $P USE_FULL_SCREEN_INTENT allow
  adb shell appops set $P SYSTEM_ALERT_WINDOW allow
  adb shell cmd statusbar collapse >/dev/null 2>&1 || adb shell service call statusbar 2 >/dev/null # run 48849060849: shade left open
  home; set_clock 0650; open_app
}
tap_scrolled() { # tap_scrolled TEXT: scroll the editor down until TEXT is on screen (the old build's snooze chips sit low)
  local n; for n in 0 1 2 3 4; do tap_text "$1" && return 0; swipe_up; done; return 1
}
db_is() { [ "$(db_version)" = "$1" ]; }
db_has_alarms() { adb shell "cat $db_path" > db-now.db 2>/dev/null; [ "$(python3 -c 'import sqlite3,sys; print(sqlite3.connect(sys.argv[1]).execute("select count(*) from alarms").fetchone()[0])' db-now.db)" -ge 1 ]; }
tap_snooze() { tap_scrolled "Snooze 10"; }
snooze_saved() { [ -n "$(any_snooze_at)" ]; }
to_ring_screen() { screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1; wait_for 20 ring_screen_top || open_app; }
scenario_oldapk() {
  log "== L2: upgrade from the pre-audit build (38dd6f8) with a snooze, a Still up? check and an alarm pending =="
  [ -f "$OLD38" ] || { check "oldapk: 38dd6f8 APK available" false; return; }
  fresh_old || return
  check "oldapk: editor opens (old build)" open_editor
  check "oldapk: one snooze chosen in the editor (old build)" tap_scrolled "1×"
  check "oldapk: 10-min snooze chosen in the editor (old build)" tap_scrolled "10 min"
  check "oldapk: 07:00 alarm with one 10-min snooze saved" save_alarm
  set_clock 0659 40; screen_off
  check "oldapk: alarm rings (old build)" wait_for 90 ringing
  to_ring_screen
  check "oldapk: snooze chosen (old build)" tap_snooze
  check "oldapk: snooze sum solved (old build)" solve 1
  check "oldapk: quiet while snoozed" wait_for 15 quiet
  check "oldapk: snooze saved (old build)" snooze_saved
  home; open_app
  check "oldapk: test alarm armed (old build)" tap_text "Test alarm in 1 minute"
  home; screen_off
  check "oldapk: test alarm rings (old build)" wait_for 100 ringing
  to_ring_screen
  check "oldapk: test mission solved (old build)" solve_rest
  check "oldapk: Still up? check pending (old build)" wait_for 20 pending_has WAKE_CHECK
  home; open_app
  check "oldapk: second editor opens (old build)" open_editor
  check "oldapk: second 07:00 alarm saved, for tomorrow (old build)" save_alarm
  home
  local snz; snz=$(any_snooze_at); log "  snooze due at ${snz:-none}"
  check "oldapk: this build installs over it" adb install -r "$APK"
  check "oldapk: Still up? check still pending after the upgrade (no app open)" wait_for 30 pending_has WAKE_CHECK
  check "oldapk: snooze still armed after the upgrade" wait_for 30 pending_has RING
  check "oldapk: snooze keeps its time" sh -c "[ '$(any_snooze_at)' = '$snz' ]"
  screen_off; clock_plus 200
  check "oldapk: Still up? shown after the upgrade" wait_for 40 has_text "Still up?"
  check "oldapk: confirmed awake" tap_text "I'm up"
  screen_off
  [ -n "$snz" ] && clock_to "$snz" 20
  check "oldapk: snooze rings after the upgrade" wait_for 90 ringing
  check "oldapk: snooze sound on" wait_for 10 sound_on
  to_ring_screen
  check "oldapk: snooze mission solved" solve_rest
  check "oldapk: quiet after the snooze" wait_for 10 quiet
  local tomorrow; tomorrow=$(adb shell date -d @$(( $(adb shell date +%s | tr -d '\r') + 86400 )) +%m%d 2>/dev/null | tr -d '\r')
  [ -n "$tomorrow" ] || tomorrow=$(python3 -c 'import datetime as d; print((d.date.today() + d.timedelta(1)).strftime("%m%d"))')
  home; screen_off
  adb shell "date ${tomorrow}0659$(adb shell date +%Y | tr -d '\r').40" >/dev/null; sleep 2
  check "oldapk: alarm made in the old build rings the next day" wait_for 90 ringing
  to_ring_screen
  check "oldapk: its mission solved" solve_rest
  check "oldapk: quiet after it" wait_for 10 quiet
  check "oldapk: nothing reported missed" sh -c "! adb shell cat /data/user_de/0/$P/files/events.log | grep -q 'MISSED'"
  check "oldapk: no crash" sh -c "! adb logcat -d -b crash | grep -q 'Process: $P'"

  log "== L2: upgrade with the database one schema back (v2), killed again and again while it migrates =="
  fresh_old || return
  check "oldapk-db: editor opens (old build)" open_editor
  check "oldapk-db: 07:00 alarm saved (old build)" save_alarm
  check "oldapk-db: old build armed it" wait_for 10 armed
  home; adb shell am kill $P; adb shell "pid=\$(pidof $P) && kill -9 \$pid"; sleep 2
  adb shell "cat $db_path" > db-v3.db
  check "oldapk-db: database rewritten as schema v2" python3 .github/e2e/db_v2.py db-v3.db db-v2.db app/schemas/com.runes.sunrex.data.DbV2/2.json
  adb push db-v2.db /data/local/tmp/sunrex-v2.db >/dev/null
  adb shell "cat /data/local/tmp/sunrex-v2.db > $db_path && rm -f $db_path-journal"
  check "oldapk-db: database is v2 on the phone" db_is 2
  ( for _ in $(seq 60); do adb shell "pid=\$(pidof $P) && kill -9 \$pid && echo k" 2>/dev/null; sleep 0.2; done ) > kills.txt &
  local killer=$!
  check "oldapk-db: this build installs over it" adb install -r "$APK"
  wait $killer; log "  process killed $(grep -c k kills.txt) time(s) while the upgrade re-armed and migrated"
  check "oldapk-db: alarm armed again after the upgrade (no app open)" wait_for 60 armed
  # Room migrates on the first database open. A kill can end the upgrade's start before it opens the database (the
  # alarm is armed from the snapshot), so the version is only logged here and required after the ring, which must
  # open it (run 48960732886, API 26).
  log "  database version right after the upgrade: $(db_version); files: $(adb shell ls /data/data/$P/databases/ | tr -d '\r' | tr '\n' ' ')"
  set_clock 0659 40; screen_off
  check "oldapk-db: alarm rings after the interrupted migration" wait_for 90 ringing
  to_ring_screen
  check "oldapk-db: mission solved" solve_rest
  check "oldapk-db: quiet" wait_for 10 quiet
  local want; want=$(grep -oE 'const val VERSION = [0-9]+' app/src/main/java/com/runes/sunrex/data/AppDatabase.kt | grep -oE '[0-9]+$')
  check "oldapk-db: database migrated to v$want (by the ring at the latest)" wait_for 20 db_is "$want"
  check "oldapk-db: alarm still in the database after the migration" db_has_alarms
  check "oldapk-db: no crash" sh -c "! adb logcat -d -b crash | grep -q 'Process: $P'"
  # Back to this build, clean, for the scenarios after this one.
  adb uninstall $P >/dev/null 2>&1; adb install "$APK" >/dev/null
  [ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
  [ "$API" -ge 34 ] && adb shell appops set $P USE_FULL_SCREEN_INTENT allow
  adb shell appops set $P SYSTEM_ALERT_WINDOW allow
  adb shell date -u "$(date -u +%m%d%H%M%Y.%S)" >/dev/null # real time again
}

# L6: an alarm armed while Do Not Disturb mutes alarms (total silence) is logged at arming, the existing banner and
# Settings check say so (read only: Sunrex asks for no DND access and changes nothing), and the alarm still rings.
dnd_warnings() { evlog | grep -c 'armed while Do Not Disturb blocks alarms'; }
scenario_dnd() {
  log "== L6: armed under Do Not Disturb total silence =="
  [ "$API" -ge 28 ] || { log "  dnd: API $API (Android 9+ only: priority-mode alarm policy)"; return 0; }
  open_app; hook CLEAR
  set_zen 2
  local w0; w0=$(dnd_warnings)
  set_clock 0930
  hook ADD --ei hour 9 --ei minute 40 --es label dndsilent
  check "dnd: arming under total silence logged" sh -c "[ \$(adb shell cat /data/user_de/0/$P/files/events.log | grep -c 'armed while Do Not Disturb blocks alarms') -gt $w0 ]"
  home; open_app
  check "dnd: banner on the alarm list" wait_for 10 has_text "Do Not Disturb is muting all alarms"
  set_clock 0939 40; screen_off
  check "dnd: alarm still rings (service, screen, mission) under total silence" wait_for 60 ringing
  to_ring_screen
  check "dnd: mission solved" solve_rest
  check "dnd: quiet" wait_for 10 quiet
  set_zen 0
  home; open_app
  check "dnd: banner gone once alarms are let through" wait_for 10 no_text "Do Not Disturb is muting all alarms"
  hook CLEAR
  adb shell date -u "$(date -u +%m%d%H%M%Y.%S)" >/dev/null
}

# L7: the mission must be solvable with a screen reader on (a ring a blind user can't stop is a reliability bug).
# reader.apk (test-only AccessibilityService, .github/e2e/reader) turns on explore-by-touch like TalkBack, logs what
# it would speak, and solves every sum by reading its spoken label and activating labelled keys (accessibility actions).
SRP=spry.sunrex.e2e.reader
sr_lines() { adb logcat -d -s SunrexReader:I | tr -d '\r'; }
sr() { # sr SOLVE|AUDIT: prints that command's result line
  local n; n=$(sr_lines | grep -c 'result:')
  adb shell am broadcast -n $SRP/.Cmd -a "sr.$1" >/dev/null
  for _ in 1 2 3 4 5; do sleep 1; [ "$(sr_lines | grep -c 'result:')" -gt "$n" ] && break; done
  sr_lines | grep 'result:' | tail -1
}
reader_off() { adb shell settings put secure enabled_accessibility_services '""' >/dev/null; adb shell settings put secure accessibility_enabled 0; }
scenario_a11y() {
  log "== L7: mission solved with a screen reader on (explore-by-touch, accessibility actions only) =="
  [ -f "${READER_APK:-reader.apk}" ] || { check "a11y: reader.apk available" false; return; }
  check "a11y: test screen reader installs" adb install -r "${READER_APK:-reader.apk}"
  open_app; hook CLEAR; set_clock 1015; hook ADD --ei hour 10 --ei minute 16 --es label a11yring; home
  adb logcat -c
  adb shell settings put secure enabled_accessibility_services $SRP/.Reader
  adb shell settings put secure accessibility_enabled 1
  touch_explore() { adb shell settings get secure touch_exploration_enabled | tr -d '\r' | grep -qx 1; }
  check "a11y: screen reader on, explore-by-touch on (as with TalkBack)" wait_for 20 touch_explore
  screen_off
  check "a11y: rings with the screen reader on" wait_for 120 ringing
  screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1; wait_for 20 ring_screen_top
  local r; r=$(sr AUDIT); log "  $r"
  check "a11y: every control on the ring screen is labelled" sh -c "echo '$r' | grep -qE 'audit: [1-9][0-9]* controls, 0 unlabelled'"
  local solved=0
  for _ in 1 2 3 4 5 6; do
    quiet && break
    r=$(sr SOLVE); log "  $r"
    [[ $r == *"solved one"* ]] && solved=$((solved + 1))
    sleep 2
  done
  log "  sums solved by accessibility actions: $solved"
  check "a11y: mission solved with accessibility actions only" wait_for 15 quiet
  check "a11y: sums read out as words (\"What is N plus/minus M?\")" sh -c "adb logcat -d -s SunrexReader:I | grep -qE 'sum read: What is [0-9]+ (plus|minus) [0-9]+'"
  check "a11y: the next sum is announced by itself (live region)" sh -c "adb logcat -d -s SunrexReader:I | grep -qE 'spoken: What is [0-9]+ (plus|minus)'"
  check "a11y: progress announced" sh -c "adb logcat -d -s SunrexReader:I | grep -qE 'spoken: .*[0-9]'"
  reader_off
  check "a11y: screen reader off again" wait_for 20 sh -c "! adb shell settings get secure touch_exploration_enabled | tr -d '\r' | grep -qx 1"
  adb uninstall $SRP >/dev/null 2>&1
  hook CLEAR
  adb shell date -u "$(date -u +%m%d%H%M%Y.%S)" >/dev/null
}

# UI review: a screenshot of every screen, at normal size, 200% font and a small 720p display. Never part of "all".
screens_walk() { # screens_walk PREFIX
  local x=$1
  open_app; hook CLEAR; sleep 1; shot "$x-01-home-empty"
  tap_desc "Add alarm"; sleep 2; shot "$x-02-editor"; swipe_up; shot "$x-03-editor-lower"
  adb shell input keyevent KEYCODE_BACK; sleep 1
  hook ADD --ei hour 6 --ei minute 30 --ei days 31 --es label Gym; hook ADD --ei hour 9 --ei minute 15 --ei days 96
  hook ADD --ei hour 22 --ei minute 0 --es label "Bins out"; sleep 1
  open_app; shot "$x-04-home-alarms"
  tap_desc "Settings"; sleep 2; shot "$x-05-settings"; tap_text "Can I ring"; sleep 2; shot "$x-06-checks"; swipe_up; shot "$x-07-checks-2"
  adb shell input keyevent KEYCODE_BACK; sleep 1; tap_text "Test alarm"; sleep 2; shot "$x-08-test"
  adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
  hook CLEAR; hook ADD --ei hour 7 --ei minute 0 --es label "Wake up"; set_clock 0659 45; screen_off
  if wait_for 60 ringing && wait_for 20 ring_screen_top; then
    sleep 2; shot "$x-09-ring"
    solve 1; shot "$x-10-ring-progress"
    tap_desc "1"; tap_desc "Submit"; sleep 1; shot "$x-11-ring-wrong"
    solve_rest; sleep 2; shot "$x-12-after-mission"
    screen_off; clock_plus 200
    wait_for 40 has_text "Still up?" && { shot "$x-13-still-up"; tap_text "I'm up"; }
  fi
  hook CLEAR; adb shell date -u "$(date -u +%m%d%H%M%Y.%S)" >/dev/null
}
screens_grant() {
  [ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
  [ "$API" -ge 34 ] && adb shell appops set $P USE_FULL_SCREEN_INTENT allow
  adb shell appops set $P SYSTEM_ALERT_WINDOW allow
}
screens_before() { # the published APK (main before this branch) has no test hooks: UI only
  local x=$1
  open_app; sleep 1; shot "$x-01-home-empty"
  open_editor; sleep 1; shot "$x-02-editor"; save_alarm; sleep 5; shot "$x-04-home-alarms"
  tap_desc "Settings"; sleep 2; shot "$x-05-settings"; swipe_up; shot "$x-06-settings-2"; swipe_up; shot "$x-07-settings-3"
  adb shell input keyevent KEYCODE_BACK; sleep 1
  set_clock 0659 45; screen_off
  if wait_for 60 ringing && wait_for 20 ring_screen_top; then
    sleep 2; shot "$x-09-ring"; solve 1; tap_desc "1"; tap_desc "Submit"; sleep 1; shot "$x-11-ring-wrong"; solve_rest
  fi
  adb shell date -u "$(date -u +%m%d%H%M%Y.%S)" >/dev/null
}
# Screenshots as text in the job log (artifact downloads are blocked in the cloud session that reviews them).
screens_print() {
  command -v convert >/dev/null || { log "no ImageMagick: shots only in the artifact"; return 0; }
  for f in shots/*.png; do
    convert "$f" -resize 400x -quality 72 /tmp/s.jpg 2>/dev/null || continue
    echo "SHOTB64 $(basename "$f" .png) $(base64 -w0 /tmp/s.jpg)"
  done
}
scenario_screens() {
  log "== UI review screenshots =="
  if [ -f "${OLD_APK:-}" ] && [ "$OLD_PKG" = "$P" ]; then
    adb uninstall $P >/dev/null; adb install "$OLD_APK" >/dev/null && screens_grant && {
      screens_before before
      adb shell wm size 720x1280; adb shell wm density 320; sleep 2; screens_before before-small; adb shell wm size reset; adb shell wm density reset
    }
    adb uninstall $P >/dev/null; adb install "$APK" >/dev/null; screens_grant
  fi
  adb shell pm clear $P >/dev/null 2>&1; [ "$API" -ge 33 ] && adb shell pm revoke $P android.permission.POST_NOTIFICATIONS
  adb shell am start -W -n $P/$C.MainActivity >/dev/null; sleep 4; shot "first-00-open"
  tap_desc "Add alarm"; sleep 2; tap_text "Save"; sleep 3; shot "first-01-after-save"; sleep 2; shot "first-02-after-save"
  adb shell input keyevent KEYCODE_BACK; sleep 1; shot "first-03-after-back"
  adb shell input keyevent KEYCODE_BACK; sleep 1
  screens_grant
  screens_walk n
  adb shell settings put system font_scale 2.0; sleep 2; screens_walk big; adb shell settings put system font_scale 1.0
  adb shell wm size 720x1280; adb shell wm density 320; sleep 2; screens_walk small; adb shell wm size reset; adb shell wm density reset
  check "screens captured" test -s shots/n-04-home-alarms.png
  screens_print
}
want() { [ "${SCENARIOS:-all}" = all ] || [[ " $SCENARIOS " == *" $1 "* ]]; }
want perms && scenario_perms
want tz && scenario_tz
want flow && scenario_flow
want overlay && scenario_overlay
want two && scenario_two_alarms
want doze && scenario_doze
want monkey && scenario_monkey
want screenoff && scenario_screenoff
want escape && scenario_escape
want fuzz && scenario_fuzz
want backup && scenario_backup
want oldapk && scenario_oldapk
want dnd && scenario_dnd
want a11y && scenario_a11y
adb shell date -u "$(date -u +%m%d%H%M%Y.%S)" >/dev/null # back to real time before the reboot run
want rearm && scenario_rearm
want queue && scenario_queue
want resume && scenario_resume
want reboot && scenario_reboot   # last: a stuck lock screen can't spoil the other runs
[[ " ${SCENARIOS:-} " == *" restrict "* ]] && scenario_restrict # CORE-34: ~8 min (> 5, so not in "all"): nightly + weekly
[[ " ${SCENARIOS:-} " == *" profilegen "* ]] && scenario_profilegen # never part of "all": L4 profile recording
[[ " ${SCENARIOS:-} " == *" perf "* ]] && scenario_perf         # never part of "all": L4 measurement (own emulator)
[[ " ${SCENARIOS:-} " == *" faults "* ]] && scenario_faults     # not yet in "all": CORE-33 (~12 min)
[[ " ${SCENARIOS:-} " == *" user2 "* ]] && scenario_user2       # never part of "all": CORE-21 probe
[[ " ${SCENARIOS:-} " == *" chaos "* ]] && scenario_chaos       # never part of "all": 30 min (CORE-19)
[[ " ${SCENARIOS:-} " == *" instr "* ]] && scenario_instr       # never part of "all": CORE-15 real-phone tests
[[ " ${SCENARIOS:-} " == *" memlimit "* ]] && scenario_memlimit # never part of "all": CORE-11 probe
[[ " ${SCENARIOS:-} " == *" longring "* ]] && scenario_longring # never part of "all": 60+ minutes
[[ " ${SCENARIOS:-} " == *" idle "* ]] && scenario_idle         # never part of "all": IDLE_MIN minutes (I4)
[[ " ${SCENARIOS:-} " == *" screens "* ]] && scenario_screens   # never part of "all": UI review shots
[[ " ${SCENARIOS:-} " == *" soak "* ]] && scenario_soak         # never part of "all": ~60 minutes (G2)
if want extras; then
# H23: accessibility audit (labels + 48dp targets) on the main screen, editor and mission; mission at 200% font.
log "== H23: accessibility =="
open_app; hook CLEAR; hook ADD --ei hour 9 --ei minute 0 --ei days 31 --es label a11y; sleep 1
note "a11y: main screen" a11y_audit "main screen"
tap_desc "Add alarm"; sleep 2
note "a11y: editor" a11y_audit "editor"
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell settings put system font_scale 2.0; sleep 2
hook CLEAR; hook ADD --ei hour 9 --ei minute 30 --es label big; set_clock 0929 45; screen_off
check "rings with 200% font" wait_for 60 ringing
check "mission screen on top (200% font)" wait_for 20 ring_screen_top
note "a11y: mission screen" a11y_audit "mission"
check "mission solvable at 200% font" solve_rest
check "quiet after mission (200% font)" wait_for 10 quiet
adb shell settings put system font_scale 1.0; hook CLEAR

# H24: right-to-left layout renders and works.
adb shell settings put global debug.force_rtl 1; adb shell am force-stop $P 2>/dev/null; sleep 1
adb shell am start -W -n $P/$C.MainActivity >/dev/null; wait_for 20 app_ready
check "RTL: main screen renders" list_up
shot "rtl-main"
check "RTL: editor opens" tap_desc "Add alarm"; sleep 2; shot "rtl-editor"
check "RTL: editor saves" save_alarm
adb shell settings put global debug.force_rtl 0; hook CLEAR

# Cold start (process killed in the background, not force-stopped) and "open app -> alarm saved".
hook CLEAR; starts=""
for _ in 1 2 3; do
  home; adb shell am kill $P; sleep 2
  starts="$starts $(adb shell am start -W -n $P/$C.MainActivity | grep -oE 'TotalTime: [0-9]+' | grep -oE '[0-9]+')"
done
log "cold start ms:$starts (median $(echo $starts | tr ' ' '\n' | sort -n | sed -n 2p))"
home; adb shell am kill $P; sleep 2
t0=$(adb shell date +%s%3N | tr -d '\r')
adb shell am start -n $P/$C.MainActivity >/dev/null; wait_for 20 app_ready; tap_desc "Add alarm"; wait_for 10 has_text "Save"; tap_text "Save"
wait_for 10 has_text "Rings in"; t1=$(adb shell date +%s%3N | tr -d '\r')
log "open app -> alarm saved: $((t1 - t0)) ms (includes uiautomator overhead of ~1-2 s per step)"
hook CLEAR

# Leak check: one heap dump + analysis after all scenarios (LeakCanary and StrictMode: debug e2e build only).
if [ "$VARIANT" = debug ]; then
open_app; adb logcat -c; hook DUMP_HEAP; sleep 60
LEAKS=$(adb logcat -d -s LeakCanary | grep -oE '[0-9]+ APPLICATION LEAKS' | head -1)
log "LeakCanary: ${LEAKS:-no analysis result}"
check "no app memory leaks" sh -c "echo '${LEAKS:-0 APPLICATION LEAKS}' | grep -q '^0 APPLICATION LEAKS'"
adb logcat -d -s LeakCanary | grep -A25 'APPLICATION LEAKS' | head -60
log "StrictMode violations from Sunrex code: $(adb logcat -d | grep -A12 'StrictMode policy violation' | grep -c 'at com.runes.sunrex')"
adb logcat -d | grep -A12 'StrictMode policy violation' | grep -B12 'at com.runes.sunrex' | grep -E 'violation|at com.runes' | sort | uniq -c | sort -rn | head -20
fi # debug
fi # extras
log "== done: $FAILS failed check(s) =="
adb logcat -d -b crash | head -40
evlog | tail -400 > shots/events.log
[ "$FAILS" -eq 0 ]
