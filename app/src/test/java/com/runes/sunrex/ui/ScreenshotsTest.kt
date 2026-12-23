package com.runes.sunrex.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.alarm.MissionPick
import com.runes.sunrex.alarm.TestLog
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import com.runes.sunrex.data.NewAlarm
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * UI review shots on the JVM: renders every main screen to app/build/shots in about a minute, so a design round needs no
 * emulator. Not a golden test (nothing is compared); it only runs when the build passes -Pshots (ui-shots.yml), so the
 * normal unit test run stays as fast as before. The emulator e2e walk still checks the real app before every merge.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotsTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    // The host activity is registered here, not through ui-test-manifest, so the debug APK gains no exported activity.
    @get:Rule val rules: RuleChain = RuleChain.outerRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
                base.evaluate()
            }
        }
    }.around(compose)

    private val out = System.getProperty("shots.dir")?.let(::File)

    @Before fun onlyWhenAsked() = assumeTrue("shots only with -Pshots", out != null)

    private var screen by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var dark by mutableStateOf(true)

    private fun pump(times: Int = 8) = repeat(times) {
        compose.mainClock.advanceTimeBy(250)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun shoot(size: String, name: String, dialog: Boolean = false, settle: () -> Unit = {}, content: @Composable () -> Unit) {
        screen = content
        settle()
        pump()
        // Draw the window ourselves: captureToImage waits for a real frame, which never comes under a paused clock.
        val view = if (dialog) ShadowDialog.getLatestDialog().window!!.decorView else compose.activity.window.decorView
        save(view, if (dark) "$name-$size" else "$name-light-$size")
        screen = null
        pump(2)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun normal() = screens("n", 1f)

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun bigFont() = screens("big", 2f)

    @Test
    @Config(qualifiers = "w320dp-h569dp-xhdpi")
    fun small() = screens("small", 1f)

    /**
     * A9: the six phone screens for the Play listing, 1080 x 2400 px, as on a phone where setup is finished and it is
     * early morning. docs/store/make.py puts the captions on and writes docs/store/.
     */
    @Test
    @Config(sdk = [33], qualifiers = "w360dp-h800dp-xxhdpi") // 33: no full-screen permission to fake
    fun store() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val utc = java.time.LocalTime.now(java.time.ZoneOffset.UTC)
        val early = Math.floorMod(390 - (utc.hour * 60 + utc.minute) + 720, 1440) - 720 // minutes from UTC to 6:30 AM
        val zone = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(java.time.ZoneOffset.ofTotalSeconds(early * 60)))
        try {
            shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
            org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
            shadowOf(app.getSystemService(android.os.PowerManager::class.java)).setIgnoringBatteryOptimizations(app.packageName, true)
            screens("store", 1f)
            fun ring() = shoot("store", "ring-wrong", settle = {
                pump()
                compose.onNodeWithText("1").performClick()
                pump(2)
                compose.onNodeWithText("✓").performClick()
            }) { Mission("Gym", com.runes.sunrex.alarm.Snooze(alarmId = 1, max = 0, minutes = 5, used = 0), ringKey = "wrong", onSnooze = {}, onSolved = {}) }
            ring()
            org.robolectric.shadows.ShadowBuild.setManufacturer("samsung")
            com.runes.sunrex.alarm.PermissionState.markBrandGuideDone(app)
            shoot("store", "guide") { SettingsScreen(onBack = {}, start = Page.CHECKS) }
            com.runes.sunrex.alarm.AlarmScheduler(app).scheduleWakeRing()
            val check = org.robolectric.Robolectric.buildActivity(
                RingActivity::class.java,
                android.content.Intent(app, RingActivity::class.java).putExtra(RingActivity.EXTRA_CHECK, true)
            ).setup().get()
            shadowOf(Looper.getMainLooper()).idle()
            save(check.window.decorView, "still-up-store")
        } finally {
            java.util.TimeZone.setDefault(zone)
        }
    }

    private fun save(view: android.view.View, name: String) {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File(out, "$name.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }

    /** The hardest case: a small phone with 200% font. */
    @Test
    @Config(qualifiers = "w320dp-h569dp-xhdpi")
    fun smallBigFont() = screens("smallbig", 2f)

    /** The ring screen at the heights where its layout changes: every key must be on screen. */
    @Test
    @Config(qualifiers = "w320dp-h497dp-xhdpi")
    fun ring497() = ringOnly("h497")

    @Test
    @Config(qualifiers = "w360dp-h625dp-xhdpi")
    fun ring625() = ringOnly("h625")

    @Test
    @Config(qualifiers = "w360dp-h720dp-xhdpi")
    fun ring720() = ringOnly("h720")

    private fun ringOnly(size: String) {
        out!!.mkdirs()
        compose.mainClock.autoAdvance = false
        compose.setContent { SunrexTheme(dark = dark) { screen?.let { s -> key(s) { s() } } } }
        shoot(size, "ring") {
            Mission("Gym", com.runes.sunrex.alarm.Snooze(alarmId = 1, max = 2, minutes = 5, used = 0), ringKey = "shot", onSnooze = {}, onSolved = {})
        }
    }

    private fun screens(size: String, font: Float) {
        out!!.mkdirs()
        AppDatabase.reset() // a fresh database file per test: each size starts with an empty list
        compose.mainClock.autoAdvance = false
        RuntimeEnvironment.setFontScale(font) // a real font scale, so dialogs (own window) grow too
        compose.activityRule.scenario.recreate()
        compose.setContent { SunrexTheme(dark = dark) { screen?.let { s -> key(s) { s() } } } }
        val app = ApplicationProvider.getApplicationContext<Application>()
        val samples = listOf(
            Alarm(hour = 6, minute = 30, days = 0b0011111, label = "Gym"),
            Alarm(hour = 7, minute = 45, days = 0b1100000, label = "Lie-in", snoozeCount = 2),
            Alarm(hour = 22, minute = 5, enabled = false)
        )
        shadowOf(app.getSystemService(android.hardware.SensorManager::class.java))
            .addSensor(org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_ACCELEROMETER))
        if (size == "store") return walk(size, app, samples)
        walk(size, app, samples)
        dark = false
        if (size == "n") walk(size, app, samples) else lightOnes(size, app)
        if (size == "n") vivo(app)
    }

    /** Home (its alarms are saved by [walk]) and settings: enough to see light mode at a size. */
    private fun lightOnes(size: String, app: Application) {
        home(size, app)
        shoot(size, "settings") { SettingsScreen(onBack = {}) }
    }

    /** A phone with switches of its own, some of them off. */
    private fun vivo(app: Application) {
        val before = android.os.Build.MANUFACTURER
        org.robolectric.shadows.ShadowBuild.setManufacturer("vivo")
        try {
            for (d in listOf(true, false)) {
                dark = d
                clean(app)
                home("vivo", app)
                shoot("vivo", "checks") { SettingsScreen(onBack = {}, start = Page.CHECKS) }
                shoot("vivo", "checks-end", settle = { scrollBy(3_000f) }) { SettingsScreen(onBack = {}, start = Page.CHECKS) }
            }
        } finally {
            org.robolectric.shadows.ShadowBuild.setManufacturer(before)
        }
    }

    private fun scrollBy(px: Float) {
        pump()
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) {
            it(0f, px)
        }
    }

    /** As on a phone where nothing happened yet: one walk's rings and wins must not show up in the next one. */
    private fun clean(app: Application) = listOf("scheduler", "test_ring", "wins").forEach {
        com.runes.sunrex.alarm.DeviceStorage.prefs(app, it).edit().clear().commit()
    }

    private fun home(size: String, app: Application) = shoot(size, "home", settle = {
        repeat(20) {
            Thread.sleep(50)
            pump(1)
        }
    }) { AlarmListScreen(AlarmViewModel(app), onOpenSettings = {}) }

    private fun walk(size: String, app: Application, samples: List<Alarm>) {
        runBlocking { AppDatabase.get(app).alarmDao().let { dao -> dao.getAll().forEach { dao.delete(it) } } }
        clean(app)
        shoot(size, "home-empty") { AlarmListScreen(AlarmViewModel(app), onOpenSettings = {}) }
        runBlocking { samples.forEach { AppDatabase.get(app).alarmDao().upsert(it) } }
        TestLog.passed(app, System.currentTimeMillis() - 60_000, System.currentTimeMillis() - 59_500, shown = true)
        home(size, app)
        shoot(size, "editor") { AlarmEditor(samples[1].copy(id = 2), onDismiss = {}, onSave = {}, onDelete = {}) }
        shoot(size, "editor-mission", settle = {
            pump()
            compose.onNodeWithText(
                app.getString(com.runes.sunrex.R.string.mission)
            ).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            compose.onNode(androidx.compose.ui.test.hasScrollAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) {
                it(0f, 1500f)
            }
        }) { AlarmEditor(samples[1].copy(id = 2), onDismiss = {}, onSave = {}, onDelete = {}) }
        shoot(size, "editor-new") { AlarmEditor(Alarm(hour = 7, minute = 0), onDismiss = {}, onSave = {}, onDelete = null) }
        shoot(size, "editor-typed", settle = {
            pump()
            compose.onNodeWithText(app.getString(com.runes.sunrex.R.string.time_type)).performClick()
        }) { AlarmEditor(Alarm(hour = 7, minute = 0), onDismiss = {}, onSave = {}, onDelete = null) }
        shoot(size, "editor-defaults") { AlarmEditor(NewAlarm.of(app), onDismiss = {}, onSave = {}, onDelete = null, template = true) }
        shoot(size, "settings") { SettingsScreen(onBack = {}) }
        listOf(Page.CHECKS, Page.TEST, Page.HELP, Page.ABOUT).forEach { p ->
            shoot(size, "settings-${p.name.lowercase()}") { SettingsScreen(onBack = {}, start = p) }
        }
        shoot(size, "settings-away", settle = {
            pump()
            compose.onNodeWithText(
                app.getString(com.runes.sunrex.R.string.holiday_title)
            ).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            compose.onNode(androidx.compose.ui.test.hasScrollAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) {
                it(0f, 600f)
            }
        }) { SettingsScreen(onBack = {}, samples.map { it.copy(pauseUntil = com.runes.sunrex.alarm.Holiday.until(7)) }) }
        shoot(size, "firstrun") { FirstRun(onTest = {}, onFinish = {}) }
        if (dark) {
            MissionPick.Kind.entries.forEach { k ->
                // the ring screen has no light version
                shoot(size, if (k == MissionPick.Kind.MATH) "ring" else "ring-${k.key}") {
                    Mission("Gym", com.runes.sunrex.alarm.Snooze(1, max = 2, minutes = 5, used = 0), "shot", MissionPick(k), onSnooze = {}, onSolved = {})
                }
            }
        }
        // a few weeks of mornings
        val now = System.currentTimeMillis()
        (30 downTo 0).filter { it % 7 != 3 || it < 5 }.forEach { Wins.record(app, now - it * 86_400_000L, 40_000L + it * 900) }
        shoot(size, "mornings") { MorningsScreen(onBack = {}) }
    }
}
