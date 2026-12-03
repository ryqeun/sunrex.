#!/bin/bash
# Google Play readiness checks on the release APK (C6). Usage: play-check.sh <apk>
set -u
APK=$1
BT=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)
fail=0
err() { echo "::error::$*"; fail=1; }

# 1. Target SDK: Play requires new apps and updates to target API 36 (from Aug 31, 2026).
target=$("$BT"aapt2 dump badging "$APK" | grep -oE "targetSdkVersion:'[0-9]+'" | grep -oE '[0-9]+')
echo "targetSdkVersion $target"
[ "${target:-0}" -ge 36 ] || err "targetSdkVersion $target is below Play's minimum (36)"

# 2. 16 KB pages: every native library must be 16 KB aligned in the zip and in its ELF LOAD segments.
libs=$(unzip -Z1 "$APK" | grep '\.so$' || true)
if [ -z "$libs" ]; then
  echo "16 KB page size: no native libraries (nothing to align)"
else
  "$BT"zipalign -c -P 16 -v 4 "$APK" >/dev/null || err "native libraries are not 16 KB zip-aligned"
  tmp=$(mktemp -d); unzip -q "$APK" 'lib/*' -d "$tmp"
  python3 - "$tmp" <<'PY' || fail=1
import struct, sys, pathlib
bad = []
for so in pathlib.Path(sys.argv[1]).rglob("*.so"):
    b = so.read_bytes()
    if b[:4] != b"\x7fELF": continue
    is64 = b[4] == 2
    phoff, phentsize, phnum = (struct.unpack_from("<QHH", b, 0x20)[0], *struct.unpack_from("<HH", b, 0x36)) if is64 else \
        (struct.unpack_from("<I", b, 0x1C)[0], *struct.unpack_from("<HH", b, 0x2A))
    for i in range(phnum):
        o = phoff + i * phentsize
        ptype = struct.unpack_from("<I", b, o)[0]
        align = struct.unpack_from("<Q", b, o + 48)[0] if is64 else struct.unpack_from("<I", b, o + 28)[0]
        if ptype == 1 and align < 16384: bad.append(f"{so.name}: LOAD align {align}")
for x in bad: print(f"::error::not 16 KB aligned: {x}")
sys.exit(1 if bad else 0)
PY
  echo "16 KB page size: checked $(echo "$libs" | wc -l) native libraries: $(echo $libs)"
fi

# 3. Every foreground-service type and special permission must have its Play declaration text in docs/PLAY_POLICY.md.
manifest=$("$BT"aapt2 dump xmltree "$APK" --file AndroidManifest.xml)
types=$(echo "$manifest" | grep -oE 'foregroundServiceType\(0x[0-9a-f]+\)=[0-9a-zx]+' | sed 's/.*=//' | sort -u)
echo "foreground service type values: $(echo $types)"
for t in $types; do # a service may combine types (bit flags): check each bit
  rest=$((t))
  for bit in 2 1024; do
    [ $((rest & bit)) -ne 0 ] || continue
    rest=$((rest & ~bit))
    case $bit in 2) name=mediaPlayback ;; 1024) name=systemExempted ;; esac
    grep -q "\`$name\`" docs/PLAY_POLICY.md || err "foreground service type $name has no declaration text in docs/PLAY_POLICY.md"
  done
  [ $rest -eq 0 ] || err "foreground service type unknown($rest) in $t has no declaration text in docs/PLAY_POLICY.md"
done
for p in USE_EXACT_ALARM USE_FULL_SCREEN_INTENT SYSTEM_ALERT_WINDOW REQUEST_IGNORE_BATTERY_OPTIMIZATIONS; do
  if "$BT"aapt2 dump permissions "$APK" | grep -q "android.permission.$p'"; then
    grep -q "\`$p\`" docs/PLAY_POLICY.md || err "$p is requested but has no declaration text in docs/PLAY_POLICY.md"
  fi
done
[ $fail -eq 0 ] && echo "Play readiness checks passed"
exit $fail
