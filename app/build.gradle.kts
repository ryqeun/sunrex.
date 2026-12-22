import java.time.Duration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.kover)
}

android {
    namespace = "com.runes.sunrex"
    // 37.1: Compose 1.13 (BOM 2026.12) is built against it. targetSdk stays 37: no behaviour change for users.
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        // O2: final Play id (owner, 2026-12-03); code stays in package com.runes.sunrex (namespace).
        applicationId = "spry.sunrex"
        minSdk = 26
        targetSdk = 37
        // Each Actions build gets a higher versionCode, so new APKs always install over old ones.
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        // VERSION_CODE overrides it for CI-only emulator builds, which must install over any published APK.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: run
        versionName = "0.3.$run"
        // G3: real-phone ring test (Firebase Test Lab, debug build only). Never in the APK the owner installs.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // A5 (#7): build-time switch for the quiet "next alarm" foreground service (systemExempted). Default on, as
        // shipped; STANDBY_SERVICE=off builds the same app without it, for the e2e A/B run (never a shipped build).
        val standby = System.getenv("STANDBY_SERVICE")?.trim()?.lowercase() ?: "on"
        require(standby == "on" || standby == "off") { "STANDBY_SERVICE must be on or off, not '$standby'" }
        buildConfigField("boolean", "STANDBY_SERVICE", (standby == "on").toString())
    }

    signingConfigs {
        // Fixed debug key (public, password "android") so each CI build installs over the last one.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    // O3: Play upload key, only in the CI "Play bundle" job (decoded from a secret to a temp file, never in git).
    val uploadKeystore = System.getenv("UPLOAD_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
    if (uploadKeystore != null) {
        signingConfigs.create("upload") {
            storeFile = uploadKeystore
            storePassword = System.getenv("UPLOAD_KEY_PASSWORD")
            keyAlias = "upload"
            keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
        }
    }

    buildTypes {
        // The APK the owner runs every morning: shrunk with R8, not debuggable. Same fixed key as debug, so it
        // installs over the debug APK without losing alarms. Play uses a separate upload key (RELIABILITY.md).
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
        // CI-only build for emulator tests: debug + an adb test hook. Never shipped to the phone.
        create("e2e") {
            initWith(getByName("debug"))
            matchingFallbacks += listOf("debug")
        }
        // CI-only: the release build (R8 and all) plus the adb test hook, so e2e tests what the owner installs.
        create("e2eRelease") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
        }
        // L4 (CORE-39), CI-only: the release build without R8, so the e2e `profilegen` run records what app start and
        // the ring path execute under their real names (R8 maps the profile onto the shrunk release). Never shipped.
        create("profileGen") {
            initWith(getByName("e2eRelease"))
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += listOf("release")
        }
    }

    // CORE-8: AGP 9's built-in Kotlin compiles .kt only from the kotlin source dirs; an extra java.srcDir no longer
    // reaches the Kotlin compiler (E2eHooks went missing from both e2e APKs, run 47190465626). Declare both.
    sourceSets {
        getByName("e2e").java.srcDir("src/e2eShared/java")
        getByName("e2e").kotlin.srcDir("src/e2eShared/java")
        getByName("e2eRelease").java.srcDir("src/e2eShared/java")
        getByName("e2eRelease").kotlin.srcDir("src/e2eShared/java")
        getByName("profileGen").java.srcDirs("src/e2eShared/java", "src/e2eRelease/java")
        getByName("profileGen").kotlin.srcDirs("src/e2eShared/java", "src/e2eRelease/java")
    }

    buildFeatures {
        compose = true
        buildConfig = true // A5: STANDBY_SERVICE
    }
    // The app's own text is English only; without this the APK carries ~90 languages of library strings (TalkBack words
    // of Material controls), which would mix a second language into an English screen. Add a language here with its strings.
    androidResources { localeFilters += "en" }
    // Not used at run time: metadata for kotlin-reflect and the coroutine debugger, and one version stamp per library
    // (Play reads those from the bundle's dependency list). The Apache licence came four times: annotation's copy stays.
    packaging {
        resources {
            excludes += setOf("kotlin/**", "DebugProbesKt.bin", "META-INF/*.version")
            excludes += setOf("META-INF/androidx/collection/**/LICENSE.txt", "META-INF/androidx/room/**/LICENSE.txt")
        }
    }
    // CORE-40: AGP puts an encrypted dependency list (random key) into the APK signing block, so two builds of the same
    // commit differed only there (.github/repro.sh). Play reads it from the bundle, which keeps it; the APK doesn't need it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.timeout.set(Duration.ofMinutes(10)) // a hung test fails fast instead of eating CI minutes
            // Robolectric fetches its Android jars itself, outside Gradle's repositories: same mirror (settings.gradle.kts).
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
            // L1: ring lifecycle property test size and first seed (CI sets 20 000 sequences).
            System.getenv("LIFECYCLE_SEQUENCES")?.let { v -> it.systemProperty("lifecycle.sequences", v) }
            System.getenv("LIFECYCLE_SEED")?.let { v -> it.systemProperty("lifecycle.seed", v) }
            // UI review shots (ScreenshotsTest) render only on -Pshots, into app/build/shots (ui-shots.yml).
            if (project.hasProperty("shots")) it.systemProperty("shots.dir", layout.buildDirectory.dir("shots").get().asFile.path)
            it.testLogging {
                events("passed", "failed")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// C5: AGP 9 built-in Kotlin (no kotlin-android plugin).
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// D2: line coverage of the alarm and data code from the unit tests. CI fails below the floor; raise it, never lower it.
kover {
    reports {
        filters { includes { packages("com.runes.sunrex.alarm", "com.runes.sunrex.data") } }
        // G4 floor (2026-12-03): alarm/ 90.0%, data/ 97.6%, together 91.8%. First measured: alarm/ 70.1%, data/ 68.2%.
        variant("debug") {
            verify { rule("alarm/ + data/ line coverage") { minBound(90) } }
        }
    }
}

// Room writes every database version's schema here; committed, and CI fails if a build changes it (C4).
// The Room Gradle plugin, not a ksp arg: with the arg, debug and release builds wrote the same file at once.
room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    // Installs the baseline profile (src/main/baseline-prof.txt) on sideloaded release installs.
    implementation(libs.profileinstaller)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // CI-only e2e build: leak detection. Never in the APK the owner installs.
    "e2eImplementation"(libs.leakcanary)

    testImplementation(libs.junit)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.uiautomator)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    // JVM UI review shots (ScreenshotsTest). Test-only: nothing reaches the APK.
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    kspTest(libs.room.compiler)
}
