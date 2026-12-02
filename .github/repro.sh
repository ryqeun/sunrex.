P=com.runes.sunrex
adb root >/dev/null; sleep 3
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml; }
bounds() { dump | grep -o "$1=\"$2\"[^>]*bounds=\"[^\"]*\"" | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' '; }
tapat() { B=$(bounds "$1" "$2"); [ -z "$B" ] && { echo "NOT FOUND: $2"; return 1; }; set -- $B; adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); }
longpress() { B=$(bounds "$1" "$2"); [ -z "$B" ] && { echo "NOT FOUND: $2"; return 1; }; set -- $B; X=$(( ($1+$3)/2 )); Y=$(( ($2+$4)/2 )); adb shell input swipe $X $Y $X $Y 1200; }
typeans() { for d in $(echo "$1" | grep -o .); do tapat content-desc "$d"; done; tapat content-desc "Submit"; sleep 1; }
solve_one() {
  Q=$(dump | grep -o 'text="[0-9]* [+−] [0-9]* ="' | head -1 | sed 's/text="//; s/ ="//')
  [ -z "$Q" ] && { echo "NO PROBLEM ON SCREEN"; return 1; }
  A=$(( $(echo "$Q" | sed 's/−/-/') )); echo "problem: $Q = $A"; typeans "$A"
}
has() { dump | grep -q "$1" && echo "$2: OK" || echo "$2: MISSING"; }
top() { adb shell dumpsys activity activities | grep topResumedActivity | head -1; }

echo "=== first run ==="
adb shell am start -W -n $P/.MainActivity; sleep 6
has 'Setup 1/' "first-run shown"
tapat text "Skip setup"; sleep 2
has 'Test alarm in 1 minute' "main screen after skip"

echo "=== daily 07:00 alarm with 1 snooze ==="
tapat content-desc "Add alarm"; sleep 2
for d in M T W F S; do :; done
# tap all seven day circles (letters repeat, so tap by position along the row)
B=$(bounds text "W"); set -- $B; Y=$(( ($2+$4)/2 )); W=$(( $3-$1 ))
adb shell uiautomator dump /sdcard/ui.xml >/dev/null
for x in $(adb shell cat /sdcard/ui.xml | grep -o 'text="[MTWFS]"[^>]*bounds="[^"]*"' | grep -o 'bounds="\[[0-9]*' | grep -o '[0-9]*$'); do adb shell input tap $(( x + W/2 )) $Y; done
sleep 1; has 'Every day' "every day selected"
adb shell input swipe 160 520 160 100 400; sleep 1
tapat text "1×"; sleep 1
has 'Each snooze costs one sum' "snooze on"
tapat text "Save"; sleep 2
has 'Rings in' "rings-in snackbar"

echo "=== skip next ring + undo ==="
T=$(dump | grep -o 'text="0\?7:00[^"]*"' | head -1 | sed 's/text="//; s/"$//')
longpress text "$T"; sleep 1
tapat text "Skip next ring"; sleep 2
has 'Skipping ' "card shows Skipping"
longpress text "$T"; sleep 1
tapat text "$(dump | grep -o "text=\"Don't skip [^\"]*\"" | head -1 | sed 's/text="//; s/"$//')"; sleep 2
dump | grep -q 'Skipping ' && echo "UNSKIP FAILED" || echo "unskip: OK"

echo "=== low volume, jump clock to 06:59:45 ==="
adb shell cmd media_session volume --stream 4 --set 1 >/dev/null 2>&1 || adb shell media volume --stream 4 --set 1
adb shell input keyevent HOME
adb shell date "$(adb shell date +%m%d)0659$(adb shell date +%Y).45" >/dev/null
sleep 3; adb shell input keyevent 26
sleep 35
top
echo "--- watchdog: press HOME while ringing ---"
adb shell input keyevent HOME; sleep 14
top
adb shell dumpsys notification | grep -c "Mission's not done" | sed 's/^/come-back notifications: /'
adb shell am start -W -n $P/.ui.RingActivity >/dev/null 2>&1; sleep 2
echo "--- snooze ---"
has 'last one' "last snooze labelled"
tapat text "$(dump | grep -o 'text="Snooze [^"]*"' | head -1 | sed 's/text="//; s/"$//')"; sleep 1
solve_one; sleep 2
adb shell dumpsys activity services $P | grep -q RingService && echo "STILL RINGING AFTER SNOOZE" || echo "snoozed, quiet: OK"
echo "=== snooze ring: jump clock forward 5 min ==="
adb shell input keyevent 26
adb shell date "$(adb shell date +%m%d%H)$(printf %02d $(( $(adb shell date +%M | sed 's/^0//') + 5 )))$(adb shell date +%Y).$(adb shell date +%S)" >/dev/null
sleep 30
top
has 'No snoozes left' "no snoozes left shown"
solve_one; solve_one; solve_one; sleep 2
adb shell dumpsys activity services $P | grep -q RingService && echo "STILL RINGING" || echo "stopped after mission: OK"

echo "=== missed alarm: test alarm, force-stop, wait ==="
adb shell am start -W -n $P/.MainActivity; sleep 4
tapat text "Test alarm in 1 minute"; sleep 2
adb shell am force-stop $P
sleep 190
adb shell am start -W -n $P/.MainActivity; sleep 6
adb shell dumpsys notification | grep -o "You missed your [^,]*alarm" | head -1 || true
adb shell run-as $P cat files/events.log | tail -45
adb logcat -d -b crash
