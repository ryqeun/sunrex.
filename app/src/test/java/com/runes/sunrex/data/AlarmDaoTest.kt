package com.runes.sunrex.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** G4: every DAO call round-trips every column (the real file database, as the app opens it). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlarmDaoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao get() = AppDatabase.get(context).alarmDao()

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
    }

    @After fun close() = AppDatabase.reset()

    @Test
    fun allCallsRoundTrip() = runBlocking {
        val base = Alarm(hour = 6, minute = 45, days = 0b0011111, label = "work", enabled = false)
        val full = base.copy(sound = "content://x", snoozeCount = 3, snoozeMinutes = 10, skipAt = 123L)
        val id = dao.upsert(full)
        val late = dao.upsert(Alarm(hour = 22, minute = 5))
        assertEquals(full.copy(id = id), dao.get(id))
        assertTrue(dao.get(id)!!.repeats)
        assertFalse(dao.get(late)!!.repeats)
        assertEquals(listOf(id, late), dao.observeAll().first().map { it.id }) // ordered by time

        dao.upsert(full.copy(id = id, label = "changed")) // same id: updated, not added
        assertEquals("changed", dao.get(id)!!.label)
        assertEquals(2, dao.getAll().size)

        dao.delete(dao.get(late)!!)
        assertNull(dao.get(late))
        assertEquals(listOf("changed"), dao.observeAll().first().map { it.label })
    }
}
