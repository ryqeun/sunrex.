# Regression budgets (CORE-38)

Baselines are measured on `main` and checked in CI so quality can't slide. They may only go **down** (a lower
measurement may replace a baseline; raising one is refused by `.github/budget.sh` when it can read main's copy).
Never raise a budget to get a build green: fix the regression instead.

Machine-read baselines (one per line, `name: value`):

release-apk-bytes: 1934669

| Budget | Baseline | Limit | Measured | Checked by |
|---|---|---|---|---|
| Release APK size | 1,934,669 bytes | baseline + 5 % | `sunrex.apk` on "latest", main `99d9d4b` (2026-12-05) | `.github/budget.sh apk`: safety.yml `repro` (every push), android.yml (release builds), local CI |
| Cold start median | main's published APK, same emulator, same run | this build ≤ main × 1.20 (median of 10 each) | A/B in e2e `perf` (CORE-38), run 47493289404: API 26 124 → 114 ms, 34 917 → 905, 37 1314 → 793 | `.github/e2e/run.sh` `scenario_perf`: nightly (37) + manual |
| Ring sound latency p95 | main's APK as above; absolute 5 s | ≤ main × 1.20 and ≤ 5,000 ms (max of 4 rings = p95 for n < 20) | run 47493289404: 26 137 → 129 ms, 34 273 → 188, 37 268 → 144 | same |
| PSS while ringing | main's APK as above | ≤ main × 1.10 (max of 4 rings, `dumpsys meminfo` TOTAL) | run 47493289404: 26 29,484 → 29,737 KB, 34 39,523 → 39,069, 37 28,682 → 28,762 | same |

Why A/B and not a stored number: an absolute cold-start baseline flaked (median of 3 moved 893 → 1129 ms on API 34
between near-identical builds), and emulators differ run to run. Main's published APK and this build are installed in
turns (main, build, main, build) on one emulator, so warm-up and drift hit both alike. Ratchet: every merge makes the
build under test the new main, so the reference only moves when main does; a stored number here may only go down. Known weakness: a ratio lets each merge add up to the limit (20 % / 10 %),
so creep over many merges is only caught by reading the numbers in the nightly log; an absolute ceiling flaked.
Both sides ring from the app's own "Test alarm in 1 minute" (a shipped APK has no e2e hooks).
