package com.runes.sunrex.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Alarm::class], version = AppDatabase.VERSION, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao

    companion object {
        const val VERSION = 3
        private const val NAME = "sunrex.db"

        @Volatile private var instance: AppDatabase? = null

        /** Tests only: make every [get] throw this, like a full disk or a corrupt file. */
        @Volatile internal var failForTest: Exception? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN sound TEXT NOT NULL DEFAULT 'builtin:beeps'")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN snoozeCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN snoozeMinutes INTEGER NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE alarms ADD COLUMN skipAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Forget the open instance so the next [get] re-opens (and migrates) the file: after a restore, and in tests. */
        fun reset() {
            instance?.close()
            instance = null
        }

        // No destructive fallback, ever: a failed migration restores the pre-migration copy and throws.
        fun get(context: Context): AppDatabase = failForTest?.let { throw it } ?: instance ?: synchronized(this) {
            instance ?: run {
                val db = Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .setJournalMode(JournalMode.TRUNCATE) // one self-contained file: safe to copy and back up
                    .build()
                DbSafety.openSafely(context.getDatabasePath(NAME), VERSION, open = { db.openHelper.writableDatabase }, onFail = { db.close() })
                db.also { instance = it }
            }
        }
    }
}
