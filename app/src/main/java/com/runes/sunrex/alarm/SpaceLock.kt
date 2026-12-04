package com.runes.sunrex.alarm

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.UserManager

/**
 * CORE-27: alarms erased because a private space (or another profile) was locked/stopped are not a force-close.
 * Android records how our process ended: REASON_USER_STOPPED = the user/profile was stopped (a locked private
 * space), REASON_USER_REQUESTED = a force-stop. A profile with no exit record at all was stopped while Sunrex wasn't
 * running. Anything else (a kill, a crash, a force-stop) keeps the force-closed banner.
 */
object SpaceLock {
    /** [reasons]: ApplicationExitInfo reasons since the alarms were armed; [profile]: we run in a profile. */
    fun isSpaceLock(reasons: List<Int>, profile: Boolean): Boolean = ApplicationExitInfo.REASON_USER_STOPPED in reasons ||
        (profile && reasons.isEmpty())

    fun detect(c: Context, since: Long): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val reasons = try {
            c.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(c.packageName, 0, 10)
                .filter { it.timestamp >= since }.map { it.reason }
        } catch (_: Exception) {
            return false
        }
        val profile = try {
            c.getSystemService(UserManager::class.java).let { it.isProfile || it.isManagedProfile } // private space, work, clone
        } catch (_: Exception) {
            false
        }
        return isSpaceLock(reasons, profile)
    }
}
