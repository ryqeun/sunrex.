#!/bin/bash
# Static safety checks run on every push. Fails the build on any violation.
set -u
fail=0
if grep -rn "fallbackToDestructiveMigration" app/src; then
  echo "::error::Destructive Room migration fallback found. Alarms must never be wiped by a migration."; fail=1
fi
exit $fail
