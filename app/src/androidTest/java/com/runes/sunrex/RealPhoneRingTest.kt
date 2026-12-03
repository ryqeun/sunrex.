package com.runes.sunrex

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.RingService
import com.runes.sunrex.alarm.RingState
import com.runes.sunrex.alarm.ScreenCheck
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * G3: on a real phone (Firebase Test Lab), an alarm set ~1 minute ahead with the screen off must ring and bring
 * up the ring screen with the display on. Permissions are set like a user who finished setup.
 */
@RunWith(AndroidJUnit4::class)
class RealPhoneRingTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val c = inst.targetContext
    private val device = UiDevice.getInstance(inst)
    private val pkg = c.packageName

    private fun shell(cmd: String) = device.executeShellCommand(cmd)

    @Test
    fun ringsWithTheScreenOff() {
        if (Build.VERSION.SDK_INT >= 33) shell("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        if (Build.VERSION.SDK_INT >= 34) shell("appops set $pkg USE_FULL_SCREEN_INTENT allow")
        shell("appops set $pkg SYSTEM_ALERT_WINDOW allow")
        shell("appops set $pkg SCHEDULE_EXACT_ALARM allow")
        shell("cmd deviceidle whitelist +$pkg")

        val t = LocalDateTime.now().withSecond(0).withNano(0).plusMinutes(2)
        runBlocking {
            val a = Alarm(hour = t.hour, minute = t.minute, label = "real phone")
            AlarmScheduler(c).schedule(a.copy(id = AppDatabase.get(c).alarmDao().upsert(a)))
        }
        device.pressHome()
        device.sleep() // display off (and locked if the phone has a lock screen)

        val deadline = System.currentTimeMillis() + 4 * 60_000L
        while (!RingState.ringing.value && System.currentTimeMillis() < deadline) Thread.sleep(1_000)
        assertTrue("alarm rang", RingState.ringing.value)
        assertTrue("ring screen in front", device.wait(Until.hasObject(By.pkg(pkg).depth(0)), 20_000))
        Thread.sleep(ScreenCheck.TIMEOUT_MS + 2_000) // the app's own screen check: shown with the display on
        assertFalse("ring screen not hidden by the phone: ${ScreenCheck.last(c)}", ScreenCheck.blocked(c))
    }

    @After fun cleanUp() {
        RingState.dismissing = true
        RingService.stop(c)
        runBlocking {
            AppDatabase.get(c).alarmDao().getAll().forEach {
                AlarmScheduler(c).cancel(it.id)
                AppDatabase.get(c).alarmDao().delete(it)
            }
        }
        device.wakeUp()
    }
}
