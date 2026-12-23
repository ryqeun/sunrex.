package com.runes.sunrex.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * PERMS-3: the single source of truth for what Sunrex is allowed to do. Reads the real state of every item on each
 * call (no caching), so a resume or an alarm being armed always sees what the phone allows right now.
 * Read-only: nothing here changes how an alarm rings.
 */
object PermissionState {
    enum class Status { ALLOWED, MISSING, NOT_NEEDED, UNKNOWN }

    /**
     * Every item, in the order the setup flow asks for them (PERMS-2). [step]: has a page in the setup flow.
     * [label]: name in the log.
     */
    enum class Item(val label: String, val step: Boolean = true) {
        NOTIFICATIONS("notifications"),
        FULL_SCREEN("full-screen alerts"),
        OVERLAY("display over other apps"),
        BATTERY("battery optimisation off"),
        EXACT("exact alarms"),
        MAKER_LOCK("maker: show on lock screen"),
        MAKER_POPUPS("maker: background pop-ups"),
        RECENTS_LOCK("locked in recent apps (user confirmed)"),
        BRAND_GUIDE("brand battery steps (user confirmed)"),
        BACKGROUND("not in restricted battery mode", step = false),
        SCREEN("last ring screen was seen", step = false),
        NOT_KILLED("not force-stopped", step = false),
        DND("Do Not Disturb lets alarms through", step = false) // L6: read only, never changed
    }

    data class Snapshot(val status: Map<Item, Status>) {
        operator fun get(i: Item) = status[i] ?: Status.UNKNOWN
        val missing: List<Item> get() = Item.entries.filter { get(it) == Status.MISSING }
        val allAllowed get() = missing.isEmpty()

        /** One line per item, for the copied log. */
        fun lines(): List<String> = Item.entries.map { "${it.label}: ${get(it).name.lowercase().replace('_', ' ')}" }

        /** Short form for change detection and one-line log entries. */
        fun summary(): String = if (allAllowed) "all allowed" else "missing: " + missing.joinToString { it.label }
    }

    /** Brands that have their own battery-saver steps in the setup guide (autostart etc., unreadable). */
    val GUIDED_BRANDS = setOf(
        "vivo", "iqoo", "xiaomi", "redmi", "poco", "samsung", "oppo", "realme", "oneplus",
        "tecno", "infinix", "itel", "huawei", "honor"
    )

    /**
     * A3: brands where clearing recent apps can force-stop an app unless it is locked there (Samsung has no such
     * lock and isn't known to). Can't be read from the phone: the user's "I locked it" is the state, until a later
     * force-stop shows it no longer holds (then it is asked again).
     */
    val RECENTS_LOCK_BRANDS = GUIDED_BRANDS - "samsung"

    /** One reader per item; swapped in unit tests. Each must never throw. */
    internal var readers: Map<Item, (Context) -> Status> = realReaders()

    fun read(c: Context): Snapshot = Snapshot(Item.entries.associateWith { safe { readers.getValue(it)(c) } })

    private inline fun safe(block: () -> Status) = try {
        block()
    } catch (_: Exception) {
        Status.UNKNOWN
    }

    private fun of(ok: Boolean) = if (ok) Status.ALLOWED else Status.MISSING

    internal fun realReaders(brand: () -> String = { Build.MANUFACTURER.lowercase() }): Map<Item, (Context) -> Status> = mapOf(
        Item.NOTIFICATIONS to ::notifications,
        Item.FULL_SCREEN to ::fullScreen,
        Item.OVERLAY to { c -> of(Settings.canDrawOverlays(c)) },
        Item.BATTERY to { c -> of(c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)) },
        Item.EXACT to ::exact,
        Item.MAKER_LOCK to { c -> maker(OemPermissions.check(c, brand()).lockScreen, brand()) },
        Item.MAKER_POPUPS to { c -> maker(OemPermissions.check(c, brand()).backgroundPopups, brand()) },
        Item.RECENTS_LOCK to { c -> if (brand() in RECENTS_LOCK_BRANDS) of(recentsLocked(c)) else Status.NOT_NEEDED },
        Item.BRAND_GUIDE to { c -> if (brand() in GUIDED_BRANDS) of(brandGuideDone(c)) else Status.NOT_NEEDED },
        Item.BACKGROUND to { c -> if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) Status.NOT_NEEDED else of(!EventLog.restricted(c)) },
        Item.SCREEN to { c -> of(!ScreenCheck.blocked(c)) },
        Item.NOT_KILLED to { c -> of(!AlarmScheduler(c).wasKilled()) },
        Item.DND to ::dnd
    )

    /**
     * L6: Do Not Disturb set to "total silence", or (Android 9+) to priority only without alarms, mutes every alarm
     * sound and no app may override it. Only read here (no policy access asked, nothing changed).
     */
    private fun dnd(c: Context): Status {
        val nm = c.getSystemService(NotificationManager::class.java)
        return when (nm.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_NONE -> Status.MISSING

            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                Status.ALLOWED // before Android 9 priority mode always lets alarms through
            } else {
                of(nm.notificationPolicy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS != 0)
            }

            else -> Status.ALLOWED
        }
    }

    internal fun notificationPermissionGranted(c: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Permission granted AND neither all notifications nor the "Ringing alarms" channel switched off. */
    private fun notifications(c: Context) = of(notificationPermissionGranted(c) && NotifyCheck.problem(c) == null)

    private fun fullScreen(c: Context) = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        Status.NOT_NEEDED
    } else {
        of(c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent())
    }

    /** Android 12 (31–32) needs the user's grant; 13+ holds USE_EXACT_ALARM, still read in case the phone says no. */
    private fun exact(c: Context) = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        Status.NOT_NEEDED
    } else {
        of(c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms())
    }

    private fun maker(s: OemPermissions.State, brand: String) = when (s) {
        OemPermissions.State.ALLOWED -> Status.ALLOWED
        OemPermissions.State.DENIED -> Status.MISSING
        OemPermissions.State.UNKNOWN -> if (brand in OemPermissions.READABLE_BRANDS) Status.UNKNOWN else Status.NOT_NEEDED
    }

    // The brand guide can't be read from the phone: the user's "I did these" is the state.
    private const val SETUP_PREFS = "setup"
    fun brandGuideDone(c: Context) = c.getSharedPreferences(SETUP_PREFS, Context.MODE_PRIVATE).getBoolean("done", false)
    fun recentsLocked(c: Context): Boolean {
        val at = c.getSharedPreferences(SETUP_PREFS, Context.MODE_PRIVATE).getLong(RECENTS_AT, 0)
        return at > 0 && at > AlarmScheduler(c).killedAt
    }
    fun confirmRecentsLock(c: Context, now: Long = System.currentTimeMillis()) =
        c.getSharedPreferences(SETUP_PREFS, Context.MODE_PRIVATE).edit().putLong(RECENTS_AT, now).apply()
    private const val RECENTS_AT = "recents_locked_at"
    fun markBrandGuideDone(c: Context, done: Boolean = true) = c.getSharedPreferences(SETUP_PREFS, Context.MODE_PRIVATE).edit().putBoolean("done", done).apply()

    /**
     * Logs the state when it differs from the last one logged ([why]: "resume", "arming #3"), so the log shows every
     * change without a line per resume. Returns the snapshot.
     */
    fun logIfChanged(c: Context, why: String): Snapshot {
        val s = read(c)
        val prefs = DeviceStorage.prefs(c, "permission_state")
        val sum = s.summary()
        if (prefs.getString("last", null) != sum) {
            prefs.edit().putString("last", sum).apply()
            EventLog.add(c, "permissions ($why): $sum")
        }
        return s
    }
}
