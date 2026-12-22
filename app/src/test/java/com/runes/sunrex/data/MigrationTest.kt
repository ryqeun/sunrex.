package com.runes.sunrex.data

import android.app.AlarmManager
import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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

/** The alarms table as version 3 stored it (v2 + snooze and skip). */
@Entity(tableName = "alarms")
data class AlarmV3(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val days: Int,
    val label: String,
    val enabled: Boolean,
    val sound: String,
    val snoozeCount: Int,
    val snoozeMinutes: Int,
    val skipAt: Long
)

@Dao interface AlarmV3Dao {
    @Insert fun insert(a: AlarmV3)
}

@Database(entities = [AlarmV3::class], version = 3, exportSchema = true)
abstract class DbV3 : RoomDatabase() {
    abstract fun dao(): AlarmV3Dao
}

/** The alarms table as version 4 stored it (v3 + mission). */
@Entity(tableName = "alarms")
data class AlarmV4(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val days: Int,
    val label: String,
    val enabled: Boolean,
    val sound: String,
    val snoozeCount: Int,
    val snoozeMinutes: Int,
    val skipAt: Long,
    val mission: String,
    val level: Int,
    val stillUp: Boolean
)

@Dao interface AlarmV4Dao {
    @Insert fun insert(a: AlarmV4)
}

@Database(entities = [AlarmV4::class], version = 4, exportSchema = true)
abstract class DbV4 : RoomDatabase() {
    abstract fun dao(): AlarmV4Dao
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

    @Test
    fun v3AlarmsKeepEverythingAndGetTheNormalSums() = runBlocking {
        val old = Room.databaseBuilder(context, DbV3::class.java, "sunrex.db").allowMainThreadQueries().build()
        old.dao().insert(AlarmV3(0, 6, 30, 0b0011111, "Gym", true, "builtin:siren", 2, 10, 1_800_000_000_000L))
        old.close()
        val a = AppDatabase.get(context).alarmDao().getAll().single()
        assertEquals(Alarm(a.id, 6, 30, 0b0011111, "Gym", true, "builtin:siren", 2, 10, 1_800_000_000_000L, "math", 1, true), a)
    }

    @Test
    fun v4AlarmsKeepTheirMissionVibrateAndAreNotPaused() = runBlocking {
        val old = Room.databaseBuilder(context, DbV4::class.java, "sunrex.db").allowMainThreadQueries().build()
        old.dao().insert(AlarmV4(0, 6, 30, 0b0011111, "Gym", true, "builtin:siren", 2, 10, 0, "shake", 2, false))
        old.close()
        val a = AppDatabase.get(context).alarmDao().getAll().single()
        assertEquals(Alarm(a.id, 6, 30, 0b0011111, "Gym", true, "builtin:siren", 2, 10, 0, "shake", 2, false, true, false, 0), a)
    }

    /**
     * CORE-35: the chain covers every version that ever shipped. Each version below the current one needs its
     * exported schema from a test database here (DbV1, DbV2, ...: the table exactly as that version stored it, used
     * by the tests above), and the current one is the app's own. A new version without one fails here.
     */
    @Test
    fun everyPublishedVersionHasAnExportedSchemaAndATestDatabase() {
        val dir = listOf(File("schemas"), File("app/schemas")).first { it.isDirectory }
        val byVersion = dir.walkTopDown().filter { it.isFile && it.extension == "json" }
            .groupBy({ it.nameWithoutExtension.toInt() }, { it.parentFile!!.name })
        assertEquals((1..AppDatabase.VERSION).toList(), byVersion.keys.sorted())
        assertEquals(listOf(AppDatabase::class.java.name), byVersion[AppDatabase.VERSION])
        for (v in 1 until AppDatabase.VERSION) {
            assertEquals("test database for v$v", listOf("com.runes.sunrex.data.DbV$v"), byVersion[v])
        }
    }

    /**
     * CORE-35: a backup made by an older app (v1 database) restored over the current, open database: the restore
     * agent re-opens it, migrates it with every field kept, and arms it without the app being opened.
     */
    @Test
    fun oldBackupRestoredOverAnOpenDatabaseIsMigratedAndArmed() = runBlocking {
        val old = Room.databaseBuilder(context, DbV1::class.java, "old.db").allowMainThreadQueries().build()
        old.dao().insert(AlarmV1(hour = 6, minute = 15, days = 0b1000001, label = "Old phone ☀", enabled = true))
        old.dao().insert(AlarmV1(hour = 22, minute = 0, days = 0, label = "off", enabled = false))
        old.close()
        AppDatabase.get(context).alarmDao().upsert(Alarm(hour = 9, minute = 0, label = "this phone"))
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        assertTrue(alarms.scheduledAlarms.isEmpty())

        // What Auto Backup does: the restored file replaces the database while the app's copy is still open.
        context.getDatabasePath("old.db").copyTo(context.getDatabasePath("sunrex.db"), overwrite = true)
        File(context.getDatabasePath("sunrex.db").path + "-journal").delete()
        Robolectric.buildBackupAgent(RestoreAgent::class.java).create().get().onRestoreFinished()

        val restored = AppDatabase.get(context).alarmDao().getAll().sortedBy { it.id }
        assertEquals(listOf("Old phone ☀", "off"), restored.map { it.label })
        assertEquals(listOf(6 to 15, 22 to 0), restored.map { it.hour to it.minute })
        assertEquals(listOf(0b1000001, 0), restored.map { it.days })
        assertEquals(listOf(true, false), restored.map { it.enabled })
        assertEquals(listOf("builtin:beeps", "builtin:beeps"), restored.map { it.sound })
        assertTrue("restored alarm not armed", alarms.scheduledAlarms.isNotEmpty())
    }
}
