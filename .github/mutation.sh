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
CP_OUT=$PWD/$R/cp.txt ./gradlew -q --no-configuration-cache --init-script gradle/local-mirror.gradle --init-script gradle/local-sdk.gradle \
  --init-script $R/cp.gradle :app:compileDebugUnitTestKotlin :app:bundleDebugClassesToRuntimeJar :app:printTestCp
rm -rf $R/main && mkdir $R/main && (cd $R/main && unzip -q "$(tr ':' '\n' < ../cp.txt | grep bundleDebugClassesToRuntimeJar)")
CP=$(tr ':' '\n' < $R/cp.txt | grep -v bundleDebugClassesToRuntimeJar | paste -sd,)
A=$PWD/$R; cd app
java -cp "$(ls $A/lib/*.jar | paste -sd:):$(tr ':' '\n' < $A/cp.txt | grep junit | paste -sd:)" \
  org.pitest.mutationtest.commandline.MutationCoverageReport --reportDir $A --outputFormats HTML,CSV \
  --sourceDirs src/main/java --classPath "$A/main,$CP" --mutableCodePaths $A/main \
  --targetClasses 'com.runes.sunrex.alarm.LongRing*,com.runes.sunrex.alarm.MathMission*,com.runes.sunrex.alarm.Sounds*,com.runes.sunrex.alarm.MissionProgress*,com.runes.sunrex.alarm.VolumeGuard*,com.runes.sunrex.alarm.UnsolvedRing*,com.runes.sunrex.alarm.AlarmScheduler$Companion' \
  --targetTests 'com.runes.sunrex.alarm.*Test,com.runes.sunrex.alarm.SkipNextTest' --excludedTestClasses 'com.runes.sunrex.alarm.YearSimulationTest' \
  --jvmArgs=-Drobolectric.dependency.repo.url=$M/ --threads 4 --timestampedReports=false --timeoutConst 10000
