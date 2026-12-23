package com.runes.sunrex.ui

import com.runes.sunrex.R
import com.runes.sunrex.alarm.PermissionState.Item

/** What went wrong, in the words you'd use for it, and which checks can cause it. */
internal enum class Symptom(val title: Int, val advice: Int, val causes: List<Item>) {
    SILENT(
        R.string.help_silent,
        R.string.help_silent_advice,
        listOf(Item.NOT_KILLED, Item.NOTIFICATIONS, Item.EXACT, Item.BACKGROUND, Item.BATTERY, Item.BRAND_GUIDE, Item.RECENTS_LOCK)
    ),
    DARK(R.string.help_dark, R.string.help_dark_advice, listOf(Item.SCREEN, Item.FULL_SCREEN, Item.MAKER_LOCK, Item.MAKER_POPUPS, Item.OVERLAY)),
    LATE(R.string.help_late, R.string.help_late_advice, listOf(Item.EXACT, Item.BACKGROUND, Item.BATTERY, Item.BRAND_GUIDE)),
    QUIET(R.string.help_quiet, R.string.help_quiet_advice, listOf(Item.DND))
}
