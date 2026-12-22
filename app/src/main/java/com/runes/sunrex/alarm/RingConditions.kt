package com.runes.sunrex.alarm

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.PowerManager

/** The phone's state at ring start, logged so a silent or late morning can be explained. Read only, never changed. */
object RingConditions {
    /** Nothing plays, or Do Not Disturb's "total silence" mutes even alarms: only vibration and the screen are left. */
    fun unheard(c: Context, playing: Any?): Boolean {
        val silent =
            playing == null || c.getSystemService(NotificationManager::class.java).currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE
        if (silent) EventLog.add(c, "no sound to hear: vibrating although it is off for this alarm")
        return silent
    }

    /** Silent/vibrate don't mute alarm-usage sound; DND "total silence" does, and no app can override it. */
    fun logPhoneMode(c: Context) {
        val ringer = when (c.getSystemService(AudioManager::class.java).ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "silent"
            AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
            else -> "normal"
        }
        val dnd = when (c.getSystemService(NotificationManager::class.java).currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_ALL -> "off"
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "priority (alarms allowed)"
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> "alarms only"
            NotificationManager.INTERRUPTION_FILTER_NONE -> "TOTAL SILENCE (phone mutes alarms; vibration and screen still on)"
            else -> "unknown"
        }
        EventLog.add(c, "phone mode: ringer $ringer, Do Not Disturb $dnd")
    }

    fun logBattery(c: Context) {
        // The sticky battery broadcast is what the system itself reports (and what battery tests can override).
        val b = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100) } ?: -1
        val plugged = (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val saver = c.getSystemService(PowerManager::class.java).isPowerSaveMode
        EventLog.add(c, "battery $level%, ${if (plugged) "charging" else "not charging"}, battery saver ${if (saver) "on" else "off"}")
    }

    /** Android plays alarm sound on the speaker AND any headphones; logged so a silent morning can be explained. */
    fun logOutputs(c: Context, audio: AudioManager) {
        val names = try {
            audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapNotNull { OUTPUT_NAMES[it.type] }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
        EventLog.add(c, "audio outputs: ${names.ifEmpty { listOf("unknown") }.joinToString()}")
    }

    private const val BLE_HEADSET = 26 // AudioDeviceInfo.TYPE_BLE_HEADSET (API 31)
    private val OUTPUT_NAMES = mapOf(
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER to "speaker",
        AudioDeviceInfo.TYPE_WIRED_HEADSET to "wired headphones",
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES to "wired headphones",
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to "Bluetooth",
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO to "Bluetooth (call)",
        AudioDeviceInfo.TYPE_USB_HEADSET to "USB headset",
        BLE_HEADSET to "Bluetooth LE"
    )
}
