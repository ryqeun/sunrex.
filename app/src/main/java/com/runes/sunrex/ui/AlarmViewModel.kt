package com.runes.sunrex.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.StandbyService
import com.runes.sunrex.alarm.TestLog
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AlarmViewModel(app: Application) : AndroidViewModel(app) {
    // Opening (and possibly migrating) the database is disk work: never on the main thread.
    private suspend fun dao() = withContext(Dispatchers.IO) { AppDatabase.get(getApplication()) }.alarmDao()
    private val scheduler = AlarmScheduler(app)

    val alarms = flow { emitAll(dao().observeAll()) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        // Cheap safety net: every app open re-arms all alarms.
        viewModelScope.launch(Dispatchers.IO) {
            EventLog.logExitReasons(app)
            EventLog.add(app, "app opened")
            scheduler.rescheduleAll()
            killed.value = scheduler.wasKilled()
        }
    }

    fun save(alarm: Alarm) = viewModelScope.launch(Dispatchers.IO) {
        val newId = dao().upsert(alarm)
        val saved = if (alarm.id == 0L) alarm.copy(id = newId) else alarm
        scheduler.schedule(saved)
        StandbyService.update(getApplication())
    }

    fun setEnabled(alarm: Alarm, enabled: Boolean) = save(alarm.copy(enabled = enabled, pauseUntil = 0)) // switched on by hand: it rings, holiday or not

    /** Skip only the next ring of a repeating alarm; returns the skipped ring time. */
    fun skipNext(alarm: Alarm): Long {
        val next = AlarmScheduler.nextTrigger(alarm.hour, alarm.minute, alarm.days)
        save(alarm.copy(skipAt = next))
        EventLog.add(getApplication(), "skipping #${alarm.id} at ${java.util.Date(next)}")
        return next
    }

    fun unskip(alarm: Alarm) {
        save(alarm.copy(skipAt = 0))
        EventLog.add(getApplication(), "un-skipped #${alarm.id}")
    }

    /** Holiday for every repeating alarm: quiet until [until], or back at once with 0. */
    fun pauseAll(until: Long) = viewModelScope.launch(Dispatchers.IO) {
        dao().getAll().filter { it.repeats && it.pauseUntil != until }.forEach {
            val a = it.copy(pauseUntil = until)
            dao().upsert(a)
            scheduler.schedule(a)
        }
        EventLog.add(getApplication(), if (until == 0L) "holiday off" else "holiday until ${java.util.Date(until)}")
        StandbyService.update(getApplication())
    }

    fun delete(alarm: Alarm) = viewModelScope.launch(Dispatchers.IO) {
        scheduler.cancel(alarm.id)
        dao().delete(alarm)
        StandbyService.update(getApplication())
    }

    fun scheduleTest(inMs: Long = 60_000): Long {
        val at = scheduler.scheduleTest(inMs)
        TestLog.armed(getApplication(), at)
        viewModelScope.launch(Dispatchers.IO) { StandbyService.update(getApplication()) }
        return at
    }

    fun cancelTest() {
        scheduler.cancelTest()
        TestLog.cancelled(getApplication())
        viewModelScope.launch(Dispatchers.IO) { StandbyService.update(getApplication()) }
    }

    /** Set once the app-open reschedule has checked for a force-stop; the banner itself comes from PermissionState. */
    val killed = MutableStateFlow(false)
}
