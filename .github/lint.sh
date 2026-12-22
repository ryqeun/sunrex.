#!/bin/bash
# ktlint + detekt on every push. Tool JARs are pinned by version and SHA-256.
set -euo pipefail
# Google's mirror of Maven Central (repo1 answers 429 to busy runners); the SHA-256 check keeps any mirror honest.
M=https://maven-central.storage-download.googleapis.com/maven2
mkdir -p .lint-tools && cd .lint-tools
get() { [ -f "$1" ] || curl -sSfL -o "$1" "$2"; echo "$3  $1" | sha256sum -c --quiet; }
get ktlint.jar $M/com/pinterest/ktlint/ktlint-cli/1.8.0/ktlint-cli-1.8.0-all.jar 369ad2b789f95a011f807e1fcb690ccef80bd7cd014fd139e73ae82dcc0baeab
get detekt.jar $M/io/gitlab/arturbosch/detekt/detekt-cli/1.23.8/detekt-cli-1.23.8-all.jar 3afe89a11120303c73c9bdda3d8fe558dd9070a6937d27819ddc04b275381245
cd ..
java -jar .lint-tools/ktlint.jar "app/src/**/*.kt" "*.kts" "app/*.kts"
java -jar .lint-tools/detekt.jar --input app/src/main/java,app/src/e2e/java,app/src/e2eShared/java,app/src/e2eRelease/java --config config/detekt.yml --build-upon-default-config
# L3: a Robolectric test without an SDK pin runs on the target SDK, which needs a newer JDK than CI's (run 48959117856).
missing=$(grep -rl "RobolectricTestRunner::class" app/src/test/java | xargs grep -L "@Config(" || true)
if [ -n "$missing" ]; then echo "Robolectric tests without @Config(sdk = ...): $missing"; exit 1; fi
