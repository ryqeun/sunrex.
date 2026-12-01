set -x
P=com.runes.sunrex
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true
tap() { # $1 = attribute (text|content-desc), $2 = value
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  B=$(adb shell cat /sdcard/ui.xml | grep -o "$1=\"$2\"[^>]*bounds=\"[^\"]*\"" | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
  set -- $B; adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 ))
}
banner() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml | grep -o 'Your phone force-closed Sunrex' || echo "no banner"; }
adb shell am start -W -n $P/.MainActivity; sleep 6
echo "=== save a real 07:00 alarm ==="
tap content-desc "Add alarm"; sleep 2
tap text "Save"; sleep 2
adb shell dumpsys alarm | grep -c "com.runes.sunrex.RING"
echo "=== normal reopen (expect no banner) ==="
adb shell input keyevent HOME; sleep 2
adb shell am start -W -n $P/.MainActivity; sleep 4
banner
echo "=== force-stop then reopen (expect banner) ==="
adb shell am force-stop $P; sleep 2
adb shell dumpsys alarm | grep -c "com.runes.sunrex.RING"
adb shell am start -W -n $P/.MainActivity; sleep 6
banner
adb shell dumpsys alarm | grep -c "com.runes.sunrex.RING"
adb shell run-as $P cat files/events.log
adb logcat -d -b crash
