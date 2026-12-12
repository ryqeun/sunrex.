package com.runes.sunrex

import android.content.Intent
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.RingService
import com.runes.sunrex.alarm.RingState
import com.runes.sunrex.alarm.UnsolvedRing
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * L8: on real phones (Firebase Test Lab; OEMs that stop background apps hard), the two ways a ring comes back:
 * the ring screen returns after the user leaves it while it rings, and a ring cut off before it was solved (as
 * after a force-stop or a reboot) rings again through its alarm-clock alarm when the app starts.
 */
@RunWith(AndroidJUnit4::class)
class RealPhoneComebackTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val c = inst.targetContext
    private val device = UiDevice.getInstance(inst)
    private val pkg = c.packageName

    private fun shell(cmd: String) = device.executeShellCommand(cmd)

    @Before fun setUp() {
        // Like a user who finished setup.
        if (Build.VERSION.SDK_INT >= 33) shell("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        if (Build.VERSION.SDK_INT >= 34) shell("appops set $pkg USE_FULL_SCREEN_INTENT allow")
        shell("appops set $pkg SYSTEM_ALERT_WINDOW allow")
        shell("appops set $pkg SCHEDULE_EXACT_ALARM allow")
        shell("cmd deviceidle whitelist +$pkg")
    }

    private fun waitRinging(ms: Long): Boolean {
        val deadline = System.currentTimeMillis() + ms
        while (!RingState.ringing.value && System.currentTimeMillis() < deadline) Thread.sleep(500)
        return RingState.ringing.value
    }

    private fun ringScreenInFront(ms: Long) = device.wait(Until.hasObject(By.pkg(pkg).depth(0)), ms)

    @Test
    fun ringScreenComesBackAfterGoingHome() {
        AlarmScheduler(c).scheduleTest() // rings in a minute
        device.pressHome()
        assertTrue("test alarm rang", waitRinging(3 * 60_000L))
        assertTrue("ring screen in front", ringScreenInFront(20_000))
        device.pressHome()
        Thread.sleep(1_000)
        // The watchdog brings it back within its 10 s check (full-screen alert, direct start).
        assertTrue("ring screen back after Home", ringScreenInFront(30_000))
        assertTrue("still ringing", RingState.ringing.value)
    }

    @Test
    fun cutOffRingRingsAgainWhenTheAppStarts() {
        val id = runBlocking { AppDatabase.get(c).alarmDao().upsert(Alarm(hour = 7, minute = 0, label = "comeback")) }
        val at = System.currentTimeMillis() - 2 * 60_000L
        // What a ring leaves on disk when its process is stopped before the mission: due 2 min ago, not solved.
        UnsolvedRing.save(
            c,
            Intent(c, RingService::class.java).putExtra(AlarmScheduler.EXTRA_ID, id)
                .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at).putExtra(AlarmScheduler.EXTRA_LABEL, "comeback")
        )
        device.pressHome()
        device.sleep()
        assertTrue("resume armed", UnsolvedRing.resume(c, "real phone test"))
        assertTrue("cut-off ring rang again", waitRinging(60_000L))
        assertTrue("ring screen in front", ringScreenInFront(20_000))
    }

    @After fun cleanUp() {
        RingState.dismissing = true
        RingService.stop(c)
        UnsolvedRing.clear(c)
        runBlocking {
            AppDatabase.get(c).alarmDao().getAll().forEach {
                AlarmScheduler(c).cancel(it.id)
                AppDatabase.get(c).alarmDao().delete(it)
            }
        }
        AlarmScheduler(c).cancel(AlarmScheduler.TEST_ID)
        device.wakeUp()
    }
}
