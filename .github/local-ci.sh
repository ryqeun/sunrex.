#!/bin/bash
# CORE-1: run the lean CI build locally in a Claude Code cloud session (CI itself never runs this file).
#   bash .github/local-ci.sh setup   # once per fresh container (~2 min): Android SDK + local.properties
#   bash .github/local-ci.sh         # lint, safety checks, unit tests, release APK, APK + Play checks
#   bash .github/local-ci.sh test    # unit tests only
#   bash .github/local-ci.sh ci      # actionlint + shellcheck + pytest of the CI scripts (no SDK needed)
# Maven Central answers 429 to cloud sessions, so Gradle and the lint jars go through Google's official
# Maven Central mirror (gradle/local-mirror.gradle; the lint jars stay SHA-256 pinned).
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_HOME:-$HOME/android-sdk}"
export ANDROID_HOME="$SDK"
MIRROR=https://maven-central.storage-download.googleapis.com/maven2
G=(./gradlew --init-script gradle/local-mirror.gradle --init-script gradle/local-sdk.gradle -q)

setup() {
  if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
    mkdir -p "$SDK/cmdline-tools" && cd "$SDK/cmdline-tools"
    curl -sSfL -o ct.zip https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
    unzip -q ct.zip && mv cmdline-tools latest && rm ct.zip
    cd - >/dev/null
  fi
  yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null 2>&1 || true
  "$SDK/cmdline-tools/latest/bin/sdkmanager" "platforms;android-37.0" "build-tools;35.0.0" >/dev/null
  # AGP 8.11 asks for target "android-37" but the SDK names it "android-37.0": gradle/local-sdk.gradle
  # sets compileSdkMinor = 0 for local runs (an older copy-to-android-37 trick stopped working).
  rm -rf "$SDK/platforms/android-37"
  # CORE-25: CI lint tools (actionlint, shellcheck) and the rehearsal's Python deps, from PyPI (reachable from sessions)
  # actionlint-py on its own: it has no wheel for every Python (3.13 container, 2026-12-05), and one missing wheel
  # made the whole --only-binary install fail silently (actionlint, shellcheck, pytest deps all absent).
  pip install --quiet actionlint-py 2>&1 | grep -v "running pip as the 'root'" || true
  pip install --quiet shellcheck-py pytest "--only-binary=:all:" Appium-Python-Client==5.3.1 \
    "google-auth>=2.30,<3" "requests>=2.31,<3" 2>&1 | grep -v "running pip as the 'root'" || true
  echo "sdk.dir=$SDK" > local.properties
  echo "Android SDK ready in $SDK"
}

case "${1:-all}" in
  setup) setup ;;
  test) "${G[@]}" testDebugUnitTest ;;
  ci) bash .github/ci-lint.sh ;; # workflows + scripts only (no Android SDK needed)
  all)
    MAVEN_MIRROR=$MIRROR bash .github/lint.sh
    bash .github/checks.sh
    bash .github/ci-lint.sh
    # lint-vital is skipped locally: with platform android-37.0 it reports a false "MainActivity must extend
    # android.app.Activity" here (CI's android-37 platform doesn't). CI runs it on every build.
    "${G[@]}" testDebugUnitTest assembleRelease -x lintVitalRelease
    echo "note: lint-vital skipped locally (CI runs it)"
    apk=app/build/outputs/apk/release/app-release.apk
    PATH="$PATH:$SDK/build-tools/35.0.0" bash .github/check-apk.sh "$apk" >/dev/null
    PATH="$PATH:$SDK/build-tools/35.0.0" bash .github/play-check.sh "$apk" | tail -1
    bash .github/budget.sh apk "$apk" # CORE-38 (the local APK is unsigned/locally signed: a few KB off CI's)
    echo "local CI green"
    ;;
  *) echo "usage: $0 [setup|test|ci|all]"; exit 2 ;;
esac
