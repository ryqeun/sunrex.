P=com.runes.sunrex
echo "=== M: upgrade from current release (DB v1) ==="
gh release download latest -p sunrex-debug.apk -O old.apk -R "$GITHUB_REPOSITORY"
adb install old.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml; }
tapat() { # $1 attr, $2 value
  B=$(dump | grep -o "$1=\"$2\"[^>]*bounds=\"[^\"]*\"" | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
  [ -z "$B" ] && { echo "NOT FOUND: $2"; return 1; }
  set -- $B; adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 ))
}
typeans() { for d in $(echo "$1" | grep -o .); do tapat content-desc "$d"; done; tapat content-desc "Submit"; sleep 1; }
solve_one() {
  Q=$(dump | grep -o 'text="[0-9]* [+−] [0-9]* ="' | head -1 | sed 's/text="//; s/ ="//')
  [ -z "$Q" ] && { echo "NO PROBLEM ON SCREEN"; dump | grep -o 'text="[^"]*"' | head; return 1; }
  E=$(echo "$Q" | sed 's/−/-/'); A=$(( E )); echo "problem: $Q = $A"; typeans "$A"
}
adb shell am start -W -n $P/.MainActivity; sleep 6
tapat content-desc "Add alarm"; sleep 2; tapat text "Save"; sleep 2
dump | grep -o 'text="0\?7:00[^"]*"' | head -1
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n $P/.MainActivity; sleep 6
T=$(dump | grep -o 'text="0\?7:00[^"]*"' | head -1 | sed 's/text="//; s/"$//')
[ -n "$T" ] && echo "alarm survived upgrade ($T): OK" || echo "ALARM LOST OR CRASH"
dump | grep -q 'force-closed' && echo "FALSE FORCE-CLOSE BANNER AFTER UPDATE" || echo "no false banner: OK"
adb logcat -d -b crash | head -20
echo "=== sound picker: switch the 07:00 alarm to Siren ==="
tapat text "$T"; sleep 2; tapat text "Siren"; sleep 1; tapat text "Save"; sleep 2
tapat text "Test alarm in 1 minute"; sleep 2
adb shell input keyevent HOME; adb shell input keyevent 26
sleep 65
echo "=== A: ringing, top activity ==="
adb shell dumpsys activity activities | grep topResumedActivity | head -1
echo "--- wrong answer first ---"; typeans 1
dump | grep -o 'Wrong[^"]*' | head -1
solve_one; solve_one; solve_one
sleep 2
adb shell dumpsys activity services $P | grep -E "RingService" || echo "RingService stopped: OK"
adb shell input keyevent 26  # back to sleep, screen off
echo "=== B: ignore wake check, expect re-ring ==="
sleep 190
adb shell dumpsys activity activities | grep topResumedActivity | head -1
sleep 75
adb shell dumpsys activity services $P | grep -q RingService && echo "RE-RING ACTIVE: OK" || echo "NO RE-RING"
adb shell dumpsys activity activities | grep topResumedActivity | head -1
solve_one; solve_one; solve_one
sleep 2; adb shell input keyevent 26
echo "=== C: confirm the next wake check ==="
sleep 190
adb shell dumpsys activity activities | grep topResumedActivity | head -1
tapat text "I'm up, I swear"; sleep 2
sleep 65; adb shell dumpsys activity services $P | grep -q RingService && echo "RANG AGAIN AFTER CONFIRM: BAD" || echo "no re-ring after confirm: OK"
adb shell run-as $P cat files/events.log
adb logcat -d -b crash
