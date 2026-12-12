package com.runes.sunrex.alarm

import android.content.SharedPreferences

/**
 * L5 (CORE-33): alarm-path prefs whose values may have been garbled (a value of the wrong type). A read of such a value
 * gives the default instead of throwing, so one damaged entry never stops the others from being armed or rung.
 */
class TolerantPrefs(private val p: SharedPreferences) : SharedPreferences by p {
    private inline fun <T> read(def: T, get: () -> T): T = try {
        get()
    } catch (_: ClassCastException) {
        def
    }

    override fun getString(key: String?, defValue: String?): String? = read(defValue) { p.getString(key, defValue) }
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = read(defValues) { p.getStringSet(key, defValues) }
    override fun getInt(key: String?, defValue: Int): Int = read(defValue) { p.getInt(key, defValue) }
    override fun getLong(key: String?, defValue: Long): Long = read(defValue) { p.getLong(key, defValue) }
    override fun getFloat(key: String?, defValue: Float): Float = read(defValue) { p.getFloat(key, defValue) }
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = read(defValue) { p.getBoolean(key, defValue) }
}
