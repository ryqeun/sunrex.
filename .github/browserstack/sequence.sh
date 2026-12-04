#!/bin/bash
# CORE-24: the BrowserStack part of "Real phones (one button)", smallest and most important first:
#   1. Vivo (newest Android): screen-off ring (Espresso)   2. same Vivo: force-stop mid-ring (Appium)
#   3. Samsung, then 4. Xiaomi: screen-off ring, each ONLY if plan.json says >= BUDGET minutes are left
#      (~3 min per phone + 2 min margin). Unknown minutes = not started.
# "BROWSERSTACK LIMIT HIT" (exit 3 / marker file) stops every later BrowserStack step at once.
# Same script for the real run and for dry_run (BS_API/HUB pointed at .github/tests/fake_browserstack.py).
# Env: BROWSERSTACK_USERNAME/ACCESS_KEY, APP, SUITE; optional BUDGET (default 5). Exit 1 if any check failed.
set -u
BS=$(dirname "$0") # the marker file and rows land in the current directory
BUDGET=${BUDGET:-5}
fail=0
say() { echo "$1"; [ -n "${GITHUB_STEP_SUMMARY:-}" ] && echo "$1" >> "$GITHUB_STEP_SUMMARY"; return 0; }
limit() { [ -f browserstack-limit-hit ]; }
row() { python3 "$BS/../realphone_rows.py" BrowserStack "$@"; }

say "### 1. Vivo: screen-off ring"
DEVICES=vivo:newest python3 "$BS"/espresso.py || fail=1
if limit; then say "BROWSERSTACK LIMIT HIT: no more BrowserStack steps."; exit 1; fi

say "### 2. Vivo: force-stop mid-ring"
prep=$(DEVICES=vivo:newest python3 "$BS"/espresso.py --appium-prep) || fail=1
if limit; then say "BROWSERSTACK LIMIT HIT: no more BrowserStack steps."; exit 1; fi
DEVICE=$(sed -n 's/^DEVICE=//p' <<<"$prep") APP_URL=$(sed -n 's/^APP_URL=//p' <<<"$prep") \
  python3 "$BS"/forcestop.py || fail=1
if limit; then say "BROWSERSTACK LIMIT HIT: no more BrowserStack steps."; exit 1; fi

for brand in samsung xiaomi; do
  m=$(python3 "$BS"/espresso.py --plan | sed -n 's/^MINUTES=//p')
  if limit; then say "BROWSERSTACK LIMIT HIT: no more BrowserStack steps."; exit 1; fi
  if [ -z "$m" ]; then
    say "### $brand: not started (plan.json shows no minutes count, so none are proven left)"
    row "$brand:newest" "" "screen-off ring (Espresso)" "not started" "plan.json has no minutes count"; continue
  fi
  if ! python3 -c "import sys; sys.exit(0 if float(sys.argv[1]) >= float(sys.argv[2]) else 1)" "$m" "$BUDGET"; then
    say "### $brand: not started ($m minutes left, budget $BUDGET)"
    row "$brand:newest" "" "screen-off ring (Espresso)" "not started" "$m minutes left < $BUDGET"; continue
  fi
  say "### $brand: screen-off ring ($m minutes left)"
  DEVICES=$brand:newest python3 "$BS"/espresso.py || fail=1
  if limit; then say "BROWSERSTACK LIMIT HIT: no more BrowserStack steps."; exit 1; fi
done
exit $fail
