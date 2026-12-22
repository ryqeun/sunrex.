package com.runes.sunrex.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.runes.sunrex.alarm.PermissionState

/**
 * System-setting shortcuts for what the alarm needs. What is allowed is read only by [PermissionState] (PERMS-3).
 */
object Permissions {
    fun notificationPermissionGranted(c: Context) = PermissionState.notificationPermissionGranted(c)

    /** Ask for the permission if that can still help; otherwise open the system page where it was switched off. */
    fun fixNotifications(c: Context, request: () -> Unit) {
        if (!notificationPermissionGranted(c)) request() else openNotificationSetting(c)
    }

    /** PERMS-2/4: the one page that fixes [item] (notifications: the caller asks first via [fixNotifications]). */
    fun openFor(c: Context, item: PermissionState.Item) {
        when (item) {
            PermissionState.Item.NOTIFICATIONS -> openNotificationSetting(c)

            PermissionState.Item.FULL_SCREEN -> openFullScreenSetting(c)

            PermissionState.Item.OVERLAY -> openOverlaySetting(c)

            PermissionState.Item.BATTERY -> openBatterySetting(c)

            PermissionState.Item.EXACT -> openExactAlarmSetting(c)

            PermissionState.Item.MAKER_LOCK, PermissionState.Item.MAKER_POPUPS -> openAppPermissions(c)

            PermissionState.Item.BACKGROUND -> openAppInfo(c)

            PermissionState.Item.DND -> openDndSetting(c)

            PermissionState.Item.RECENTS_LOCK -> Unit

            // no settings page: done in recent apps, confirmed by the user
            PermissionState.Item.BRAND_GUIDE, PermissionState.Item.SCREEN, PermissionState.Item.NOT_KILLED -> openAutostartSetting(c)
        }
    }

    /** L6: the phone's Do Not Disturb page, where alarms can be let through (Sunrex never changes it itself). */
    fun openDndSetting(c: Context) = open(c, Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)) || open(c, Intent(Settings.ACTION_SOUND_SETTINGS))

    private fun pkg(c: Context) = Uri.parse("package:${c.packageName}")

    fun openOverlaySetting(c: Context) = open(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg(c)))

    fun openFullScreenSetting(c: Context) {
        if (Build.VERSION.SDK_INT >= 34) open(c, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg(c)))
    }

    fun openExactAlarmSetting(c: Context) {
        if (Build.VERSION.SDK_INT >= 31) open(c, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(c)))
    }

    fun openNotificationSetting(c: Context) = open(c, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))

    /**
     * PERMS-1: no REQUEST_IGNORE_BATTERY_OPTIMIZATIONS (Play restricts it). Android 12+: App info, where
     * "App battery usage → Unrestricted" sets the same exemption; older: the battery optimisation list.
     */
    fun openBatterySetting(c: Context) {
        val opened = Build.VERSION.SDK_INT >= 31 && open(c, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(c)))
        if (!opened && !open(c, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) openAppInfo(c)
    }

    // Known makers' screens only; each may be missing or closed to other apps, so the next one is tried (checked 2026-12-22).
    internal val AUTOSTART = listOf(
        // Vivo: "Background power consumption" — without "Allow", Vivo freezes the app and holds its alarms.
        "com.vivo.abe" to "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity",
        "com.iqoo.powersaving" to "com.iqoo.powersaving.PowerSavingManagerActivity",
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
        "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity", // Android 8
        // Honor left Huawei: since Magic UI its system manager has its own name.
        "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.hihonor.systemmanager" to "com.hihonor.systemmanager.appcontrol.activity.StartupAppControlActivity",
        "com.letv.android.letvsafe" to "com.letv.android.letvsafe.AutobootManageActivity",
        "com.asus.mobilemanager" to "com.asus.mobilemanager.autostart.AutoStartActivity"
    )

    /** Samsung's documented link to "Never sleeping apps" (developer.samsung.com/mobile/app-management.html). */
    internal fun neverSleeping() = Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY").setPackage("com.samsung.android.lool")
        .putExtra("activity_type", 2)

    /** Opens the phone's Autostart screen (Samsung: "Never sleeping apps") if it has one, else Sunrex's App info page. */
    fun openAutostartSetting(c: Context) {
        val opened = AUTOSTART.any { (pkg, cls) -> open(c, Intent().setClassName(pkg, cls)) } || open(c, neverSleeping())
        if (!opened) open(c, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(c)))
    }

    /**
     * S2: the phone maker's own per-app permission page (Vivo "Display on lock screen" / "Background pop-ups",
     * Xiaomi "Show on Lock screen" / "Display pop-up windows…"). Known screens tried in order, else App info.
     */
    fun openAppPermissions(c: Context) {
        val p = c.packageName
        val pages = listOf(
            Intent().setClassName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.SoftPermissionDetailActivity")
                .putExtra("packagename", p),
            Intent().setClassName("com.iqoo.secure", "com.iqoo.secure.safeguard.SoftPermissionDetailActivity").putExtra("packagename", p),
            Intent("miui.intent.action.APP_PERM_EDITOR")
                .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", p),
            Intent("miui.intent.action.APP_PERM_EDITOR")
                .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity").putExtra("extra_pkgname", p),
            Intent().setClassName("com.coloros.safecenter", "com.coloros.safecenter.permission.PermissionManagerActivity").putExtra("packageName", p),
            Intent().setClassName("com.oplus.safecenter", "com.oplus.safecenter.permission.PermissionManagerActivity").putExtra("packageName", p)
        )
        val opened = pages.firstOrNull { open(c, it) }
        com.runes.sunrex.alarm.EventLog.add(c, "permission page: ${opened?.component?.className ?: "none found, App info opened"}")
        if (opened == null) openAppInfo(c)
    }

    fun openAppInfo(c: Context) = open(c, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(c)))

    fun openBatteryList(c: Context) = open(c, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    private fun open(c: Context, intent: Intent): Boolean = try {
        c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }
}
