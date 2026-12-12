package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteFullException
import android.os.BatteryManager
import android.os.Looper
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import java.time.Duration
import java.util.TimeZone
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * L1: a phone, simulated around the real alarm code. Android's part (AlarmManager firing on the wall clock, service
 * starts and restarts, force-stop, reboot with a locked phone, clock and time-zone changes, a dead disk, a low battery)
 * is played here; every decision is the app's own code. Records what happened to each ring (id + due time) and checks
 * the ring lifecycle rules in [violations].
 */
class RingWorld(private val log: (String) -> Unit = {}) {
    val c: Context = ApplicationProvider.getApplicationContext()
    private val manager = c.getSystemService(AlarmManager::class.java)
    private val shadowAm = shadowOf(manager)
    private val app = shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
    private val users = shadowOf(c.getSystemService(UserManager::class.java))
    private val battery = shadowOf(c.getSystemService(BatteryManager::class.java))

    private var wallBase = 0L
    private var elapsedBase = 0L
    private var jump = 0L
    val wall get() = wallBase + (SystemClock.elapsedRealtime() - elapsedBase) + jump

    private var service: RingService? = null
    private var startId = 0
    private var lastStart: Intent? = null
    private var redeliverAt = -1L // elapsed time Android restarts the killed ring service, -1 = not
    var stopped = false // force-stopped: no broadcasts until the app is opened again
        private set
    var locked = false
        private set
    private var dbDown = false
    private var bootCount = 0

    // What happened, per ring "id@at".
    private val armed = mutableMapOf<String, Long>() // key -> due time
    private val due = mutableSetOf<String>() // came due while armed (or erased): must ring or be reported
    private val dropped = mutableSetOf<String>() // replaced or cancelled by the app before its time
    private val rang = mutableMapOf<String, Int>()
    private val missed = mutableMapOf<String, Int>()
    private val ended = mutableMapOf<String, Int>()
    private val solved = mutableSetOf<String>()
    private val problems = mutableListOf<String>()
    private var wakeChecks = 0
    private var solvesWithoutQueue = 0

    // alarm id -> snoozes used by each of its open wake-ups (two can overlap: a catch-up still snoozing when the moved
    // clock brings the next day's ring; each keeps its own count)
    private val snoozeChains = mutableMapOf<Long, MutableList<Int>>()
    var wakeCheckShownAt = -1L
        private set

    private fun key(id: Long, at: Long) = "$id@$at"

    fun start(wallStart: Long, zone: String) {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        wallBase = wallStart
        elapsedBase = SystemClock.elapsedRealtime()
        jump = 0
        WallClock.source = { wall }
        StandbyService.enabled = false
        users.setUserUnlocked(true)
        bootCount++
        Settings.Global.putInt(c.contentResolver, Settings.Global.BOOT_COUNT, bootCount)
        battery.setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 80)
        battery.setIsCharging(false)
        RingTrace.listener = { kind, id, at, snz -> trace(kind, id, at, snz) }
        CrashLog.install(c) {} // the process "dies" in [crash], not inside the handler
    }

    /** Back to a fresh install, for the next sequence (Robolectric keeps one app for the whole test). */
    fun reset() {
        service?.let { bury(it) }
        service = null
        lastStart = null
        redeliverAt = -1
        stopped = false
        locked = false
        dbDown = false
        AppDatabase.failForTest = null
        RingTrace.listener = null
        WallClock.source = System::currentTimeMillis
        shadowAm.scheduledAlarms.toList().forEach { it.operation?.let(manager::cancel) }
        while (app.nextStartedService != null) Unit
        c.getSystemService(NotificationManager::class.java).cancelAll()
        listOf("scheduler", "ring_log", "unsolved_ring", "mission", "crash", "ring_stats", "screen_check", "exit_log").forEach {
            DeviceStorage.prefs(c, it).edit().clear().commit()
        }
        forgetProcess()
        AppDatabase.reset()
        c.deleteDatabase("sunrex.db")
        armed.clear()
        due.clear()
        dropped.clear()
        rang.clear()
        missed.clear()
        ended.clear()
        solved.clear()
        problems.clear()
        snoozeChains.clear()
        erasedKeys.clear()
        superseded.clear()
        zoneMoved.clear()
        wakeChecks = 0
        solvesWithoutQueue = 0
        wakeCheckShownAt = -1
    }

    // ---- the user ----

    fun addAlarm(alarm: Alarm): Long = runBlocking {
        val dao = AppDatabase.get(c).alarmDao()
        val id = dao.upsert(alarm)
        AlarmScheduler(c).schedule(alarm.copy(id = id))
        settle()
        id
    }

    val ringing get() = service != null && RingState.ringing.value && !RingState.dismissing

    fun solve(dieBeforeStop: Boolean = false) {
        if (!ringing) return
        val queued = RingState.queued > 0
        if (!RingActions.solved(c) && !queued) solvesWithoutQueue++
        if (dieBeforeStop) return kill(androidRestarts = true)
        settle()
    }

    fun canSnooze() = ringing && RingState.snooze.left > 0

    fun snooze() {
        if (!canSnooze()) return
        RingActions.snoozed(c, RingState.label.value)
        settle()
    }

    /** "I'm up" is only on screen for a minute after the wake check, and never while a ring is going on. */
    fun confirmAwake() {
        if (wakeCheckShownAt < 0 || wall - wakeCheckShownAt > AlarmScheduler.WAKE_CONFIRM_MS || ringing) return
        RingActions.confirmedAwake(c)
        wakeCheckShownAt = -1
        settle()
    }

    fun openApp() {
        if (locked) return // the app can't be opened before the first unlock
        stopped = false
        runBlocking { AlarmScheduler(c).rescheduleAll() }
        settle()
    }

    // ---- Android ----

    /** Lets [ms] pass on both clocks: alarms fire at their wall time, the ring service's timers run. */
    fun advance(ms: Long) {
        val end = SystemClock.elapsedRealtime() + ms
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val alarm = shadowAm.scheduledAlarms.minByOrNull { it.triggerAtMs }
            val alarmAt = alarm?.let { now + (it.triggerAtMs - wall).coerceAtLeast(0) } ?: Long.MAX_VALUE
            val restartAt = if (redeliverAt >= 0) maxOf(redeliverAt, now) else Long.MAX_VALUE
            val next = minOf(alarmAt, restartAt)
            if (next > end) {
                idle(end - now)
                return
            }
            idle(next - now)
            when {
                next == restartAt -> redeliver()

                // only if the app didn't cancel or move it meanwhile
                shadowAm.scheduledAlarms.any { it.operation == alarm!!.operation && it.triggerAtMs == alarm.triggerAtMs } -> fire(alarm!!)
            }
        }
    }

    private fun idle(ms: Long) {
        if (ringing) RingState.screenVisible = true // the user can see the ring screen
        var left = ms
        while (left > 0) { // in steps, so a long wait doesn't queue thousands of watchdog runs at once
            val step = minOf(left, 60_000L)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(step))
            left -= step
        }
        shadowOf(Looper.getMainLooper()).idle()
        settle()
    }

    private fun fire(a: org.robolectric.shadows.ShadowAlarmManager.ScheduledAlarm) {
        a.operation?.let(manager::cancel)
        val i = shadowOf(a.operation as PendingIntent).savedIntent
        if (i.component?.className != AlarmReceiver::class.java.name) return
        log("  fire ${i.action?.substringAfterLast('.')} #${i.getLongExtra(AlarmScheduler.EXTRA_ID, 0)}")
        AlarmReceiver().handle(c, i)
        settle()
    }

    /** Android kills the process (low memory, an OEM task killer). [androidRestarts]: the ring service comes back. */
    fun kill(androidRestarts: Boolean) {
        val wasRinging = service != null && RingState.ringing.value
        service?.let { bury(it) }
        service = null
        while (app.nextStartedService != null) Unit // in flight to the dead process
        forgetProcess()
        if (wasRinging && androidRestarts && lastStart != null) redeliverAt = SystemClock.elapsedRealtime() + 5_000
        log("  process killed (ringing $wasRinging, restart $androidRestarts)")
    }

    fun crash() {
        if (service == null || !RingState.ringing.value) return kill(androidRestarts = true)
        Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(Thread.currentThread(), IllegalStateException("injected"))
        kill(androidRestarts = true)
    }

    /** Settings > Force stop (or a phone that does it on a swipe): every alarm and notification gone. */
    fun forceStop() {
        eraseAlarms("force-stop")
        wakeCheckShownAt = -1 // its "Still up?" notification is gone with the process
        kill(androidRestarts = false)
        redeliverAt = -1
        c.getSystemService(NotificationManager::class.java).cancelAll()
        stopped = true
    }

    fun reboot() {
        eraseAlarms("reboot")
        wakeCheckShownAt = -1 // its "Still up?" notification is gone with the process
        kill(androidRestarts = false)
        redeliverAt = -1
        c.getSystemService(NotificationManager::class.java).cancelAll()
        stopped = false
        bootCount++
        Settings.Global.putInt(c.contentResolver, Settings.Global.BOOT_COUNT, bootCount)
        locked = true
        users.setUserUnlocked(false)
        AppDatabase.failForTest = SQLiteException("credential storage locked")
        broadcast(Intent.ACTION_LOCKED_BOOT_COMPLETED)
    }

    fun unlock() {
        if (!locked) return
        locked = false
        users.setUserUnlocked(true)
        AppDatabase.failForTest = if (dbDown) SQLiteFullException("database or disk is full") else null
        broadcast(Intent.ACTION_BOOT_COMPLETED)
    }

    fun moveClock(deltaMs: Long) {
        scan()
        jump += deltaMs
        // Moved back: a ring the forward move had made due, untouched since, is ahead of the clock again.
        if (deltaMs < 0) due.removeAll { it !in rang && it !in missed && armed.getValue(it) > wall }
        log("  clock moved ${deltaMs / 60_000} min")
        broadcast(Intent.ACTION_TIME_CHANGED)
    }

    fun changeZone(zone: String) {
        scan()
        // Rings still ahead belong to the old zone's clock: the app moves them to the same time in the new zone.
        armed.filter { (k, at) -> at > wall && k !in due && k !in dropped }.keys.forEach { zoneMoved += it }
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        log("  zone now $zone")
        broadcast(Intent.ACTION_TIMEZONE_CHANGED)
    }

    fun database(up: Boolean) {
        dbDown = !up
        if (!locked) AppDatabase.failForTest = if (dbDown) SQLiteFullException("database or disk is full") else null
    }

    fun batteryLow(low: Boolean) = battery.setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, if (low) 3 else 80)

    private fun broadcast(action: String) {
        if (stopped) return // a force-stopped app gets no broadcasts
        runBlocking {
            try {
                RescheduleReceiver().handle(c, Intent(action))
            } catch (e: Exception) {
                log("  broadcast $action failed: $e") // like onReceive: logged, the process lives on
            }
        }
        settle()
    }

    private fun eraseAlarms(why: String) {
        scan()
        erasedKeys += liveRings().keys
        shadowAm.scheduledAlarms.toList().forEach { it.operation?.let(manager::cancel) }
        log("  $why erased all alarms")
    }

    private fun redeliver() {
        redeliverAt = -1
        val i = lastStart ?: return
        log("  Android restarts the ring service")
        deliver(Intent(i), android.app.Service.START_FLAG_REDELIVERY)
    }

    /** Hands every service start the app asked for to the (one) ring service, creating it like Android would. */
    private fun settle() {
        while (true) {
            val i = app.nextStartedService ?: break
            if (i.component?.className != RingService::class.java.name) continue
            deliver(i, 0)
        }
        scan()
    }

    private fun deliver(i: Intent, flags: Int) {
        val s = service ?: Robolectric.buildService(RingService::class.java).create().get().also { service = it }
        if (i.action != RingService.ACTION_STOP) lastStart = Intent(i)
        log("  service <- ${i.action?.substringAfterLast('.') ?: "ring"} #${i.getLongExtra(AlarmScheduler.EXTRA_ID, 0)} flags $flags")
        s.onStartCommand(i, flags, ++startId)
        runBlocking {
            // the service's background work (re-arming the next ring) finishes before Android moves on
            while (true) {
                val jobs = s.scope.coroutineContext[Job]!!.children.filter { it.isActive }.toList()
                if (jobs.isEmpty()) break
                jobs.joinAll()
            }
        }
        if (shadowOf(s).isStoppedBySelf) {
            log("  service stopped")
            s.onDestroy()
            service = null
            lastStart = null
        }
        // Started services the ring service itself asked for (none today) are picked up by the caller's loop.
    }

    /** Ends a service instance without onDestroy: what a killed process does. */
    private fun bury(s: RingService) {
        val h = RingService::class.java.getDeclaredField("handler").apply { isAccessible = true }.get(s) as android.os.Handler
        h.removeCallbacksAndMessages(null)
        listOf("screenOnWatch", "volumeWatch").forEach { f ->
            val r = RingService::class.java.getDeclaredField(f).apply { isAccessible = true }.get(s) as android.content.BroadcastReceiver?
            r?.let { runCatching { c.unregisterReceiver(it) } }
        }
        s.scope.coroutineContext[Job]!!.cancel()
    }

    /** A new process starts with nothing in memory. */
    private fun forgetProcess() {
        RingState.ringing.value = false
        RingState.label.value = ""
        RingState.alarmId = 0
        RingState.sound = ""
        RingState.snooze = Snooze.NONE
        RingState.dueAt = 0
        RingState.queued = 0
        RingState.screenVisible = false
        RingState.dismissing = false
        AppDatabase.reset()
    }

    // ---- what happened ----

    private fun trace(kind: RingTrace.Kind, id: Long, at: Long, snz: Snooze) {
        val k = key(id, at)
        log("  trace $kind $k used ${snz.used}/${snz.max} (${SystemClock.elapsedRealtime() / 60_000} min on the phone's own clock)")
        when (kind) {
            RingTrace.Kind.RANG, RingTrace.Kind.RESUMED -> {
                if (k in solved) problems += "solved ring $k rang again ($kind)"
                rang.merge(k, 1, Int::plus)
                // A real ring cancels a pending wake re-ring by design: the mission is on screen either way.
                if (id != AlarmScheduler.WAKE_ID) {
                    armed.keys.filter { it.startsWith("${AlarmScheduler.WAKE_ID}@") && it !in rang }.forEach { superseded += it }
                }
                val base = baseAlarm(id)
                if (id < AlarmScheduler.TEST_ID && id != AlarmScheduler.WAKE_ID) { // a snooze ring
                    // It carries the count of the wake-up that snoozed it: one open wake-up must be at exactly that count.
                    val chains = snoozeChains[base].orEmpty()
                    if (snz.used !in chains) problems += "snooze count went back for #$base: ring $k says ${snz.used}, open wake-ups at $chains"
                    if (snz.max > 0 && snz.used > snz.max) problems += "ring $k used ${snz.used} snoozes of ${snz.max}"
                } else if (kind == RingTrace.Kind.RANG && id > 0) {
                    snoozeChains.getOrPut(id) { mutableListOf() } += 0 // a new wake-up
                }
            }

            RingTrace.Kind.MISSED -> missed.merge(k, 1, Int::plus)

            RingTrace.Kind.ENDED_UNSOLVED -> ended.merge(k, 1, Int::plus)

            RingTrace.Kind.SOLVED -> {
                solved += k
                snoozeChains[baseAlarm(id)]?.remove(snz.used) // that wake-up is over: its count can't hide another's
            }

            RingTrace.Kind.SNOOZED -> {
                val base = baseAlarm(id)
                val chains = snoozeChains.getOrPut(base) { mutableListOf() }
                val i = chains.indexOf(snz.used).takeIf { it >= 0 } ?: chains.size.also { chains += snz.used }
                val n = snz.used + 1
                chains[i] = n
                if (snz.max in 1 until n) problems += "#$base snoozed $n times, allowed ${snz.max}"
            }

            RingTrace.Kind.WAKE_CHECK_SHOWN -> {
                wakeChecks++
                wakeCheckShownAt = wall
                if (wakeChecks > solvesWithoutQueue) problems += "wake check shown $wakeChecks times for $solvesWithoutQueue solved missions"
            }
        }
    }

    private fun baseAlarm(id: Long) = if (id <= -1_000_000L) -1_000_000L - id else id

    /** Which rings the app has armed now; which came due, or vanished before their time (replaced or cancelled). */
    private fun scan() {
        val now = wall
        val live = liveRings()
        live.forEach { (k, at) ->
            armed.putIfAbsent(k, at)
            dropped -= k // armed again
            erasedKeys -= k
        }
        val liveIds = live.keys.map { it.substringBefore('@') }.toSet()
        armed.forEach { (k, at) ->
            if (k in dropped) return@forEach
            // An erased ring the app has since armed for another time (its zone changed meanwhile) is replaced.
            val replaced = k in erasedKeys && k !in live && k.substringBefore('@') in liveIds
            if (replaced && (now < at || k in zoneMoved) && k !in rang && k !in missed) {
                due -= k
                dropped += k
                return@forEach
            }
            if (k in due) return@forEach
            if (now >= at) {
                due += k
            } else if (k !in live && !erasedKeys.contains(k)) {
                dropped += k
            }
        }
    }

    private val erasedKeys = mutableSetOf<String>()
    private val superseded = mutableSetOf<String>()
    private val zoneMoved = mutableSetOf<String>()

    private fun liveRings(): Map<String, Long> = shadowAm.scheduledAlarms.mapNotNull { a ->
        val i = shadowOf(a.operation as PendingIntent).savedIntent
        if (i.action != AlarmReceiver.ACTION_RING) return@mapNotNull null
        val at = i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0)
        key(i.getLongExtra(AlarmScheduler.EXTRA_ID, 0), at) to at
    }.toMap()

    /** The lifecycle rules, checked once the phone has had time to settle. */
    fun violations(): List<String> {
        val out = problems.toMutableList()
        val now = wall
        due.filter { armed.getValue(it) < now - 10 * 60_000 && it !in superseded }.forEach { k ->
            val r = rang[k] ?: 0
            val m = missed[k] ?: 0
            when {
                r == 0 && m == 0 -> out += "ring $k came due and neither rang nor was reported missed"
                r > 0 && m > 0 -> out += "ring $k rang and was also reported missed"
                m > 1 -> out += "ring $k reported missed $m times"
            }
        }
        ended.filter { it.value > 1 }.forEach { out += "ring ${it.key} ended unsolved ${it.value} times" }
        missed.filter { it.key !in armed }.forEach { out += "missed notice for ${it.key}, which was never armed" }
        return out
    }
}
