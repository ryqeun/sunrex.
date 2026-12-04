# Regression budgets (CORE-38)

Baselines are measured on `main` and checked in CI so quality can't slide. They may only go **down** (a lower
measurement may replace a baseline; raising one is refused by `.github/budget.sh` when it can read main's copy).
Never raise a budget to get a build green: fix the regression instead.

Machine-read baselines (one per line, `name: value`):

release-apk-bytes: 1934669

| Budget | Baseline | Limit | Measured | Checked by |
|---|---|---|---|---|
| Release APK size | 1,934,669 bytes | baseline + 5 % | `sunrex.apk` on "latest", main `99d9d4b` (2026-12-05) | `.github/budget.sh apk`: safety.yml `repro` (every push), android.yml (release builds), local CI |
| Cold start median | open | baseline + 20 % | not yet | open (CORE-38) |
| Ring latency p95 | open | not set | not yet | open (CORE-38) |
| PSS while ringing | open | not set | not yet | open (CORE-38) |
