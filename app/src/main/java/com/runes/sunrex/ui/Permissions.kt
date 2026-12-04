package com.runes.sunrex.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.runes.sunrex.alarm.NotifyCheck

/** Status checks and system-setting shortcuts for what the alarm needs. */
object Permissions {
    fun notificationPermissionGranted(c: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Permission granted AND notifications / the "Ringing alarms" channel not switched off in system settings. */
    fun notificationsAllowed(c: Context) = notificationPermissionGranted(c) && NotifyCheck.problem(c) == null

    /** Ask for the permission if that can still help; otherwise open the system page where it was switched off. */
    fun fixNotifications(c: Context, request: () -> Unit) {
        if (!notificationPermissionGranted(c)) request() else openNotificationSetting(c)
    }

    fun fullScreenAllowed(c: Context) = Build.VERSION.SDK_INT < 34 ||
        c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    fun exactAlarmsAllowed(c: Context) = Build.VERSION.SDK_INT < 31 ||
        c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun batteryOptimized(c: Context) = !c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    private fun pkg(c: Context) = Uri.parse("package:${c.packageName}")

    /** "Display over other apps": lets the ring service open the alarm screen itself when full-screen alerts are blocked. */
    fun overlayAllowed(c: Context) = Settings.canDrawOverlays(c)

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

    // shortcut: known OEM autostart screens only, add more brands in the battery-help milestone.
    private val AUTOSTART = listOf(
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
        "com.letv.android.letvsafe" to "com.letv.android.letvsafe.AutobootManageActivity",
        "com.asus.mobilemanager" to "com.asus.mobilemanager.autostart.AutoStartActivity"
    )

    /** Opens the phone's Autostart screen if it has one, else Sunrex's App info page. */
    fun openAutostartSetting(c: Context) {
        val opened = AUTOSTART.any { (pkg, cls) -> open(c, Intent().setClassName(pkg, cls)) }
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
