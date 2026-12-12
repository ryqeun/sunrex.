package com.runes.sunrex.data

import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File

/** Copy the database before a migration; put the copy back if opening (migrating) fails. */
object DbSafety {
    private val SIDE_FILES = listOf("-journal", "-wal", "-shm")

    /**
     * Schema version of the file on disk, or -1 if there is no database yet. Opened read-write (never created): a
     * migration killed midway leaves a hot rollback journal, which only a writer can roll back. A read-only open of
     * that file fails every time (SQLITE_READONLY_ROLLBACK), so the database would never open again (L2).
     */
    fun onDiskVersion(db: File): Int = if (!db.exists()) -1 else SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.version }

    fun <T> openSafely(db: File, targetVersion: Int, open: () -> T, onFail: () -> Unit = {}): T {
        val version = onDiskVersion(db)
        val migrating = version in 1 until targetVersion
        if (migrating) backup(db, version)
        return try {
            open()
        } catch (e: Exception) {
            onFail()
            if (migrating) {
                restore(db, version)
                Log.e("Sunrex", "migration $version -> $targetVersion failed; database restored", e)
            }
            throw e
        }
    }

    private fun bak(f: File, version: Int) = File(f.path + ".v$version.bak")

    private fun backup(db: File, version: Int) {
        db.parentFile?.listFiles { f -> f.name.startsWith(db.name) && f.name.endsWith(".bak") }?.forEach { it.delete() }
        (listOf(db) + SIDE_FILES.map { File(db.path + it) }).filter { it.exists() }.forEach { it.copyTo(bak(it, version), overwrite = true) }
    }

    private fun restore(db: File, version: Int) {
        (listOf(db) + SIDE_FILES.map { File(db.path + it) }).forEach { f ->
            val b = bak(f, version)
            if (b.exists()) b.copyTo(f, overwrite = true) else f.delete() // drop journals the failed attempt left behind
        }
    }
}
