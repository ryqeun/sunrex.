package com.runes.sunrex.alarm

import android.content.Context
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** S1: a ring whose screen never showed (with the display on) raises the banner; a later shown ring clears it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScreenCheckTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val power get() = shadowOf(context.getSystemService(PowerManager::class.java))

    @Before fun reset() {
        ScreenCheck.shownFor = -1
        DeviceStorage.prefs(context, "screen_check").edit().clear().commit()
    }

    @Test
    fun missingScreenIsBlockedAndLogged() {
        ScreenCheck.judge(context, 1, "screen off, locked", test = true)
        assertTrue(ScreenCheck.blocked(context))
        assertTrue(ScreenCheck.last(context)!!.contains("blocked by phone"))
        assertTrue(EventLog.read(context).contains("Last screen check:"))
    }

    @Test
    fun screenBehindADarkDisplayDoesNotCount() {
        power.setIsInteractive(false)
        ScreenCheck.seen(context, 2, System.currentTimeMillis())
        ScreenCheck.judge(context, 2, "screen off, locked", test = false)
        assertTrue(ScreenCheck.blocked(context))
    }

    @Test
    fun shownScreenClearsTheBanner() {
        ScreenCheck.judge(context, 3, "screen off, locked", test = false)
        power.setIsInteractive(true)
        ScreenCheck.seen(context, 4, System.currentTimeMillis() - 1200)
        ScreenCheck.judge(context, 4, "screen off, locked", test = false)
        assertFalse(ScreenCheck.blocked(context))
        assertTrue(ScreenCheck.last(context)!!.contains("OK: ring screen shown"))
    }
}
