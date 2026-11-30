set -x
P=com.runes.sunrex
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -W -n $P/.MainActivity
sleep 6
adb shell uiautomator dump /sdcard/ui.xml >/dev/null
B=$(adb shell cat /sdcard/ui.xml | grep -o 'text="Test alarm in 1 minute"[^>]*bounds="[^"]*"' | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
set -- $B
adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 ))
sleep 2
adb shell dumpsys alarm | grep -A3 "$P" | head -20
adb shell input keyevent HOME
sleep 3
adb shell am kill $P
adb shell input keyevent 26
sleep 70
echo "=== RESULT ==="
echo "--- audio players ---"
adb shell dumpsys audio | grep -iE "usage=USAGE_ALARM|AudioPlaybackConfiguration.*sunrex|state:started" | head -10
adb shell dumpsys audio | grep -A1 -i "STREAM_ALARM:" | head -4
echo "--- top activity ---"
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | head -3
adb shell run-as com.runes.sunrex cat files/events.log
adb shell dumpsys activity services $P | grep -E "ServiceRecord|isForeground" || echo "NO SERVICE RUNNING"
adb shell pidof $P || echo "NO PROCESS"
adb logcat -d | grep -iE "sunrex|RingService|AlarmReceiver|ForegroundService|FATAL|AndroidRuntime" | grep -v "uiautomator" | tail -60
