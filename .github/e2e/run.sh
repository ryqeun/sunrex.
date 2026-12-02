#!/bin/bash
# Emulator end-to-end tests. Usage: run.sh <apk>. Exits non-zero if any check fails.
cd "$(dirname "$0")/../.." || exit 1
source .github/e2e/lib.sh
APK=$1
API=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
adb root >/dev/null; sleep 3
adb install -r "$APK" >/dev/null || exit 1
[ "$API" -ge 33 ] && adb shell pm grant $P android.permission.POST_NOTIFICATIONS
log "API $API"

scenario_flow() {
  log "== A1: create alarm in the UI -> it fires -> sound -> mission -> Still up? =="
  open_app; hook CLEAR
  check "editor opens from +" tap_desc "Add alarm"; sleep 2
  check "save alarm" tap_text "Save"; sleep 1
  check "rings-in shown" wait_for 6 has_text "Rings in"
  set_clock 0659 40; screen_off
  check "rings at 07:00" wait_for 60 ringing
  check "alarm sound playing" wait_for 10 sound_on
  check "mission screen on top" wait_for 15 ring_screen_top
  shot "ringing"
  check "mission solved" solve 3
  check "quiet after mission" wait_for 10 quiet
  clock_plus 200; screen_off
  check "Still up? shown" wait_for 40 has_text "Still up?"
  shot "still-up"
  check "confirm awake" tap_text "I'm up"
  clock_plus 75
  check "no re-ring after confirming" quiet_for 10
  check "log: confirmed" evlog_has "user confirmed awake"
}

scenario_flow
log "== done: $FAILS failed check(s) =="
adb logcat -d -b crash | head -40
evlog | tail -60 > shots/events.log
[ "$FAILS" -eq 0 ]
