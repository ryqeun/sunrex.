package com.runes.sunrex.alarm

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small on-device log so the owner can copy what happened from Settings (no PC, no adb). */
object EventLog {
    private const val SHOWN_LINES = 300
    private const val FLUSH_MS = 1_000L

    @Volatile private var log: RotatingLog? = null

    // Device-protected storage: writable before the first unlock. Rotates at 64 KB (two files max).
    private fun log(c: Context) = log ?: synchronized(this) {
        log ?: RotatingLog(File(DeviceStorage.context(c).filesDir, "events.log")).also { log = it }
    }

    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()

    fun add(c: Context, msg: String) {
        val line = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date()) + " " + msg
        val log = log(c)
        // Main thread: append in the background (in order). Elsewhere: write now, so nothing is lost on a crash.
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) writer.execute { safeAppend(log, line) } else safeAppend(log, line)
    }

    /** A full or broken disk must never stop an alarm: logging failures are swallowed (logcat keeps a copy). */
    private fun safeAppend(log: RotatingLog, line: String) {
        try {
            log.append(line)
        } catch (e: Exception) {
            android.util.Log.w("Sunrex", "event log write failed ($e): $line")
        }
    }

    /** Writes on the calling thread, whatever it is: for a crash, where the process dies right after. */
    fun addNow(c: Context, msg: String) = safeAppend(log(c), SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date()) + " " + msg)

    /** Waits (max [FLUSH_MS]) for lines queued from the main thread, so a read right after an add sees it. */
    private fun flush() {
        try {
            writer.submit {}.get(FLUSH_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (_: Exception) {}
    }

    fun read(c: Context): String {
        flush()
        return "Score, ${RingStats.summary(c)}\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n${status(c)}\n" +
            permissionLines(c) +
            (CrashLog.last(c)?.let { "Sunrex crashed last time: $it\n" } ?: "") +
            (ScreenCheck.last(c)?.let { "Last screen check: $it\n" } ?: "") +
            log(c).tail(SHOWN_LINES).ifEmpty { listOf("(empty)") }.joinToString("\n")
    }

    /** PERMS-3: one line per item ("Allowed? notifications: allowed"), from the single source of truth. */
    private fun permissionLines(c: Context): String = try {
        PermissionState.read(c).lines().joinToString("") { "Allowed? $it\n" }
    } catch (e: Exception) {
        "Allowed? could not read ($e)\n"
    }

    /** True when Android or the user put Sunrex in the "restricted" battery state: alarms may be held back. */
    fun restricted(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val bucketRestricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            c.getSystemService(UsageStatsManager::class.java).appStandbyBucket == UsageStatsManager.STANDBY_BUCKET_RESTRICTED
        return bucketRestricted || c.getSystemService(ActivityManager::class.java).isBackgroundRestricted
    }

    /** What the phone currently does to Sunrex in the background (what adb would tell us). */
    fun status(c: Context): String {
        val pm = c.getSystemService(PowerManager::class.java)
        val am = c.getSystemService(ActivityManager::class.java)
        val bucket = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            when (val b = c.getSystemService(UsageStatsManager::class.java).appStandbyBucket) {
                5 -> "exempted"
                UsageStatsManager.STANDBY_BUCKET_ACTIVE -> "active"
                UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> "working set"
                UsageStatsManager.STANDBY_BUCKET_FREQUENT -> "frequent"
                UsageStatsManager.STANDBY_BUCKET_RARE -> "rare"
                UsageStatsManager.STANDBY_BUCKET_RESTRICTED -> "RESTRICTED"
                else -> "$b"
            }
        } else {
            "n/a"
        }
        val restricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) am.isBackgroundRestricted else false
        return "battery optimized: ${!pm.isIgnoringBatteryOptimizations(c.packageName)}, " +
            "background restricted: $restricted, standby bucket: $bucket" +
            OemPermissions.check(c).takeIf { it.lockScreen != OemPermissions.State.UNKNOWN || it.backgroundPopups != OemPermissions.State.UNKNOWN }
                ?.let { ", maker switches: $it" }.orEmpty()
    }

    private val EXIT_REASONS = mapOf(
        1 to "exited", 2 to "killed by signal", 3 to "low memory", 4 to "crash", 5 to "native crash", 6 to "ANR",
        7 to "init failure", 8 to "permission change", 9 to "excessive resource use", 10 to "USER REQUESTED (force stop)",
        11 to "USER STOPPED", 12 to "dependency died", 13 to "other", 14 to "freezer", 15 to "package state change",
        16 to "package updated"
    )

    /** Logs why the app's process ended since last time, as recorded by Android itself. */
    fun logExitReasons(c: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val prefs = DeviceStorage.prefs(c, "exit_log")
        val seen = prefs.getLong("last", 0)
        val exits = c.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(c.packageName, 0, 10)
            .filter { it.timestamp > seen }.sortedBy { it.timestamp }
        val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)
        exits.forEach {
            add(
                c,
                "process ended at ${fmt.format(Date(it.timestamp))}: ${EXIT_REASONS[it.reason] ?: it.reason}" +
                    (it.description?.let { d -> " ($d)" } ?: "")
            )
        }
        exits.lastOrNull()?.let { prefs.edit().putLong("last", it.timestamp).apply() }
    }
}
