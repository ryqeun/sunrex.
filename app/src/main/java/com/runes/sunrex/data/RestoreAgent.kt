package com.runes.sunrex.data

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.os.ParcelFileDescriptor
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.EventLog
import kotlinx.coroutines.runBlocking

/**
 * Auto Backup does the copying (fullBackupOnly). This agent only exists for [onRestoreFinished]:
 * restored alarms must be armed right away, not when the user next opens the app.
 */
class RestoreAgent : BackupAgent() {
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    override fun onRestoreFinished() {
        AppDatabase.reset() // the restored file replaced whatever was open
        runBlocking { AlarmScheduler(this@RestoreAgent).rescheduleAll(detectKill = false, cause = "RESTORE") }
        EventLog.add(this, "restored from backup: alarms re-armed")
    }
}
