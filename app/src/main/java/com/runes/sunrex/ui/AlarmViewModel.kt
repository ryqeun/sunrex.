package com.runes.sunrex.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.StandbyService
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AlarmViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).alarmDao()
    private val scheduler = AlarmScheduler(app)

    val alarms = dao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        // Cheap safety net: every app open re-arms all alarms.
        EventLog.add(app, "app opened")
        viewModelScope.launch {
            if (scheduler.alarmsErased()) {
                EventLog.add(app, "alarms were ERASED: the phone force-stopped Sunrex")
                killed.value = true
            }
            scheduler.rescheduleAll()
        }
    }

    fun save(alarm: Alarm) = viewModelScope.launch {
        val newId = dao.upsert(alarm)
        val saved = if (alarm.id == 0L) alarm.copy(id = newId) else alarm
        scheduler.schedule(saved)
        StandbyService.update(getApplication())
    }

    fun setEnabled(alarm: Alarm, enabled: Boolean) = save(alarm.copy(enabled = enabled))

    fun delete(alarm: Alarm) = viewModelScope.launch {
        scheduler.cancel(alarm.id)
        dao.delete(alarm)
        StandbyService.update(getApplication())
    }

    fun scheduleTest(): Long = scheduler.scheduleTest().also { viewModelScope.launch { StandbyService.update(getApplication()) } }

    /** True when the phone force-stopped Sunrex (which erases alarms); shown as a warning banner. */
    val killed = MutableStateFlow(false)
}
