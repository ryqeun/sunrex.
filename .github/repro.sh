#!/bin/bash
# CORE-40: is the release APK reproducible? Builds it twice from clean clones of HEAD at different paths, in
# different time zones, minutes apart, with no build cache, then compares byte for byte (APK and R8 mapping).
# On a difference it lists the zip entries whose CRC differs and fails.
#   bash .github/repro.sh [outdir]        (CI: safety.yml "repro"; local: REPRO_GRADLE_ARGS for the mirror/SDK init scripts)
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
out=${1:-$root/repro-out}
mkdir -p "$out"
read -r -a extra <<< "${REPRO_GRADLE_ARGS:-}"
paths=("$(mktemp -d)/a" "$(mktemp -d)/second-build/with/a/longer/path")
zones=(UTC Pacific/Kiritimati)
for n in 0 1; do
  src=${paths[$n]}
  mkdir -p "$(dirname "$src")"
  git clone -q --no-hardlinks "$root" "$src"
  [ -f "$root/local.properties" ] && cp "$root/local.properties" "$src/"
  echo "build $((n + 1)): $src (TZ=${zones[$n]}, $(date -u +%H:%M:%S))"
  (cd "$src" && TZ=${zones[$n]} ./gradlew -q --no-build-cache --no-configuration-cache "${extra[@]}" assembleRelease)
  cp "$src/app/build/outputs/apk/release/app-release.apk" "$out/build$((n + 1)).apk"
  cp "$src/app/build/outputs/mapping/release/mapping.txt" "$out/mapping$((n + 1)).txt"
  (cd "$src" && ./gradlew -q --stop >/dev/null 2>&1 || true)
done
cd "$out"
sha256sum build1.apk build2.apk mapping1.txt mapping2.txt
fail=0
if ! cmp -s mapping1.txt mapping2.txt; then
  echo "::error::R8 mapping.txt differs between the two builds"; diff mapping1.txt mapping2.txt | head -20; fail=1
fi
if ! cmp -s build1.apk build2.apk; then
  echo "::error::release APK differs between the two builds; entries with a different CRC or size:"
  # unzip -v columns: Length Method Size Cmpr Date Time CRC-32 Name
  diff <(unzip -v build1.apk | awk 'NF==8 {print $7, $1, $8}' | sort -k3) \
       <(unzip -v build2.apk | awk 'NF==8 {print $7, $1, $8}' | sort -k3) | head -40 || true
  fail=1
fi
[ "$fail" = 0 ] && echo "reproducible: both builds are byte-identical"
exit "$fail"
