package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.AppDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** L5 (CORE-32/33): a damaged device-protected snapshot still re-arms every entry it can read. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FaultInjectionTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = DeviceStorage.prefs(context, AlarmScheduler.PREFS)
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val now = System.currentTimeMillis()
    private val mark = "test start " + java.util.UUID.randomUUID()

    @Before fun setUp() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        prefs.edit().clear().commit()
        WallClock.source = { now }
        EventLog.addNow(context, mark)
    }

    @After fun tearDown() {
        WallClock.source = System::currentTimeMillis
        AppDatabase.reset()
    }

    private fun count(text: String) = EventLog.read(context).substringAfter(mark, "").split(text).size - 1
    private fun ring(id: Long) = am.scheduledAlarms.filter {
        val i = shadowOf(it.operation).savedIntent
        i.action == AlarmReceiver.ACTION_RING && i.getLongExtra(AlarmScheduler.EXTRA_ID, 0) == id
    }

    /** Snoozes: saved rings that only the snapshot knows (an alarm id not in the database is a leftover). */
    private fun s(id: Long) = AlarmScheduler.snoozeId(id)

    /** Wrong types where a value was garbled: the readable entries ring at their time, the rest is logged. */
    private fun damage() {
        prefs.edit()
            .putString("at_${s(5)}", "garbage") // time unreadable
            .putLong("at_${s(7)}", now + 3_600_000).putLong("label_${s(7)}", 99) // label unreadable
            .putLong("at_${s(8)}", now + 7_200_000).putString("snz_${s(8)}", "%%%;;") // snooze rule unreadable
            .putLong("at_${s(9)}", now + 1_800_000).putInt("sound_${s(9)}", 3) // sound unreadable
            .putString("wake_check_at", "x") // "Still up?" time unreadable
            .commit()
    }

    @Test
    fun aGarbledSnapshotStillReArmsWhatItCanWhileLocked() {
        damage()
        AlarmScheduler(context).rearmFromSnapshot()
        assertEquals(now + 3_600_000, ring(s(7)).single().triggerAtTime)
        assertEquals(now + 7_200_000, ring(s(8)).single().triggerAtTime)
        assertEquals(now + 1_800_000, ring(s(9)).single().triggerAtTime)
        assertTrue(ring(s(5)).isEmpty())
        assertEquals(1, count("snapshot entry ${s(5)} unreadable"))
        assertEquals(1, count("wake check time unreadable"))
        assertEquals(1, count("phone still locked: re-armed 3 alarm(s) from snapshot"))
    }

    @Test
    fun aGarbledSnapshotStillReArmsWhatItCanAfterAnUnlock() = kotlinx.coroutines.runBlocking<Unit> {
        damage()
        AlarmScheduler(context).rescheduleAll(detectKill = false, cause = "test")
        assertEquals(now + 3_600_000, ring(s(7)).single().triggerAtTime)
        assertEquals(now + 7_200_000, ring(s(8)).single().triggerAtTime)
        assertEquals(now + 1_800_000, ring(s(9)).single().triggerAtTime)
    }
}
