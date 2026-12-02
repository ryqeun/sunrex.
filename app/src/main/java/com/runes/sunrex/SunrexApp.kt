package com.runes.sunrex

import android.app.Application
import com.runes.sunrex.alarm.DeviceStorage

class SunrexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DeviceStorage.migrate(this) // no-op before first unlock and after the first successful move
    }
}
