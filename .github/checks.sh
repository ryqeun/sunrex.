#!/bin/bash
# Static safety checks run on every push. Fails the build on any violation.
set -u
fail=0
if grep -rn "fallbackToDestructiveMigration" app/src; then
  echo "::error::Destructive Room migration fallback found. Alarms must never be wiped by a migration."; fail=1
fi
# Every PendingIntent must be immutable (none of ours need to be mutable).
python3 - <<'PY' || fail=1
import re, pathlib, sys
bad = []
for f in pathlib.Path("app/src").rglob("*.kt"):
    lines = f.read_text().splitlines()
    for i, l in enumerate(lines):
        if re.search(r"PendingIntent\.get(Activity|Broadcast|Service|ForegroundService)\(", l):
            window = " ".join(lines[i:i + 10])  # the whole call, however it is wrapped
            if "FLAG_IMMUTABLE" not in window:
                bad.append(f"{f}:{i + 1}")
for b in bad: print(f"::error::PendingIntent without FLAG_IMMUTABLE at {b}")
sys.exit(1 if bad else 0)
PY
# Only the launcher activity and the system-broadcast receiver may be exported in the shipped app.
n=$(grep -c 'android:exported="true"' app/src/main/AndroidManifest.xml)
if [ "$n" -ne 2 ]; then echo "::error::Expected 2 exported components in the main manifest, found $n"; fail=1; fi
# e2e sharding: every scenario still runs exactly once, no shard over ~10 min (shard.py).
python3 .github/e2e/shard.py --self-test >/dev/null || { echo "::error::e2e shard split drops or doubles a scenario"; fail=1; }
python3 .github/e2e/pending_alarms.py --self-test >/dev/null || { echo "::error::e2e pending-alarm parser (armed/not_armed) self-test failed"; fail=1; }
# CORE-37: every third-party action is pinned to a full commit SHA (a moved tag can't change what CI runs).
if grep -rhnE '^\s*-?\s*uses:' .github/workflows | grep -vE 'uses: \./' | grep -vE '@[0-9a-f]{40}( |$)'; then
  echo "::error::GitHub action not pinned to a full commit SHA (above)"; fail=1
fi
exit $fail
