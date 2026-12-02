package com.runes.sunrex.alarm

import com.runes.sunrex.R

/** Alarm sounds. Built-ins ship in the APK so they always play; anything else is a phone ringtone URI. */
object Sounds {
    data class BuiltIn(val id: String, @androidx.annotation.StringRes val nameRes: Int, val res: Int)

    val BUILT_IN = listOf(
        BuiltIn("builtin:beeps", R.string.sound_beeps, R.raw.sunrex_alarm),
        BuiltIn("builtin:siren", R.string.sound_siren, R.raw.sunrex_siren),
        BuiltIn("builtin:chimes", R.string.sound_chimes, R.raw.sunrex_chimes),
    )
    val DEFAULT = BUILT_IN.first()

    fun builtIn(id: String?) = BUILT_IN.firstOrNull { it.id == id }

    /**
     * Sounds to try, in order. A phone ringtone can be gone, unreadable, or (before the first unlock
     * after a reboot) on storage that isn't available yet, so the built-in beeps always come last.
     */
    fun plan(chosen: String?, unlocked: Boolean): List<String> {
        val c = chosen?.takeIf { it.isNotBlank() } ?: DEFAULT.id
        val first = if (builtIn(c) == null && !unlocked) null else c
        return listOfNotNull(first, DEFAULT.id).distinct()
    }
}
