#!/bin/bash
# CORE-36: build the second test app (otherapp.apk) with the SDK's own tools, no Gradle. Usage: build.sh OUT.apk
# Needs ANDROID_HOME with a platform and build-tools, and a JDK (javac, keytool). The signing key is throwaway.
set -euo pipefail
out=$(realpath -m "$1"); src=$(cd "$(dirname "$0")" && pwd)
bt=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)
jar=$(ls -d "$ANDROID_HOME"/platforms/android-*/android.jar | sort -V | tail -1)
w=$(mktemp -d); trap 'rm -rf "$w"' EXIT
"$bt/aapt2" link -o "$w/base.apk" --manifest "$src/AndroidManifest.xml" -I "$jar" --min-sdk-version 26 --target-sdk-version 35 --version-code 1 --version-name 1
mkdir "$w/classes" "$w/dex"
javac -nowarn --release 11 -classpath "$jar" -d "$w/classes" "$src/Go.java" "$src/Music.java"
mapfile -t cls < <(find "$w/classes" -name '*.class')
"$bt/d8" --min-api 26 --lib "$jar" --output "$w/dex" "${cls[@]}"
(cd "$w/dex" && zip -q "$w/base.apk" classes.dex)
"$bt/zipalign" -f 4 "$w/base.apk" "$w/aligned.apk"
keytool -genkeypair -keystore "$w/k.jks" -storepass fuzzfuzz -keypass fuzzfuzz -alias k -keyalg RSA -keysize 2048 \
  -validity 1 -dname CN=otherapp >/dev/null 2>&1
"$bt/apksigner" sign --ks "$w/k.jks" --ks-pass pass:fuzzfuzz --out "$out" "$w/aligned.apk"
echo "built $out"
