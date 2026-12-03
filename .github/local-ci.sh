#!/bin/bash
# CORE-1: run the lean CI build locally in a Claude Code cloud session (CI itself never runs this file).
#   bash .github/local-ci.sh setup   # once per fresh container (~2 min): Android SDK + local.properties
#   bash .github/local-ci.sh         # lint, safety checks, unit tests, release APK, APK + Play checks
#   bash .github/local-ci.sh test    # unit tests only
# Maven Central answers 429 to cloud sessions, so Gradle and the lint jars go through Google's official
# Maven Central mirror (gradle/local-mirror.gradle; the lint jars stay SHA-256 pinned).
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_HOME:-$HOME/android-sdk}"
export ANDROID_HOME="$SDK"
MIRROR=https://maven-central.storage-download.googleapis.com/maven2
G=(./gradlew --init-script gradle/local-mirror.gradle -q)

setup() {
  if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
    mkdir -p "$SDK/cmdline-tools" && cd "$SDK/cmdline-tools"
    curl -sSfL -o ct.zip https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
    unzip -q ct.zip && mv cmdline-tools latest && rm ct.zip
    cd - >/dev/null
  fi
  yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null 2>&1 || true
  "$SDK/cmdline-tools/latest/bin/sdkmanager" "platforms;android-37.0" "build-tools;35.0.0" >/dev/null
  # AGP 8.11 looks for the target "android-37", but the SDK repository only ships "android-37.0"
  # (Android now names platforms with a minor version). Copy it under the name AGP asks for.
  if [ ! -d "$SDK/platforms/android-37" ]; then
    cp -r "$SDK/platforms/android-37.0" "$SDK/platforms/android-37"
    sed -i 's/^AndroidVersion.ApiLevel=37.0/AndroidVersion.ApiLevel=37/' "$SDK/platforms/android-37/source.properties"
    sed -i 's/path="platforms;android-37.0"/path="platforms;android-37"/; s#<api-level>37.0</api-level>#<api-level>37</api-level>#' \
      "$SDK/platforms/android-37/package.xml"
  fi
  echo "sdk.dir=$SDK" > local.properties
  echo "Android SDK ready in $SDK"
}

case "${1:-all}" in
  setup) setup ;;
  test) "${G[@]}" testDebugUnitTest ;;
  all)
    MAVEN_MIRROR=$MIRROR bash .github/lint.sh
    bash .github/checks.sh
    "${G[@]}" testDebugUnitTest assembleRelease
    apk=app/build/outputs/apk/release/app-release.apk
    PATH="$PATH:$SDK/build-tools/35.0.0" bash .github/check-apk.sh "$apk" >/dev/null
    PATH="$PATH:$SDK/build-tools/35.0.0" bash .github/play-check.sh "$apk" | tail -1
    echo "local CI green"
    ;;
  *) echo "usage: $0 [setup|test|all]"; exit 2 ;;
esac
