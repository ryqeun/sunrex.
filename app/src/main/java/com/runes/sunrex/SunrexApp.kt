package com.runes.sunrex

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import com.runes.sunrex.alarm.CrashLog
import com.runes.sunrex.alarm.DeviceStorage

class SunrexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this) // first, so even a crash in the lines below is recorded
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) strictMode()
        // Synchronous on purpose: receivers in this process must never see half-moved alarm data.
        // After the one-time move this is a single tiny prefs read.
        DeviceStorage.migrate(this)
        // Warm up the prefs the UI and ring path read, off the main thread.
        Thread {
            listOf("scheduler", "ring_log", "exit_log", "mission").forEach { DeviceStorage.prefs(this, it).all }
            if (DeviceStorage.isUnlocked(this)) listOf("setup", "first_run").forEach { getSharedPreferences(it, MODE_PRIVATE).all }
        }.start()
    }

    /** Debug builds only, log-only (this debug APK is what the owner uses every morning: never crash it). */
    private fun strictMode() {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build())
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().detectLeakedRegistrationObjects().detectActivityLeaks()
                .penaltyLog().build()
        )
    }
}
