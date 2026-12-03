package com.runes.sunrex.alarm

import android.content.Context

/**
 * Sums already solved for the ring that is going on, kept on disk so they survive the app being killed
 * mid-mission (saved UI state alone can't: the ring screen may come back as a brand-new screen).
 */
object MissionProgress {
    private fun prefs(c: Context) = DeviceStorage.prefs(c, "mission") // readable before first unlock

    /** One ring = one alarm id at one due time. */
    fun key(id: Long, dueAt: Long) = "$id:$dueAt"

    fun load(c: Context, key: String): Int = prefs(c).takeIf { it.getString("key", null) == key }?.getInt("solved", 0) ?: 0

    fun save(c: Context, key: String, solved: Int) = prefs(c).edit().putString("key", key).putInt("solved", solved).apply()
}
