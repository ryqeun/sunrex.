package com.runes.sunrex.alarm

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteFullException
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import java.io.File
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

/** B2: a full disk or broken database must never stop the alarm from ringing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiskFailureTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val log = LogSince(context) // only this test's lines (EventLog is process-wide)
    private val logFile get() = File(DeviceStorage.context(context).filesDir, "events.log")
    private val crashes = mutableListOf<Throwable>()
    private val original = Thread.getDefaultUncaughtExceptionHandler()

    @Before fun setUp() {
        AppDatabase.reset()
        RingState.ringing.value = false
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(1000, 0) }
        Thread.setDefaultUncaughtExceptionHandler { _, e -> crashes += e }
    }

    @After fun tearDown() {
        AppDatabase.failForTest = null
        AppDatabase.reset()
        Thread.setDefaultUncaughtExceptionHandler(original)
        if (logFile.isDirectory) logFile.deleteRecursively()
    }

    private fun ring(id: Long) = Intent(context, RingService::class.java)
        .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, System.currentTimeMillis())
        .putExtra(AlarmScheduler.EXTRA_LABEL, "disk")

    private fun waitFor(what: String, cond: () -> Boolean) {
        repeat(100) {
            if (cond()) return
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
        throw AssertionError("timed out: $what")
    }

    @Test
    fun ringsAndReArmsFromSnapshotWhenTheDatabaseThrows() {
        AlarmScheduler(context).schedule(Alarm(id = 7, hour = 7, minute = 0, days = 127, label = "disk"))
        AppDatabase.failForTest = SQLiteFullException("database or disk is full")

        val service = Robolectric.buildService(RingService::class.java, ring(7)).create().startCommand(0, 1).get()

        assertTrue("still rings", RingState.ringing.value)
        waitFor("snapshot re-arm logged") { log.has("re-arming #7 from the snapshot") }
        assertTrue(crashes.toString(), crashes.isEmpty())
        service.onDestroy()
    }

    @Test
    fun ringsWhenTheLogCannotBeWritten() {
        freshEventLogFile() // break the file EventLog really writes to (it kept an earlier test's file before)
        EventLog.addNow(context, "before the break")
        assertTrue("EventLog writes to this test's file", logFile.readText().contains("before the break"))
        logFile.delete()
        logFile.mkdirs() // appending to a directory throws, like a full disk
        EventLog.add(context, "this write fails quietly")

        val service = Robolectric.buildService(RingService::class.java, ring(8)).create().startCommand(0, 1).get()

        assertTrue("still rings", RingState.ringing.value)
        assertTrue(crashes.toString(), crashes.isEmpty())
        service.onDestroy()
    }
}
