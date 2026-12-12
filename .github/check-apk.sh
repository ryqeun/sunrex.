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
android.permission.SYSTEM_ALERT_WINDOW
spry.sunrex.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
fail=0
if echo "$perms" | grep -qx "android.permission.INTERNET"; then
  echo "::error::INTERNET permission found. Sunrex must never touch the network."; fail=1
fi
for p in $perms; do
  echo "$allowed" | grep -qx "$p" || { echo "::error::Unapproved permission: $p"; fail=1; }
done
# CORE-36: the adb test hooks (E2eHooks: add/clear alarms, inject crashes) exist only in the CI e2e builds, never in
# an APK a person installs: neither the receiver in the manifest nor its action strings in the code.
if "$AAPT2" dump xmltree --file AndroidManifest.xml "$APK" | grep -q 'E2eHooks'; then
  echo "::error::E2eHooks receiver found in the manifest of $APK"; fail=1
fi
if unzip -p "$APK" 'classes*.dex' | grep -aq 'com\.runes\.sunrex\.e2e\.'; then
  echo "::error::e2e hook actions found in the code of $APK"; fail=1
fi
# L5: the built-in sounds are the last fallback of every ring; resource shrinking (R8) must never drop one, and each
# must hold audio (a stripped or empty file rings silent).
res=$("$AAPT2" dump resources "$APK")
for r in sunrex_alarm sunrex_siren sunrex_chimes; do
  echo "$res" | grep -q "raw/$r" || { echo "::error::built-in sound raw/$r missing from $APK"; fail=1; continue; }
  f=$(echo "$res" | grep -A2 "raw/$r" | grep -oE '\(file\) [^ ]+' | head -1 | cut -d' ' -f2)
  size=$(unzip -l "$APK" "$f" 2>/dev/null | awk 'NR==4 {print $1}')
  [ "${size:-0}" -gt 10000 ] || { echo "::error::built-in sound raw/$r is ${size:-0} bytes in $APK"; fail=1; }
done
exit $fail
