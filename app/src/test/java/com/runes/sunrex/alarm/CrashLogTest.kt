package com.runes.sunrex.alarm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashLogTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val original = Thread.getDefaultUncaughtExceptionHandler()

    @After fun restore() = Thread.setDefaultUncaughtExceptionHandler(original)

    @Test
    fun crashIsLoggedShownInCopyLogAndPassedOn() {
        DeviceStorage.prefs(context, "crash").edit().clear().commit()
        assertNull(CrashLog.last(context))
        var passedOn: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, e -> passedOn = e }
        CrashLog.install(context)
        val boom = IllegalStateException("boom")
        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), boom)

        assertSame("the crash still reaches Android's handler", boom, passedOn)
        val log = EventLog.read(context)
        assertTrue(log, log.contains("Sunrex crashed last time:") && log.contains("IllegalStateException: boom"))
        assertTrue(log, log.contains("CRASH on thread") && log.contains("CrashLogTest"))
    }
}
