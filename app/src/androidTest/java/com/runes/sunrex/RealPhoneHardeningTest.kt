package com.runes.sunrex

import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.RingService
import com.runes.sunrex.alarm.RingState
import com.runes.sunrex.alarm.UnsolvedRing
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * CORE-15 / RELIABILITY 49–51 on a real phone, no adb host: instrumentation has shell rights
 * (UiAutomation.executeShellCommand). Android 17's background-audio hardening test mode (`enable`, `throw`) must not
 * mute a ring started from the background (alarm-clock alarm) or from the boot-resume path (UnsolvedRing.resume).
 * Skips (assumption, reason in the report and in logcat tag [TAG]) below Android 17 or when the phone has no such
 * shell command (the API 37 emulator has none).
 */
@RunWith(AndroidJUnit4::class)
class RealPhoneHardeningTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val c = inst.targetContext
    private val device = UiDevice.getInstance(inst)
    private val pkg = c.packageName

    private fun shell(cmd: String): String = device.executeShellCommand(cmd).also { Log.i(TAG, "$ $cmd\n$it") }

    private fun skipUnless(ok: Boolean, why: String) {
        if (!ok) Log.w(TAG, "SKIPPED: $why")
        assumeTrue(why, ok)
    }

    @Before
    fun setUp() {
        skipUnless(Build.VERSION.SDK_INT >= ANDROID_17, "needs Android 17 (API 37+), phone has API ${Build.VERSION.SDK_INT}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) shell("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        shell("appops set $pkg USE_FULL_SCREEN_INTENT allow")
        shell("appops set $pkg SYSTEM_ALERT_WINDOW allow")
        shell("appops set $pkg SCHEDULE_EXACT_ALARM allow")
        shell("cmd deviceidle whitelist +$pkg")
    }

    private fun hardeningSupported() = shell("cmd audio help").contains("set-enable-hardening")

    @Test
    fun ringIsNotMutedWithHardeningEnable() = withHardening("enable")

    @Test
    fun ringIsNotMutedWithHardeningThrow() = withHardening("throw")

    private fun withHardening(mode: String) {
        skipUnless(hardeningSupported(), "this phone's audio service has no set-enable-hardening shell command")
        val set = shell("cmd audio set-enable-hardening $mode")
        Log.i(TAG, "hardening $mode: $set; dump: ${hardeningLines().joinToString(" | ")}")

        // 1. Background path: an alarm-clock alarm 2 min ahead with the app in the background and the screen off.
        val t = LocalDateTime.now().withSecond(0).withNano(0).plusMinutes(2)
        runBlocking {
            val a = Alarm(hour = t.hour, minute = t.minute, label = "hardening $mode")
            AlarmScheduler(c).schedule(a.copy(id = AppDatabase.get(c).alarmDao().upsert(a)))
        }
        sleepScreen()
        assertRingsWithSound("background ($mode)", BACKGROUND_WAIT_MS)
        stopRing()

        // 2. Boot-resume path: what rescheduleAll runs after a reboot with an unsolved ring on disk.
        UnsolvedRing.save(
            c,
            Intent().putExtra(AlarmScheduler.EXTRA_ID, 1L)
                .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, System.currentTimeMillis() - 30_000L)
                .putExtra(AlarmScheduler.EXTRA_LABEL, "resume $mode")
        )
        sleepScreen()
        assertTrue("resume started", UnsolvedRing.resume(c, "boot (hardening test $mode)"))
        assertRingsWithSound("boot resume ($mode)", RESUME_WAIT_MS)
    }

    private fun sleepScreen() {
        device.pressHome()
        device.sleep()
    }

    private fun assertRingsWithSound(path: String, waitMs: Long) {
        val deadline = System.currentTimeMillis() + waitMs
        while (!RingState.ringing.value && System.currentTimeMillis() < deadline) Thread.sleep(1_000)
        assertTrue("$path: alarm rang", RingState.ringing.value)
        Thread.sleep(SOUND_SETTLE_MS)
        val players = alarmPlayers()
        Log.i(TAG, "$path players: $players; hardening: ${hardeningLines()}")
        assertTrue("$path: an alarm player of Sunrex is started (dumpsys audio)", players.isNotEmpty())
        assertTrue("$path: player not muted: $players", players.all { !MUTED.containsMatchIn(it) })
        assertTrue("$path: no hardening entry names Sunrex: ${hardeningLines()}", hardeningLines().none { it.contains(pkg) })
    }

    /** Started USAGE_ALARM players of this app's uid. */
    private fun alarmPlayers(): List<String> = shell("dumpsys audio").lines().filter {
        it.contains("state:started") && (it.contains("USAGE_ALARM") || it.contains("usage=4 ")) && it.contains("${Process.myUid()}")
    }

    private fun hardeningLines() = shell("dumpsys audio").lines().filter { it.contains("harden", ignoreCase = true) }.take(HARDENING_LINES)

    /**
     * RELIABILITY 51: the limiter kills the ring process, and this test runs inside that process, so the kill itself
     * and the ring guard's recovery can't be watched from here (the e2e `memlimit` scenario does it with adb). What a
     * phone can tell us from inside: whether the limiter is on, and how much the ringing process uses.
     */
    @Test
    fun memoryLimiterStatusWhileRinging() {
        val status = shell("am memory-limiter status")
        skipUnless(!status.contains("Unknown command", ignoreCase = true) && status.isNotBlank(), "no am memory-limiter on this phone")
        val t = LocalDateTime.now().withSecond(0).withNano(0).plusMinutes(2)
        runBlocking {
            val a = Alarm(hour = t.hour, minute = t.minute, label = "limiter")
            AlarmScheduler(c).schedule(a.copy(id = AppDatabase.get(c).alarmDao().upsert(a)))
        }
        sleepScreen()
        val deadline = System.currentTimeMillis() + BACKGROUND_WAIT_MS
        while (!RingState.ringing.value && System.currentTimeMillis() < deadline) Thread.sleep(1_000)
        assertTrue("alarm rang", RingState.ringing.value)
        val mem = android.os.Debug.MemoryInfo().also { android.os.Debug.getMemoryInfo(it) }
        val now = shell("am memory-limiter status").replace('\n', '|')
        Log.i(TAG, "limiter while ringing: $now; PSS ${mem.totalPss / KB} MB, swappable ${mem.totalSwappablePss / KB} MB")
        skipUnless(!status.contains("disabled", ignoreCase = true), "memory limiter is disabled on this phone (status logged)")
    }

    private fun stopRing() {
        RingState.dismissing = true
        RingService.stop(c)
        UnsolvedRing.clear(c)
        val deadline = System.currentTimeMillis() + STOP_WAIT_MS
        while (RingState.ringing.value && System.currentTimeMillis() < deadline) Thread.sleep(200)
        RingState.dismissing = false
    }

    @After
    fun cleanUp() {
        if (Build.VERSION.SDK_INT >= ANDROID_17) runCatching { shell("cmd audio set-enable-hardening disable") }
        stopRing()
        runBlocking {
            AppDatabase.get(c).alarmDao().getAll().forEach {
                AlarmScheduler(c).cancel(it.id)
                AppDatabase.get(c).alarmDao().delete(it)
            }
        }
        device.wakeUp()
    }

    private companion object {
        const val TAG = "SunrexRealPhone"
        const val ANDROID_17 = 37
        const val BACKGROUND_WAIT_MS = 4 * 60_000L
        const val RESUME_WAIT_MS = 30_000L
        const val SOUND_SETTLE_MS = 3_000L
        const val STOP_WAIT_MS = 5_000L
        const val HARDENING_LINES = 10
        const val KB = 1024
        val MUTED = Regex("mutedState:(?!none)\\S")
    }
}
