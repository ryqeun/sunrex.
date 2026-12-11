package com.runes.sunrex.alarm

import com.runes.sunrex.data.Alarm
import java.time.Instant
import java.time.ZoneId
import java.util.Random
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * L1: random ring lifecycles on a simulated phone ([RingWorld]), each from its own seed. Rules checked:
 * every armed ring that comes due either rings (with the mission) or gets exactly one missed notice, never both,
 * never twice, never silently gone; a solved ring never comes back; the snooze count never goes back within one
 * wake-up; at most one wake check per solved mission. A failing seed is shrunk to its shortest failing steps.
 *
 * Sequences per run: system property `lifecycle.sequences` (CI: 20 000); first seed: `lifecycle.seed`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingLifecyclePropertyTest {
    private val zone0: TimeZone = TimeZone.getDefault()

    @After fun restore() {
        TimeZone.setDefault(zone0)
        WallClock.source = System::currentTimeMillis
        RingTrace.listener = null
        StandbyService.enabled = com.runes.sunrex.BuildConfig.STANDBY_SERVICE
    }

    @Test
    fun ringLifecycleRulesHoldForRandomSequences() {
        val n = System.getProperty("lifecycle.sequences")?.toIntOrNull() ?: DEFAULT_SEQUENCES
        val first = System.getProperty("lifecycle.seed")?.toLongOrNull() ?: 1L
        val world = RingWorld()
        val failures = mutableListOf<String>()
        for (seed in first until first + n) {
            val plan = Plan.random(seed)
            val bad = run(world, plan)
            if (bad.isNotEmpty()) {
                val small = shrink(world, plan)
                failures += "seed $seed: ${run(world, small).first()}\n  shortest: $small\n  trace:\n${replay(small)}"
                if (failures.size >= MAX_REPORTED) break
            }
        }
        if (failures.isNotEmpty()) fail("${failures.size} failing sequence(s) of $n:\n" + failures.joinToString("\n\n"))
    }

    companion object {
        private const val DEFAULT_SEQUENCES = 300
        private const val MAX_REPORTED = 3

        fun run(world: RingWorld, plan: Plan): List<String> {
            world.reset()
            world.start(plan.start, plan.zone)
            return try {
                plan.alarms.forEach { world.addAlarm(it) }
                plan.steps.forEach { it.apply(world) }
                finish(world)
                world.violations()
            } catch (e: Throwable) {
                listOf("exception: $e\n" + e.stackTrace.take(12).joinToString("\n") { "    at $it" })
            }
        }

        /** The phone settles: unlocked, app opened, rings answered, wake checks confirmed, a few hours later. */
        private fun finish(w: RingWorld) {
            w.unlock()
            w.database(up = true)
            w.batteryLow(false)
            w.openApp()
            answer(w, FINISH_MINUTES)
            w.openApp()
            answer(w, 15) // rings still in line get their turn
            w.openApp()
        }
        private const val FINISH_MINUTES = 5 * 60

        private fun answer(w: RingWorld, minutes: Int) = repeat(minutes) {
            w.advance(60_000)
            if (w.ringing) w.solve()
            w.confirmAwake()
        }

        fun replay(plan: Plan): String {
            val lines = StringBuilder()
            val w = RingWorld { lines.append(it).append('\n') }
            run(w, plan)
            return lines.lines().takeLast(150).joinToString("\n")
        }

        /** Drops steps (and then alarms) one at a time while the sequence still fails. */
        fun shrink(world: RingWorld, plan: Plan): Plan {
            var best = plan
            var changed = true
            while (changed) {
                changed = false
                for (i in best.steps.indices.reversed()) {
                    val smaller = best.copy(steps = best.steps.filterIndexed { j, _ -> j != i })
                    if (run(world, smaller).isNotEmpty()) {
                        best = smaller
                        changed = true
                        break
                    }
                }
                if (!changed && best.alarms.size > 1) {
                    for (i in best.alarms.indices) {
                        val smaller = best.copy(alarms = best.alarms.filterIndexed { j, _ -> j != i })
                        if (run(world, smaller).isNotEmpty()) {
                            best = smaller
                            changed = true
                            break
                        }
                    }
                }
            }
            return best
        }
    }
}

/** One phone's story: where it starts, its alarms, then what happens. */
data class Plan(val start: Long, val zone: String, val alarms: List<Alarm>, val steps: List<Step>) {
    override fun toString() = "start ${Instant.ofEpochMilli(start)} $zone, alarms ${
        alarms.joinToString { "%02d:%02d days %d snooze %dx%d".format(it.hour, it.minute, it.days, it.snoozeCount, it.snoozeMinutes) }
    }, steps $steps"

    companion object {
        private val ZONES = listOf("UTC", "America/New_York", "Europe/Berlin", "Australia/Sydney", "Asia/Dhaka", "America/Los_Angeles")

        /** DST changes in 2027 (UTC), plus ordinary days: the start is a few hours before one of these. */
        private val EDGES = listOf(
            "2027-03-14T07:00:00Z",
            "2027-11-07T06:00:00Z", // US
            "2027-03-28T01:00:00Z",
            "2027-10-31T01:00:00Z", // EU
            "2027-04-03T16:00:00Z",
            "2027-10-02T16:00:00Z", // Sydney
            "2027-06-15T12:00:00Z",
            "2027-01-10T23:30:00Z"
        ).map { Instant.parse(it).toEpochMilli() }
        private val JUMPS_MIN = longArrayOf(-1440, -120, -30, -3, -1, 1, 2, 3, 5, 30, 120, 1440)

        fun random(seed: Long): Plan {
            val r = Random(seed)
            val zone = ZONES[r.nextInt(ZONES.size)]
            val start = EDGES[r.nextInt(EDGES.size)] - r.nextInt(6 * 60) * 60_000L - r.nextInt(60) * 1000L
            val alarms = List(1 + r.nextInt(3)) {
                val t = Instant.ofEpochMilli(start + (2 + r.nextInt(300)) * 60_000L).atZone(ZoneId.of(zone))
                Alarm(
                    hour = t.hour,
                    minute = t.minute,
                    days = when (r.nextInt(3)) {
                        0 -> 0
                        1 -> 127
                        else -> 1 + r.nextInt(127)
                    },
                    label = "a$it",
                    snoozeCount = r.nextInt(4),
                    snoozeMinutes = if (r.nextBoolean()) 5 else 10
                )
            }
            val steps = mutableListOf<Step>()
            var locked = false
            repeat(6 + r.nextInt(16)) {
                val wait = when (r.nextInt(10)) {
                    in 0..3 -> 5_000L + r.nextInt(120) * 1000L
                    in 4..7 -> r.nextInt(45) * 60_000L
                    else -> r.nextInt(5 * 60) * 60_000L
                }
                steps += Step.Wait(wait)
                val s = when (r.nextInt(22)) {
                    0, 1, 2, 3 -> Step.Solve(dieBeforeStop = false)
                    4 -> Step.Solve(dieBeforeStop = true)
                    5, 6 -> Step.Snooze
                    7 -> Step.Confirm
                    8 -> Step.OpenApp
                    9 -> Step.Kill(androidRestarts = r.nextBoolean())
                    10 -> Step.Crash
                    11 -> Step.ForceStop
                    12 -> Step.Reboot
                    13, 14 -> Step.MoveClock(JUMPS_MIN[r.nextInt(JUMPS_MIN.size)] * 60_000L)
                    15 -> Step.Zone(ZONES[r.nextInt(ZONES.size)])
                    16 -> Step.Database(up = false)
                    17 -> Step.Database(up = true)
                    18 -> Step.Battery(low = r.nextBoolean())
                    19 -> Step.Unlock
                    else -> Step.Wait(0)
                }
                if (s == Step.Reboot) locked = true
                if (s == Step.Unlock) locked = false
                steps += s
            }
            if (locked) steps += Step.Unlock
            return Plan(start, zone, alarms, steps.filter { it != Step.Wait(0) })
        }
    }
}

sealed class Step {
    abstract fun apply(w: RingWorld)

    data class Wait(val ms: Long) : Step() {
        override fun apply(w: RingWorld) = w.advance(ms)
        override fun toString() = "wait ${ms / 1000}s"
    }
    data class Solve(val dieBeforeStop: Boolean) : Step() {
        override fun apply(w: RingWorld) = w.solve(dieBeforeStop)
        override fun toString() = if (dieBeforeStop) "solve+die" else "solve"
    }
    object Snooze : Step() {
        override fun apply(w: RingWorld) = w.snooze()
        override fun toString() = "snooze"
    }
    object Confirm : Step() {
        override fun apply(w: RingWorld) = w.confirmAwake()
        override fun toString() = "confirm"
    }
    object OpenApp : Step() {
        override fun apply(w: RingWorld) = w.openApp()
        override fun toString() = "open app"
    }
    data class Kill(val androidRestarts: Boolean) : Step() {
        override fun apply(w: RingWorld) = w.kill(androidRestarts)
        override fun toString() = if (androidRestarts) "kill" else "kill(no restart)"
    }
    object Crash : Step() {
        override fun apply(w: RingWorld) = w.crash()
        override fun toString() = "crash"
    }
    object ForceStop : Step() {
        override fun apply(w: RingWorld) = w.forceStop()
        override fun toString() = "force-stop"
    }
    object Reboot : Step() {
        override fun apply(w: RingWorld) = w.reboot()
        override fun toString() = "reboot"
    }
    object Unlock : Step() {
        override fun apply(w: RingWorld) = w.unlock()
        override fun toString() = "unlock"
    }
    data class MoveClock(val ms: Long) : Step() {
        override fun apply(w: RingWorld) = w.moveClock(ms)
        override fun toString() = "clock ${if (ms > 0) "+" else ""}${ms / 60_000}min"
    }
    data class Zone(val zone: String) : Step() {
        override fun apply(w: RingWorld) = w.changeZone(zone)
        override fun toString() = "zone $zone"
    }
    data class Database(val up: Boolean) : Step() {
        override fun apply(w: RingWorld) = w.database(up)
        override fun toString() = if (up) "db up" else "db down"
    }
    data class Battery(val low: Boolean) : Step() {
        override fun apply(w: RingWorld) = w.batteryLow(low)
        override fun toString() = if (low) "battery low" else "battery ok"
    }
}
