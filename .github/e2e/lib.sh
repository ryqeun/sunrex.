# shellcheck shell=bash
# Helpers for the emulator end-to-end tests. Sourced by run.sh.
P=spry.sunrex # applicationId; classes stay in com.runes.sunrex
C=com.runes.sunrex
FAILS=0
mkdir -p shots
log() { echo "[$(adb shell date +%H:%M:%S 2>/dev/null | tr -d '\r')] $*"; }
shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null || true; }
note() { # like check, but only logs: for known platform limits that aren't app bugs
  local name="$1"; shift
  if "$@"; then log "PASS $name"; else log "NOTE $name (known platform limit, not counted)"; shot "note-$(echo "$name" | tr -c 'a-zA-Z0-9' '_')"; return 1; fi
}
check() { # check "name" command args...
  local name="$1"; shift
  if "$@"; then log "PASS $name"; else log "FAIL $name"; FAILS=$((FAILS + 1)); shot "fail-$(echo "$name" | tr -c 'a-zA-Z0-9' '_')"; return 1; fi
}
ui() { # UI tree with XML apostrophes/ampersands decoded
  local out
  adb shell rm -f /sdcard/ui.xml # a failed dump must read as empty, not as the previous screen
  for _ in 1 2 3; do out=$(adb shell uiautomator dump /sdcard/ui.xml 2>&1) && [[ $out != *ERROR* ]] && break; sleep 1; done
  [[ $out == *ERROR* ]] && echo "  [ui] dump failed: ${out//$'\r'/}" >&2
  local x; x=$(adb shell cat /sdcard/ui.xml 2>/dev/null)
  # CORE-41: with /data nearly full (chaos "fill"), API 37 writes an empty ui.xml without an error (runs 47448820333,
  # 47448827994, 47448835336: mission on screen, every dump empty). Then stream the dump instead of writing a file.
  if [[ $x != *"<hierarchy"* ]]; then
    x=$(adb exec-out uiautomator dump /dev/tty 2>/dev/null | sed 's/UI hie[a-z]* dumped to: \/dev\/tty//')
    [[ $x == *"<hierarchy"* ]] && echo "  [ui] ui.xml empty (storage full?): read the dump from /dev/tty" >&2
  fi
  echo "$x" | sed "s/&apos;/'/g; s/&amp;/\&/g"
}
bounds() { ui | grep -o "$1=\"$2[^\"]*\"[^>]*bounds=\"[^\"]*\"" | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' '; }
tap() { local b; b=$(bounds "$1" "$2"); [ -z "$b" ] && { log "  not found: $2"; return 1; }; set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); }
tap_text() { tap text "$1"; }        # matches text that STARTS WITH $1
tap_desc() { tap content-desc "$1"; }
long_press() { local b; b=$(bounds text "$1"); [ -z "$b" ] && return 1; set -- $b; local x=$((($1 + $3) / 2)) y=$((($2 + $4) / 2)); adb shell input swipe $x $y $x $y 1200; }
tap_settled() { # tap text $1 only once two dumps a second apart give it the same place (a window still opening or
  # laying out moves it: a tap at the old place is lost)
  local a b t=10
  a=$(bounds text "$1")
  while [ "$t" -gt 0 ]; do sleep 1; b=$(bounds text "$1"); [ -n "$b" ] && [ "$a" = "$b" ] && break; a=$b; t=$((t - 1)); done
  tap text "$1"
}
# Also notes the short "Rings in" message if it is in the same dump: it lasts ~4 s, and a slow close can use that
# up before a separate check dumps the screen (flow, API 34, standby-off run 48751508565).
editor_closed() { local u; u=$(ui); grep -q 'Rings in' <<< "$u" && SAW_RINGS_IN=1; ! grep -q 'text="Save"' <<< "$u"; }
rings_in_seen() { [ -n "${SAW_RINGS_IN:-}" ] || has_text "Rings in"; }
# Save in the alarm editor, and the editor must really close (a lost tap used to pass "saved" with the editor still
# open: run 47440259366, API 34 upgrade test, then "armed" failed). On failure, log what had the focus.
# The first tap on a just-booted emulator is sometimes lost (flow; upgrade on API 34, run 48758228043): tap again.
# The setup flow can also come up after the list was already shown, so after open_app's own check (upgrade from the
# published APK on API 34, run 48761996244): skip it like a user would.
open_editor() {
  for _ in 1 2 3; do
    has_text "Skip setup" && { tap_text "Skip setup"; sleep 2; }
    tap_desc "Add alarm"; wait_for 6 has_text "Save" && return 0
  done
  return 1
}
save_alarm() {
  tap_settled "Save" && wait_for 6 editor_closed && return 0
  log "  editor still open after Save: $(adb shell dumpsys window | grep -m1 mCurrentFocus | tr -d '\r')"; return 1
}
has_text() { ui | grep -q "$1"; }
no_text() { ! has_text "$1"; }
# The alarm list is on screen and not empty. A bare no_text passed with the launcher in front (run 50116591071).
# The gear is on the alarm list and nowhere else. (The test button sits under the last alarm since 2026-12-23: a long list hides it.)
list_up() { ui | grep -q 'content-desc="Settings"'; }
list_has_alarm() { local u; u=$(ui); grep -q 'content-desc="Settings"' <<<"$u" && ! grep -q "Bold of you" <<<"$u"; }
wait_for() { local t=$1; shift; while [ "$t" -gt 0 ]; do "$@" && return 0; sleep 2; t=$((t - 2)); done; return 1; }
# Ringing = RingService is *started* (its record says started=true, or startRequested=true in a full dump). Android also keeps a record for a service
# another app only tried to start (refused: not exported), so the name alone is not enough: CORE-36's second app made
# the old grep read "ringing" with nothing ringing, and "the armed alarm still rings" passed 17 s early (run 47466036068).
ring_record() { adb shell dumpsys activity services $P | tr -d '\r' | awk '/\* ServiceRecord/ {f = /RingService/} f'; }
ringing() { ring_record | grep -qE 'startRequested=true| started=true'; } # full dump / short dump (no -a)
quiet() { ! ringing; }
quiet_for() { local t=$1; while [ "$t" -gt 0 ]; do ringing && return 1; sleep 2; t=$((t - 2)); done; return 0; }
sound_on() { adb shell dumpsys audio | grep 'state:started' | grep -qE 'USAGE_ALARM|usage=4 '; }
ring_diag() { # why the ring screen isn't on top: activity, power, notification and launch-block lines
  log "  diag: $(adb shell dumpsys power | grep -m1 -oE 'mWakefulness=[A-Za-z]+' | tr -d '\r'), $(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | tr -d '\r')"
  adb shell dumpsys activity activities | grep -E 'RingActivity' | head -5
  adb logcat -d | grep -iE 'Background activity (launch|start)|BAL_|FullScreenIntent|full.screen|turnScreenOn|handleTurnScreenOn|Abort background' | grep -iE 'sunrex|ring|BAL|screen' | tail -25
}
list_top() { adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -1 | grep -q 'MainActivity'; } # A3
ring_screen_top() { adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -1 | grep -q 'RingActivity'; }
hook() { local a=$1; shift; adb shell am broadcast -n $P/$C.E2eHooks -a com.runes.sunrex.e2e.$a "$@" >/dev/null; sleep 2; }
# Armed = a RING alarm in dumpsys alarm's PENDING lists only (DAY 1 (c)): the whole dump also keeps delivered RING
# alarms in its stats/history, so the old grep read "armed" after a force-stop had erased them. A dump with no
# pending list at all fails both armed and not_armed (an unknown layout must never pass either way).
pending_ring() { local d; d=$(adb shell dumpsys alarm | python3 .github/e2e/pending_alarms.py) || { log "  no pending list in dumpsys alarm"; return 2; }; grep -q 'com.runes.sunrex.RING' <<< "$d"; }
armed() { pending_ring; }
not_armed() { pending_ring; [ $? = 1 ]; }
# run-as needs a debuggable APK; the release APK is read as root (emulators allow adb root).
evlog() { adb shell "run-as $P cat /data/user_de/0/$P/files/events.log 2>/dev/null || cat /data/user_de/0/$P/files/events.log 2>/dev/null"; }
evlog_has() { evlog | grep -q "$1"; }
screen_off() { adb shell input keyevent KEYCODE_SLEEP; sleep 1; }
screen_on() { adb shell input keyevent KEYCODE_WAKEUP; sleep 1; }
home() { adb shell input keyevent KEYCODE_HOME; sleep 1; }
# Slow CI emulators sometimes show "System UI / Pixel Launcher isn't responding" over everything (not our app):
# the UI dump can't see that window, so look at window focus and dismiss it (Back = "Wait").
sys_dialog() {
  local f; f=$(adb shell dumpsys window | grep -m1 -E 'mCurrentFocus' | tr -d '\r')
  echo "$f" | grep -qiE 'Not Responding|Application Error' || return 1
  log "  system dialog dismissed: $f"; adb shell input keyevent KEYCODE_BACK; sleep 2
}
app_ready() { sys_dialog; ui | grep -qE 'Skip setup|content-desc="Settings"'; }
open_app() {
  adb shell am start -W -n $P/$C.MainActivity >/dev/null
  if ! wait_for 20 app_ready; then
    # PR #18 run 50116591071 (API 34): three starts in a row left the launcher in front, so every check after them
    # read the launcher. Wake, unlock and start once more; whatever that shows, the checks that follow judge it.
    log "  app not ready after 20 s: $(adb shell dumpsys window | grep -m1 mCurrentFocus | tr -d '\r'); starting it again"
    screen_on; adb shell wm dismiss-keyguard >/dev/null 2>&1
    adb shell am start -W -n $P/$C.MainActivity >/dev/null
    wait_for 20 app_ready || log "  app still not ready: $(adb shell dumpsys window | grep -m1 mCurrentFocus | tr -d '\r')"
  fi
  has_text "Skip setup" && { tap_text "Skip setup"; sleep 2; }
  return 0
}
set_clock() { # set_clock HHMM [SS] (today); root needed
  adb shell "date $(adb shell date +%m%d | tr -d '\r')$1$(adb shell date +%Y | tr -d '\r').${2:-00}" >/dev/null; sleep 2
}
clock_plus() { # clock_plus SECONDS (set in UTC: API 26's date has no @N, and its local-time fallback jumped by the
  # zone offset outside UTC, e.g. 5:45 back in Kathmandu; found when tz first ran on API 26 in the sharded e2e)
  local now; now=$(adb shell date +%s | tr -d '\r')
  adb shell "date -u $(python3 -c 'import sys,datetime as d; print(d.datetime.fromtimestamp(int(sys.argv[1]), d.timezone.utc).strftime("%m%d%H%M%Y.%S"))' $((now + $1)))" >/dev/null; sleep 2
}
swipe_up() { # scroll content up by ~60% (or back down with -1), in the current orientation (CORE-19: landscape mission)
  local w h a=8 b=2; read -r w h < <(adb shell dumpsys window displays | grep -m1 -oE 'cur=[0-9]+x[0-9]+' | grep -oE '[0-9]+x[0-9]+' | tr x ' ')
  [ "${1:-}" = -1 ] && { a=2; b=8; }
  adb shell input swipe $((${w:-1080} / 2)) $((${h:-2000} * a / 10)) $((${w:-1080} / 2)) $((${h:-2000} * b / 10)) 300; sleep 1
}
submit_visible() { # the Submit key's bottom edge is on the screen
  local b h; b=$(bounds content-desc Submit); [ -z "$b" ] && return 1; set -- $b
  h=$(adb shell dumpsys window displays | grep -m1 -oE 'cur=[0-9]+x[0-9]+' | cut -dx -f2)
  [ "$4" -le "${h:-2000}" ]
}
answer_is() { # the mission's answer field reads $1 (landscape: it may be scrolled above the keypad)
  ui | grep -q "content-desc=\"Your answer: $1\"" && return 0
  swipe_up -1; local r=1; ui | grep -q "content-desc=\"Your answer: $1\"" && r=0; swipe_up; return $r
}
type_answer() { # CORE-28: type, then verify; a tap during a landscape scroll can hit the wrong key (chaos seed 1796392820)
  local a=$1 try d
  for try in 1 2 3; do
    for d in $(echo "$a" | grep -o .); do tap_desc "$d" || return 1; done
    answer_is "$a" && return 0
    log "  typed answer isn't $a (try $try): clearing and typing again"
    submit_visible || swipe_up
    for _ in 1 2 3 4 5; do tap_desc "Delete" >/dev/null || break; done
  done
  return 1
}
solve_diag() { # CORE-28: what the solver saw when it found no sum (screenshots can't always be fetched)
  log "    rotation $(adb shell settings get system user_rotation | tr -d '\r'), display $(adb shell dumpsys window displays | grep -m1 -oE 'cur=[0-9]+x[0-9]+'), $(ring_screen_top && echo 'ring screen on top' || echo 'ring screen NOT on top')"
  log "    texts: $(ui | grep -oE '(text|content-desc)="[^"]+"' | head -25 | tr '\n' ' ')"
  shot "no-sum-$(date +%s)"
}
solve() { # solve N sums on the mission keypad
  local n=$1 q a d
  for _ in $(seq "$n"); do
    q=$(ui | grep -o 'text="[0-9]* [+−] [0-9]* ="' | head -1 | sed 's/text="//; s/ ="//')
    [ -z "$q" ] && { swipe_up -1; q=$(ui | grep -o 'text="[0-9]* [+−] [0-9]* ="' | head -1 | sed 's/text="//; s/ ="//'); } # landscape: sum scrolled off the top
    [ -z "$q" ] && { log "  no sum on screen"; solve_diag; return 1; }
    a=$(($(echo "$q" | sed 's/−/-/')))
    submit_visible || swipe_up # landscape: the keypad is below the fold; scroll it into view before typing
    type_answer "$a" || return 1
    tap_desc "Submit" || { swipe_up; tap_desc "Submit"; } || return 1
    sleep 1
  done
}
has_sum() { ui | grep -q 'text="[0-9]* [+−] [0-9]* ="' || { swipe_up -1; ui | grep -q 'text="[0-9]* [+−] [0-9]* ="'; }; }
solve_rest() { # solve whatever is left (progress may or may not have been restored); a dump can come back empty
  for _ in 1 2 3 4; do # right after the screen is recreated, so keep going while the alarm still rings
    if wait_for 8 has_sum; then solve 1 || return 1; else quiet && return 0; fi
  done
  wait_for 10 quiet || { log "  still ringing after 4 sums"; solve_diag; return 1; }
}
a11y_audit() { # a11y_audit NAME: every clickable control needs a label and a >=48dp touch target
  local dens min bad
  dens=$(adb shell wm density | grep -oE '[0-9]+' | tail -1); min=$((48 * dens / 160 - 2))
  bad=$(ui | python3 -c '
import re, sys
xml, mn = sys.stdin.read(), int(sys.argv[1])
for m in re.finditer(r"<node [^>]*>", xml):
    n = m.group(0)
    if "clickable=\"true\"" not in n: continue
    text = re.search(r" text=\"([^\"]*)\"", n).group(1)
    desc = re.search(r"content-desc=\"([^\"]*)\"", n).group(1)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", re.search(r"bounds=\"([^\"]*)\"", n).group(1)))
    label = text or desc
    if not label and "class=\"android.view.View\"" in n and (x2 - x1) > 900: continue  # full-width containers
    problems = ([] if label else ["no label"]) + ([f"{x2-x1}x{y2-y1}px"] if min(x2 - x1, y2 - y1) < mn else [])
    sep = chr(44) + chr(32)
    if problems: print("  " + (label or n[:80]) + ": " + sep.join(problems))
' "$min")
  [ -n "$bad" ] && { log "  a11y issues on $1:"; echo "$bad"; }
  [ -z "$bad" ]
}
latency_ok() { # latency_ok "sound started|ring screen shown" MAX_MS: this ring's line (after the newest "ringing #") is within budget
  # CORE-22b: waits up to 15 s for it. Unsplit runs passed on an older ring's line when the check came first (sharded
  # run 47393604268: overlay first on a fresh emulator, checked in the same second the ring started).
  local ms t=15
  while [ $t -gt 0 ]; do
    ms=$(evlog | awk -v k="latency: ($1)" '/ ringing #/ {m = ""} $0 ~ k {m = $0} END {print m}' | grep -oE '[-0-9]+ms' | tr -d 'ms')
    [ -n "$ms" ] && break; sleep 1; t=$((t - 1))
  done
  log "  latency $1: ${ms:-none} ms (budget $2)"; [ -n "$ms" ] && [ "$ms" -le "$2" ]
}
