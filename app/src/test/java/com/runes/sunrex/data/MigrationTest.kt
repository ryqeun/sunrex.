package com.runes.sunrex.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The alarms table exactly as version 1 of the app stored it. */
@Entity(tableName = "alarms")
data class AlarmV1(@PrimaryKey(autoGenerate = true) val id: Long = 0, val hour: Int, val minute: Int, val days: Int, val label: String, val enabled: Boolean)

@Dao interface AlarmV1Dao {
    @Insert fun insert(a: AlarmV1)
}

@Database(entities = [AlarmV1::class], version = 1, exportSchema = true) // exported: schema of v1 for MigrationTestHelper
abstract class DbV1 : RoomDatabase() {
    abstract fun dao(): AlarmV1Dao
}

/** The alarms table as version 2 stored it (v1 + sound). */
@Entity(tableName = "alarms")
data class AlarmV2(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val days: Int,
    val label: String,
    val enabled: Boolean,
    val sound: String
)

@Dao interface AlarmV2Dao {
    @Insert fun insert(a: AlarmV2)
}

@Database(entities = [AlarmV2::class], version = 2, exportSchema = true)
abstract class DbV2 : RoomDatabase() {
    abstract fun dao(): AlarmV2Dao
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
    }

    @After fun close() = AppDatabase.reset()

    @Test
    fun v1AlarmsSurviveEveryUpgradeWithAllFields() = runBlocking {
        val old = Room.databaseBuilder(context, DbV1::class.java, "sunrex.db").allowMainThreadQueries().build()
        old.dao().insert(AlarmV1(hour = 7, minute = 0, days = 0b0011111, label = "Work", enabled = true))
        old.dao().insert(AlarmV1(hour = 23, minute = 45, days = 0, label = "", enabled = false))
        old.close()

        val alarms = AppDatabase.get(context).alarmDao().getAll().sortedBy { it.id }
        assertEquals(2, alarms.size)
        with(alarms[0]) {
            assertEquals(listOf(7, 0, 0b0011111), listOf(hour, minute, days))
            assertEquals("Work", label)
            assertEquals(true, enabled)
            assertEquals("builtin:beeps", sound) // added in v2 with a safe default
        }
        with(alarms[1]) {
            assertEquals(listOf(23, 45, 0), listOf(hour, minute, days))
            assertEquals("", label)
            assertEquals(false, enabled)
            assertEquals(0, snoozeCount)
            assertEquals(5, snoozeMinutes)
            assertEquals(0L, skipAt) // v3 defaults
        }
    }

    @Test
    fun v2SoundsSurviveV3AndSnoozeStartsOff() = runBlocking {
        val old = Room.databaseBuilder(context, DbV2::class.java, "sunrex.db").allowMainThreadQueries().build()
        old.dao().insert(AlarmV2(hour = 6, minute = 30, days = 0b1100000, label = "Gym", enabled = true, sound = "builtin:siren"))
        old.dao().insert(AlarmV2(hour = 8, minute = 15, days = 0, label = "", enabled = true, sound = "content://media/internal/audio/media/42"))
        old.close()

        val alarms = AppDatabase.get(context).alarmDao().getAll().sortedBy { it.id }
        assertEquals(2, alarms.size)
        assertEquals(listOf("builtin:siren", "content://media/internal/audio/media/42"), alarms.map { it.sound })
        assertEquals(listOf("Gym", ""), alarms.map { it.label })
        assertEquals(listOf(6 to 30, 8 to 15), alarms.map { it.hour to it.minute })
        alarms.forEach {
            assertEquals(0, it.snoozeCount)
            assertEquals(5, it.snoozeMinutes)
            assertEquals(0L, it.skipAt)
        }
    }
}
