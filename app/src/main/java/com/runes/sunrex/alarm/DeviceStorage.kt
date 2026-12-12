package com.runes.sunrex.alarm

import android.content.Context
import android.os.UserManager
import java.io.File

/**
 * Storage the alarm path can use before the first unlock after a reboot (direct boot).
 * Credential storage (Room, normal prefs) stays locked until then, so ringing must not depend on it.
 */
object DeviceStorage {
    fun context(c: Context): Context = c.createDeviceProtectedStorageContext()
    fun prefs(c: Context, name: String): android.content.SharedPreferences = TolerantPrefs(context(c).getSharedPreferences(name, Context.MODE_PRIVATE))
    fun isUnlocked(c: Context) = c.getSystemService(UserManager::class.java).isUserUnlocked

    private val MOVED_PREFS = listOf("scheduler", "ring_log", "exit_log")

    /** One-time move of alarm-path data out of credential storage (older versions kept it there). */
    fun migrate(c: Context) {
        if (!isUnlocked(c)) return
        val dp = context(c)
        val flag = dp.getSharedPreferences("storage", Context.MODE_PRIVATE)
        if (flag.getBoolean("moved", false)) return
        MOVED_PREFS.forEach { dp.moveSharedPreferencesFrom(c, it) }
        val oldLog = File(c.filesDir, "events.log")
        if (oldLog.exists()) {
            val newLog = File(dp.filesDir, "events.log")
            if (!newLog.exists()) oldLog.copyTo(newLog)
            oldLog.delete()
        }
        flag.edit().putBoolean("moved", true).apply()
    }
}
