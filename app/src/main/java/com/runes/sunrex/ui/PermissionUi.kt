package com.runes.sunrex.ui

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import com.runes.sunrex.R
import com.runes.sunrex.alarm.PermissionState
import com.runes.sunrex.alarm.PermissionState.Item
import com.runes.sunrex.alarm.PermissionState.Snapshot
import com.runes.sunrex.alarm.PermissionState.Status

/**
 * LITE (2026-12-18): items only phones that kill apps or hide alarm screens need. On every other phone
 * `setAlarmClock()` already leaves Doze and the full-screen alert shows the mission, so these are optional extra safety:
 * listed in Settings, but no setup page, no banner and no sweating dino.
 */
val EXTRA_ON_STOCK = setOf(Item.OVERLAY, Item.BATTERY)

/** A phone from a maker known to force-stop apps or hide alarm screens (the brands with a recents lock). */
fun strictPhone(brand: String = Build.MANUFACTURER.lowercase()) = brand in PermissionState.RECENTS_LOCK_BRANDS

/** Without this item, alarms may fail on this phone. */
fun needed(item: Item, strict: Boolean = strictPhone()) = strict || item !in EXTRA_ON_STOCK

/** PERMS-2: which setup steps still need asking, and the user's remembered skips. */
object SetupFlow {
    private const val PREFS = "setup_flow"
    private const val SKIPPED = "skipped"

    /** Missing items with a setup page that the user hasn't skipped, in the order they matter. */
    fun pending(s: Snapshot, skipped: Set<Item>, strict: Boolean = strictPhone()): List<Item> =
        Item.entries.filter { it.step && s[it] == Status.MISSING && it !in skipped && needed(it, strict) }

    /** Skips stay until the item is allowed: allowed items are dropped, so a later revoke asks again. */
    fun forgetAllowed(skipped: Set<Item>, s: Snapshot): Set<Item> = skipped.filterTo(mutableSetOf()) { s[it] != Status.ALLOWED }

    fun skipped(c: Context): Set<Item> = prefs(c).getStringSet(SKIPPED, emptySet()).orEmpty()
        .mapNotNullTo(mutableSetOf()) { n -> Item.entries.firstOrNull { it.name == n } }

    fun saveSkipped(c: Context, items: Set<Item>) {
        prefs(c).edit().putStringSet(SKIPPED, items.mapTo(mutableSetOf()) { it.name }).apply()
    }

    fun skip(c: Context, items: Collection<Item>) = saveSkipped(c, skipped(c) + items)

    /** Pending steps for this phone right now, after dropping skips of items that have since been allowed. */
    fun pendingNow(c: Context, s: Snapshot = PermissionState.read(c)): List<Item> {
        val kept = forgetAllowed(skipped(c), s)
        saveSkipped(c, kept)
        return pending(s, kept)
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** PERMS-4: one banner per missing item, text + button label; nothing else may raise a warning banner. */
data class BannerSpec(@StringRes val text: Int, @StringRes val action: Int)

fun banners(s: Snapshot, strict: Boolean = strictPhone()): List<Item> = s.missing.filter { needed(it, strict) }

/**
 * The order the home screen lists problems in, most urgent first: what already went wrong, then what silences or
 * delays every alarm, then the maker switches and the one-time steps. Display order only: [banners] and the setup flow
 * keep PermissionState's order.
 */
val BANNER_ORDER = listOf(
    Item.NOT_KILLED, Item.SCREEN, Item.DND, Item.NOTIFICATIONS, Item.EXACT, Item.FULL_SCREEN, Item.BACKGROUND,
    Item.MAKER_LOCK, Item.MAKER_POPUPS, Item.BATTERY, Item.OVERLAY, Item.BRAND_GUIDE, Item.RECENTS_LOCK
)

fun byUrgency(items: List<Item>): List<Item> = items.sortedBy { BANNER_ORDER.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }

/** LITE: optional items still missing on this phone (Settings only). */
fun extras(s: Snapshot, strict: Boolean = strictPhone()): List<Item> = s.missing.filter { !needed(it, strict) }

fun bannerSpec(item: Item): BannerSpec = when (item) {
    Item.NOTIFICATIONS -> BannerSpec(R.string.banner_notifications, R.string.allow)
    Item.FULL_SCREEN -> BannerSpec(R.string.banner_fsi, R.string.allow)
    Item.OVERLAY -> BannerSpec(R.string.banner_overlay, R.string.allow)
    Item.BATTERY -> BannerSpec(R.string.banner_battery, R.string.fix)
    Item.EXACT -> BannerSpec(R.string.banner_exact, R.string.allow)
    Item.MAKER_LOCK -> BannerSpec(R.string.banner_maker_lock, R.string.fix)
    Item.MAKER_POPUPS -> BannerSpec(R.string.banner_maker_popups, R.string.fix)
    Item.RECENTS_LOCK -> BannerSpec(R.string.banner_recents, R.string.setup_recents_done)
    Item.BRAND_GUIDE -> BannerSpec(R.string.banner_setup, R.string.set_up)
    Item.BACKGROUND -> BannerSpec(R.string.banner_restricted, R.string.fix)
    Item.SCREEN -> BannerSpec(R.string.banner_screen_blocked, R.string.fix)
    Item.NOT_KILLED -> BannerSpec(R.string.banner_killed, R.string.fix)
    Item.DND -> BannerSpec(R.string.banner_dnd, R.string.fix)
}

/** Setup page title and one-line reason per step item. */
data class StepSpec(@StringRes val title: Int, @StringRes val body: Int, @StringRes val action: Int)

fun stepSpec(item: Item): StepSpec = when (item) {
    Item.NOTIFICATIONS -> StepSpec(R.string.setup_notif_title, R.string.setup_notif_body, R.string.allow)

    Item.FULL_SCREEN -> StepSpec(R.string.setup_fsi_title, R.string.setup_fsi_body, R.string.open_setting)

    Item.OVERLAY -> StepSpec(R.string.setup_overlay_title, R.string.setup_overlay_body, R.string.open_setting)

    Item.BATTERY -> StepSpec(R.string.setup_battery_title, R.string.setup_battery_body, R.string.open_setting)

    Item.EXACT -> StepSpec(R.string.setup_exact_title, R.string.setup_exact_body, R.string.open_setting)

    Item.MAKER_LOCK -> StepSpec(R.string.setup_maker_lock_title, R.string.check_maker_lock_why, R.string.open_setting)

    Item.MAKER_POPUPS -> StepSpec(R.string.setup_maker_popups_title, R.string.check_maker_lock_why, R.string.open_setting)

    Item.RECENTS_LOCK -> StepSpec(R.string.setup_recents_title, R.string.guide_lock_recents, R.string.setup_recents_done)

    // The brand guide has its own card; these are only used if a non-step item is ever asked.
    else -> StepSpec(R.string.setup_test_title, R.string.guide_body, R.string.open_setting)
}
