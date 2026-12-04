package com.runes.sunrex.alarm

import android.app.AppOpsManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Process

/**
 * S3: the phone maker's own "show on lock screen" and "background pop-ups" switches, read where the phone lets us.
 * Read-only, no permissions; every probe may be missing or refused, so each falls back to "unknown" (the screen
 * check of S1 still catches a blocked screen).
 */
object OemPermissions {
    enum class State { ALLOWED, DENIED, UNKNOWN }

    data class Result(val lockScreen: State, val backgroundPopups: State, val tried: String) {
        val denied get() = lockScreen == State.DENIED || backgroundPopups == State.DENIED
        override fun toString() = "lock screen ${lockScreen.name.lowercase()}, background pop-ups ${backgroundPopups.name.lowercase()} ($tried)"
    }

    /** Brands whose switches [check] knows how to read. */
    val READABLE_BRANDS = setOf("vivo", "iqoo", "xiaomi", "redmi", "poco")

    const val VIVO_AUTHORITY = "com.vivo.permissionmanager.provider.permission"

    // MIUI op numbers as used by the MIUI framework: 10020 = show when locked, 10021 = start activity in the background.
    private const val MIUI_BACKGROUND_START = 10021
    private const val MIUI_SHOW_WHEN_LOCKED = 10020

    fun check(c: Context, brand: String = Build.MANUFACTURER.lowercase()): Result = when (brand) {
        "vivo", "iqoo" -> Result(vivo(c, "control_locked_screen_action"), vivo(c, "start_bg_activity"), "Vivo permission manager")
        "xiaomi", "redmi", "poco" -> Result(miui(c, MIUI_SHOW_WHEN_LOCKED), miui(c, MIUI_BACKGROUND_START), "MIUI app ops")
        else -> Result(State.UNKNOWN, State.UNKNOWN, "no known switches on $brand")
    }

    /** Vivo's permission tables: one row per app, `currentstate` 0 = allowed, 1 = denied. */
    internal fun vivo(c: Context, table: String): State = try {
        c.contentResolver.query(Uri.parse("content://$VIVO_AUTHORITY/$table"), null, "pkgname = ?", arrayOf(c.packageName), null)?.use {
            val col = it.getColumnIndex("currentstate")
            if (col < 0 || !it.moveToFirst()) {
                State.UNKNOWN
            } else if (it.getInt(col) == 0) {
                State.ALLOWED
            } else {
                State.DENIED
            }
        } ?: State.UNKNOWN
    } catch (_: Exception) {
        State.UNKNOWN
    }

    /** MIUI's private app ops (hidden `checkOpNoThrow(int, int, String)`): 0 = allowed. */
    private fun miui(c: Context, op: Int): State = try {
        val ops = c.getSystemService(AppOpsManager::class.java)
        val m = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
        if (m.invoke(ops, op, Process.myUid(), c.packageName) as Int == AppOpsManager.MODE_ALLOWED) State.ALLOWED else State.DENIED
    } catch (_: Throwable) {
        State.UNKNOWN
    }
}
