#!/bin/bash
# CORE-38: regression budgets from docs/BUDGETS.md (baselines measured on main; they may only go down).
#   bash .github/budget.sh apk RELEASE_APK   fails if the release APK is more than 5 % over the baseline
# Ratchet: if main's copy of docs/BUDGETS.md can be read (git fetch origin main), a baseline above main's fails too.
set -euo pipefail
cd "$(dirname "$0")/.."
val() { grep -oE "^$1: [0-9]+" | grep -oE '[0-9]+$'; }
case "${1:-}" in
  apk)
    base=$(val release-apk-bytes < docs/BUDGETS.md)
    size=$(stat -c %s "$2")
    max=$((base * 105 / 100))
    echo "release APK: $size bytes, baseline $base, budget $max (+5 %)"
    if main=$(git show origin/main:docs/BUDGETS.md 2>/dev/null | val release-apk-bytes) && [ -n "$main" ]; then
      [ "$base" -le "$main" ] || { echo "::error::release-apk-bytes baseline raised above main's ($base > $main): budgets only go down"; exit 1; }
    else
      echo "  (main's docs/BUDGETS.md not readable here: ratchet not checked)"
    fi
    [ "$size" -le "$max" ] || { echo "::error::release APK is $size bytes, over its budget of $max (baseline $base + 5 %, docs/BUDGETS.md)"; exit 1; }
    ;;
  *) echo "usage: budget.sh apk RELEASE_APK" >&2; exit 2 ;;
esac
