package com.runes.sunrex.alarm

import android.app.NotificationManager
import android.content.Context

/** What the ring screen's buttons do, kept out of the screen so the ring lifecycle test (L1) runs the same code. */
object RingActions {
    /** The snooze sum was solved: ring again in a few minutes. */
    fun snoozed(c: Context, label: String) {
        EventLog.add(c, "snooze sum solved")
        RingTrace.note(RingTrace.Kind.SNOOZED, RingState.alarmId, RingState.dueAt, RingState.snooze)
        RingState.dismissing = true
        AlarmScheduler(c).scheduleSnooze(RingState.snooze, label, RingState.sound) // armed before the ring is marked done
        RingLog.markDone(c, RingState.alarmId, RingState.dueAt)
        c.getSystemService(NotificationManager::class.java).cancel(AlarmReceiver.FALLBACK_ID)
        if (RingState.ringing.value) RingService.stop(c)
    }

    /** The mission was solved. True if another alarm is waiting, so the ring screen stays for it. */
    fun solved(c: Context): Boolean {
        EventLog.add(c, "mission solved")
        RingTrace.note(RingTrace.Kind.SOLVED, RingState.alarmId, RingState.dueAt, RingState.snooze)
        RingState.dismissing = true
        RingLog.markDone(c, RingState.alarmId, RingState.dueAt)
        c.getSystemService(NotificationManager::class.java).cancel(AlarmReceiver.FALLBACK_ID)
        if (RingState.queued > 0) {
            RingService.stop(c)
            return true
        }
        if (RingState.ringing.value) RingService.stop(c)
        // "Still up?" can be switched off per alarm. Its own re-ring always asks again: that one was not answered.
        // A test alarm is over when it is over, unless it got in the way of a real alarm's check.
        val scheduler = AlarmScheduler(c)
        val check = if (RingState.alarmId == AlarmScheduler.TEST_ID) {
            scheduler.takeOwedCheck()
        } else {
            MissionPick.forRing(c, RingState.alarmId, RingState.snooze).stillUp
        }
        if (check) scheduler.scheduleWakeCheck()
        return false
    }

    /** "I'm up" on the wake check. */
    fun confirmedAwake(c: Context) {
        AlarmScheduler(c).confirmAwake()
        c.getSystemService(NotificationManager::class.java).cancel(AlarmReceiver.WAKE_ID_NOTIFICATION)
    }
}
