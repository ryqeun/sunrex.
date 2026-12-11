#!/bin/bash
# L7: build the test-only screen reader (reader.apk) with the SDK's own tools, like otherapp. Usage: build.sh OUT.apk
set -euo pipefail
out=$(realpath -m "$1"); src=$(cd "$(dirname "$0")" && pwd)
bt=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)
jar=$(ls -d "$ANDROID_HOME"/platforms/android-*/android.jar | sort -V | tail -1)
w=$(mktemp -d); trap 'rm -rf "$w"' EXIT
"$bt/aapt2" compile -o "$w/res.zip" --dir "$src/res"
"$bt/aapt2" link -o "$w/base.apk" --manifest "$src/AndroidManifest.xml" -I "$jar" "$w/res.zip" --min-sdk-version 26 --target-sdk-version 35 --version-code 1 --version-name 1
mkdir "$w/classes" "$w/dex"
javac -nowarn --release 11 -classpath "$jar" -d "$w/classes" "$src/Reader.java" "$src/Cmd.java"
mapfile -t cls < <(find "$w/classes" -name '*.class')
"$bt/d8" --min-api 26 --lib "$jar" --output "$w/dex" "${cls[@]}"
(cd "$w/dex" && zip -q "$w/base.apk" classes.dex)
"$bt/zipalign" -f 4 "$w/base.apk" "$w/aligned.apk"
keytool -genkeypair -keystore "$w/k.jks" -storepass readread -keypass readread -alias k -keyalg RSA -keysize 2048 \
  -validity 1 -dname CN=reader >/dev/null 2>&1
"$bt/apksigner" sign --ks "$w/k.jks" --ks-pass pass:readread --out "$out" "$w/aligned.apk"
echo "built $out"
