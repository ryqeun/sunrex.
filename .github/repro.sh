set -x
P=com.runes.sunrex
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  B=$(adb shell cat /sdcard/ui.xml | grep -o "text=\"$1\"[^>]*bounds=\"[^\"]*\"" | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
  set -- $B; adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 ))
}
adb shell am start -W -n $P/.MainActivity; sleep 6
tap "Test alarm in 1 minute"; sleep 2
adb shell am force-stop $P; sleep 3
adb shell am start -W -n $P/.MainActivity; sleep 5
adb shell input keyevent HOME
sleep 70
adb shell run-as $P cat files/events.log
adb logcat -d -b crash
