#!/bin/bash
# Fails the build if the APK asks for INTERNET or any permission not on the approved list.
# The list is checked against the final merged manifest, so permissions added by libraries count too.
set -u
APK=$1
AAPT2=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)aapt2
perms=$("$AAPT2" dump permissions "$APK" | grep -o "name='[^']*'" | sed "s/name='//; s/'//" | sort -u)
echo "Permissions in $APK:"; echo "$perms" | sed 's/^/  /'
allowed="android.permission.SCHEDULE_EXACT_ALARM
android.permission.USE_EXACT_ALARM
android.permission.POST_NOTIFICATIONS
android.permission.USE_FULL_SCREEN_INTENT
android.permission.RECEIVE_BOOT_COMPLETED
android.permission.FOREGROUND_SERVICE
android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK
android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED
android.permission.VIBRATE
android.permission.WAKE_LOCK
android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
android.permission.SYSTEM_ALERT_WINDOW
com.runes.sunrex.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
fail=0
if echo "$perms" | grep -qx "android.permission.INTERNET"; then
  echo "::error::INTERNET permission found. Sunrex must never touch the network."; fail=1
fi
for p in $perms; do
  echo "$allowed" | grep -qx "$p" || { echo "::error::Unapproved permission: $p"; fail=1; }
done
exit $fail
