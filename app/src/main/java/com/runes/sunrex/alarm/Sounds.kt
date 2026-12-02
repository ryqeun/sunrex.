package com.runes.sunrex.alarm

import com.runes.sunrex.R

/** Alarm sounds. Built-ins ship in the APK so they always play; anything else is a phone ringtone URI. */
object Sounds {
    data class BuiltIn(val id: String, val name: String, val res: Int)

    val BUILT_IN = listOf(
        BuiltIn("builtin:beeps", "Sunrex beeps", R.raw.sunrex_alarm),
        BuiltIn("builtin:siren", "Siren", R.raw.sunrex_siren),
        BuiltIn("builtin:chimes", "Rising chimes", R.raw.sunrex_chimes),
    )
    val DEFAULT = BUILT_IN.first()

    fun builtIn(id: String?) = BUILT_IN.firstOrNull { it.id == id }
}
