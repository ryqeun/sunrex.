package com.runes.sunrex.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DbSafetyTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val file get() = context.getDatabasePath("sunrex.db")

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
    }

    @After fun close() = AppDatabase.reset()

    private fun makeV1(vararg labels: String) {
        val old = Room.databaseBuilder(context, DbV1::class.java, "sunrex.db").allowMainThreadQueries().build()
        labels.forEach { old.dao().insert(AlarmV1(hour = 7, minute = 0, days = 0, label = it, enabled = true)) }
        old.close()
    }

    private fun rawCount() = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
        db.rawQuery("SELECT COUNT(*) FROM alarms", null).use {
            it.moveToFirst()
            it.getInt(0)
        }
    }

    @Test
    fun failedMigrationRestoresTheOriginalFile() {
        makeV1("a", "b")
        try {
            DbSafety.openSafely(file, AppDatabase.VERSION, open = {
                // A migration that damages the data and then crashes halfway.
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.execSQL("DELETE FROM alarms") }
                throw IllegalStateException("migration blew up")
            })
            fail("should have thrown")
        } catch (_: IllegalStateException) {}
        assertEquals(2, rawCount())
        assertEquals(1, DbSafety.onDiskVersion(file))
    }

    @Test
    fun successfulMigrationKeepsDataAndLeavesABackup() = runBlocking {
        makeV1("a")
        assertEquals(1, AppDatabase.get(context).alarmDao().getAll().size)
        assertEquals(AppDatabase.VERSION, DbSafety.onDiskVersion(file))
        assertTrue(java.io.File(file.path + ".v1.bak").exists())
    }

    @Test
    fun noDatabaseYetMeansNoBackup() = runBlocking {
        AppDatabase.get(context).alarmDao().getAll()
        assertTrue(file.parentFile!!.listFiles()!!.none { it.name.endsWith(".bak") })
    }

    /**
     * L2 (e2e oldapk-db, API 26, run 48963297863): the process was killed in the middle of the migration, leaving a hot
     * rollback journal next to the database. The next start must roll it back, migrate and keep every alarm.
     */
    @Test
    fun aMigrationKilledMidwayIsRolledBackAndRedone() = runBlocking {
        makeV1("a", "b")
        val journal = java.io.File(file.path + "-journal")
        val keptDb = java.io.File(file.path + ".kept")
        val keptJournal = java.io.File(file.path + ".kept-journal")
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.rawQuery("PRAGMA journal_mode=TRUNCATE", null).use { it.moveToFirst() }
            db.execSQL("PRAGMA cache_size=1") // spill to the file mid-transaction, like a real long migration
            db.beginTransaction()
            db.execSQL("DELETE FROM alarms")
            repeat(300) { db.execSQL("INSERT INTO alarms (hour, minute, days, label, enabled) VALUES (1, 1, 0, '${"x".repeat(200)}', 1)") }
            db.execSQL("PRAGMA user_version = 2")
            // The process dies here: the files are what a kill -9 leaves on disk.
            file.copyTo(keptDb, overwrite = true)
            journal.copyTo(keptJournal, overwrite = true)
            db.endTransaction()
        }
        keptDb.copyTo(file, overwrite = true)
        keptJournal.copyTo(journal, overwrite = true)
        assertTrue("a hot journal is left", journal.length() > 0)

        val all = AppDatabase.get(context).alarmDao().getAll()
        assertEquals(listOf("a", "b"), all.map { it.label })
        assertEquals(AppDatabase.VERSION, DbSafety.onDiskVersion(file))
    }
}
