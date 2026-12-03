package com.runes.sunrex.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat

/**
 * H1: the volume keys (or a volume panel) must not lower a ringing alarm. The ring screen eats the keys while it has
 * focus; from the lock screen or another app, the alarm stream is put back at once to the level it rang at.
 */
object VolumeGuard {
    /** Android's own (unlisted but long-standing) broadcast for any stream volume change. */
    const val ACTION = "android.media.VOLUME_CHANGED_ACTION"
    private const val EXTRA_STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE"

    fun level(c: Context) = runCatching { c.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) }.getOrDefault(-1)

    /** Puts the alarm stream back to [level] if something lowered it. True if it had to. */
    fun hold(c: Context, level: Int): Boolean {
        val now = level(c)
        if (level < 0 || now < 0 || now >= level) return false
        return try {
            c.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, level, 0)
            EventLog.add(c, "alarm volume lowered to $now while ringing: put back to $level")
            true
        } catch (e: Exception) {
            EventLog.add(c, "alarm volume lowered to $now, could not put back: $e")
            false
        }
    }

    /** Listens while ringing; unregister with [Context.unregisterReceiver]. [level] gives the current ring level. */
    fun watch(c: Context, level: () -> Int): BroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            if (i.getIntExtra(EXTRA_STREAM, AudioManager.STREAM_ALARM) == AudioManager.STREAM_ALARM) hold(c, level())
        }
    }.also { ContextCompat.registerReceiver(c, it, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED) }
}
