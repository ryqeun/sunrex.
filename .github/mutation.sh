#!/bin/bash
# CORE-20: mutation testing (pitest 1.20.2) of the ring/scheduling logic, local only, ~1 min. No Gradle plugin (none
# supports AGP 9 Android modules): runs pitest's command line on the compiled unit tests. Robolectric tests work when run
# from app/ (relative paths in the generated test config). Report: build/pitest/index.html, mutations.csv.
#   bash .github/mutation.sh        (after: ./gradlew --init-script gradle/local-mirror.gradle ... testDebugUnitTest)
set -e
cd "$(dirname "$0")/.."
R=build/pitest; mkdir -p $R/lib; M=https://maven-central.storage-download.googleapis.com/maven2
for a in org/pitest/pitest/1.20.2/pitest-1.20.2.jar org/pitest/pitest-entry/1.20.2/pitest-entry-1.20.2.jar \
  org/pitest/pitest-command-line/1.20.2/pitest-command-line-1.20.2.jar \
  org/apache/commons/commons-text/1.12.0/commons-text-1.12.0.jar org/apache/commons/commons-lang3/3.14.0/commons-lang3-3.14.0.jar; do
  [ -f "$R/lib/$(basename $a)" ] || curl -sfo "$R/lib/$(basename $a)" "$M/$a"
done
cat > $R/cp.gradle <<'G'
allprojects { afterEvaluate { p -> if (p.name == 'app') p.tasks.register('printTestCp') { doLast {
  new File(System.getenv('CP_OUT')).text = p.tasks.getByName('testDebugUnitTest').classpath.files.join(':') } } } }
G
# CORE-29: also runs in CI (android.yml, mutation=true), where the runner's SDK and Maven Central need no local tricks.
INIT=(--init-script gradle/local-mirror.gradle --init-script gradle/local-sdk.gradle); [ -n "${CI:-}" ] && INIT=()
CP_OUT=$PWD/$R/cp.txt ./gradlew -q --no-configuration-cache "${INIT[@]}" \
  --init-script $R/cp.gradle :app:compileDebugUnitTestKotlin :app:bundleDebugClassesToRuntimeJar :app:printTestCp
rm -rf $R/main && mkdir $R/main && (cd $R/main && unzip -q "$(tr ':' '\n' < ../cp.txt | grep bundleDebugClassesToRuntimeJar)")
CP=$(tr ':' '\n' < $R/cp.txt | grep -v bundleDebugClassesToRuntimeJar | paste -sd,)
# L3: CI splits the classes over parallel jobs (TARGETS); locally the whole set runs.
TARGETS=${TARGETS:-'com.runes.sunrex.alarm.LongRing*,com.runes.sunrex.alarm.MathMission*,com.runes.sunrex.alarm.Sounds*,com.runes.sunrex.alarm.MissionProgress*,com.runes.sunrex.alarm.VolumeGuard*,com.runes.sunrex.alarm.UnsolvedRing*,com.runes.sunrex.alarm.AlarmScheduler*,com.runes.sunrex.alarm.RescheduleReceiver*,com.runes.sunrex.alarm.PermissionState*,com.runes.sunrex.alarm.MissedCheck*,com.runes.sunrex.alarm.RingLog*,com.runes.sunrex.alarm.RingActions*,com.runes.sunrex.alarm.RecentsGuard*,com.runes.sunrex.alarm.RingGuard*,com.runes.sunrex.alarm.AlarmReceiver*,com.runes.sunrex.alarm.RingService*'}
A=$PWD/$R; cd app
java -cp "$(ls $A/lib/*.jar | paste -sd:):$(tr ':' '\n' < $A/cp.txt | grep junit | paste -sd:)" \
  org.pitest.mutationtest.commandline.MutationCoverageReport --reportDir $A --outputFormats HTML,CSV \
  --sourceDirs src/main/java --classPath "$A/main,$CP" --mutableCodePaths $A/main \
  --targetClasses "$TARGETS" \
  --targetTests 'com.runes.sunrex.alarm.*Test,com.runes.sunrex.alarm.SkipNextTest' --excludedTestClasses 'com.runes.sunrex.alarm.YearSimulationTest,com.runes.sunrex.alarm.RingLifecyclePropertyTest' \
  --jvmArgs=-Drobolectric.dependency.repo.url=$M/,--add-opens=java.base/java.io=ALL-UNNAMED --threads 4 --timestampedReports=false --timeoutConst 10000
cd "$A/.." && python3 - "$A/mutations.csv" <<'PY'
import csv, collections, sys
rows = list(csv.reader(open(sys.argv[1])))
st = collections.Counter(r[5] for r in rows)
killed = st["KILLED"] + st["TIMED_OUT"] + st["MEMORY_ERROR"]
print(f"mutation score: {killed}/{len(rows)} = {100 * killed / max(1, len(rows)):.1f} % killed ({dict(st)})")
for r in rows:
    if r[5] not in ("KILLED", "TIMED_OUT", "MEMORY_ERROR"):
        print(f"  survived: {r[1]}.{r[3]} line {r[4]}: {r[2].rsplit('.', 1)[-1]} ({r[5]})")
PY
