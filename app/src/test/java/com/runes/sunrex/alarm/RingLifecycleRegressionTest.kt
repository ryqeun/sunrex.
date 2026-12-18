package com.runes.sunrex.alarm

import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import java.time.Instant
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * L1: the shortest failing sequences the ring lifecycle property test found, kept as fixed regression cases.
 * Each was a real reliability bug (RELIABILITY rows 61–72) or a simulator rule that needed to be stated.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class RingLifecycleRegressionTest(private val name: String, private val story: String) {
    private val zone0: TimeZone = TimeZone.getDefault()

    @After fun restore() {
        TimeZone.setDefault(zone0)
        WallClock.source = System::currentTimeMillis
        RingTrace.listener = null
        StandbyService.enabled = com.runes.sunrex.BuildConfig.STANDBY_SERVICE
    }

    @Test
    fun lifecycleRulesHold() {
        val plan = parse(story)
        val bad = RingLifecyclePropertyTest.run(RingWorld(), plan)
        val events = if (bad.isEmpty()) {
            ""
        } else {
            "\n  app log:\n" +
                EventLog.read(ApplicationProvider.getApplicationContext()).lines().takeLast(60).joinToString("\n")
        }
        assertEquals("$name\n  $plan\n${if (bad.isEmpty()) "" else RingLifecyclePropertyTest.replay(plan)}$events", emptyList<String>(), bad)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases() = listOf(
            arrayOf(
                "a ring that rang, then waited behind a newer time of the same alarm, is not also reported missed",
                "start 2027-04-03T13:37:25Z Europe/Berlin, alarms 18:31 days 98 snooze 2x5, steps [wait 540s, wait 101s, wait 16500s, zone UTC, wait 1560s, kill, wait 2520s, crash]"
            ),
            arrayOf(
                "two wake-ups of one alarm snoozing at once each keep their own snooze count (checker rule)",
                "start 2027-06-15T11:55:42Z Asia/Dhaka, alarms 18:16 days 127 snooze 1x5, 21:39 days 127 snooze 3x5, steps [clock +1440min, wait 720s, clock +1440min, snooze, wait 3840s, snooze, wait 1500s, solve, snooze]"
            ),
            arrayOf(
                "a ring waiting in line is not reported missed while it waits",
                "start 2027-03-27T20:31:05Z America/New_York, alarms 17:30 days 52 snooze 3x10, 18:08 days 116 snooze 0x5, steps [wait 5580s, wait 900s]"
            ),
            arrayOf(
                "a solved ring stays solved when the app dies before the ring stops",
                "start 2027-04-03T10:29:59Z Europe/Berlin, alarms 14:13 days 0 snooze 2x10, steps [wait 12660s, solve+die]"
            ),
            arrayOf(
                "a solved ring in line stays solved after a restart",
                "start 2027-06-15T06:51:20Z Australia/Sydney, alarms 18:25 days 127 snooze 2x10, 17:19 days 0 snooze 1x10, steps [wait 8820s, solve+die, wait 600s]"
            ),
            arrayOf(
                "a solved ring stays solved: two alarms, then the app dies",
                "start 2027-10-02T12:59:05Z Australia/Sydney, alarms 00:55 days 88 snooze 1x5, 00:41 days 0 snooze 0x5, steps [wait 9300s, solve+die, wait 1440s]"
            ),
            arrayOf(
                "a ring the clock jumped past is caught up once, never both rung and reported",
                "start 2027-03-28T00:56:33Z America/New_York, alarms 01:01 days 127 snooze 0x5, steps [clock +1440min]"
            ),
            arrayOf(
                "a catch-up erased by a force-stop is reported missed",
                "start 2027-03-14T04:52:27Z Australia/Sydney, alarms 15:58 days 115 snooze 3x5, steps [clock +120min, force-stop]"
            ),
            arrayOf(
                "a re-arm right after a due time doesn't replace today's ring",
                "start 2027-10-30T23:42:34Z UTC, alarms 00:33 days 127 snooze 0x5, steps [wait 105s, wait 2460s, wait 240s, clock +5min]"
            ),
            arrayOf(
                "a long ring ending at low battery is reported once",
                "start 2027-03-14T03:43:47Z UTC, alarms 07:16 days 127 snooze 2x10, steps [wait 2160s, wait 780s, wait 11820s, battery low, wait 120s]"
            ),
            arrayOf(
                "a ring moved by a zone change while force-stopped is not counted as lost",
                "start 2027-06-15T10:25:17Z Australia/Sydney, alarms 01:04 days 100 snooze 1x10, steps [force-stop, zone UTC]"
            ),
            arrayOf(
                "a ring waiting in line across a clock change and a reboot still rings or is reported",
                "start 2027-06-15T10:38:55Z America/Los_Angeles, alarms 06:13 days 127 snooze 3x5, 06:55 days 0 snooze 0x10, steps [wait 14940s, clock -1440min, reboot, clock +1440min]"
            ),
            arrayOf(
                "a ring dropped from the line after 3 hours is reported once, across restarts",
                "start 2027-10-30T20:50:02Z America/New_York, alarms 18:21 days 0 snooze 1x10, 18:26 days 0 snooze 1x5, 20:35 days 32 snooze 2x10, steps [wait 13800s, solve+die, wait 2460s, wait 2640s, crash, wait 66s, reboot]"
            ),
            arrayOf(
                "a ring in line behind a solved ring isn't reported missed when the app dies",
                "start 2027-10-02T10:54:36Z Europe/Berlin, alarms 17:04 days 127 snooze 3x5, 15:34 days 0 snooze 3x10, 12:57 days 0 snooze 1x10, steps [wait 8400s, wait 15240s, wait 1740s, wait 1680s, solve+die]"
            ),
            arrayOf(
                "a real ring replaces a pending wake re-ring",
                "start 2027-03-27T20:03:13Z Europe/Berlin, alarms 21:12 days 0 snooze 1x5, 21:36 days 127 snooze 2x10, 03:00 days 0 snooze 3x10, steps [wait 1440s, wait 1620s, wait 2160s, wait 13320s, snooze, wait 360s, solve+die, wait 2040s]"
            ),
            arrayOf(
                "a ring that ended unsolved doesn't come back after a crash",
                "start 2027-10-31T00:23:07Z Asia/Dhaka, alarms 07:59 days 0 snooze 2x10, 07:06 days 84 snooze 0x10, steps [wait 10620s, clock +2min, wait 11820s, crash]"
            ),
            arrayOf(
                "a solved snooze doesn't ring again when the clock is moved back",
                "start 2027-10-02T10:30:02Z America/Los_Angeles, alarms 05:49 days 0 snooze 3x10, steps [wait 16620s, snooze, wait 840s, clock -30min, solve, wait 14160s]"
            ),
            arrayOf(
                "a solved ring doesn't queue again when the clock is moved back",
                "start 2027-06-15T10:14:42Z America/Los_Angeles, alarms 03:55 days 0 snooze 2x10, 06:19 days 127 snooze 1x10, steps [wait 11700s, snooze, clock -30min, solve, wait 12540s]"
            ),
            arrayOf(
                "the snooze count doesn't go back when the clock is moved back",
                "start 2027-10-02T12:39:03Z Australia/Sydney, alarms 23:03 days 127 snooze 3x5, steps [wait 1740s, clock -120min, wait 6300s, snooze, wait 2640s, solve, snooze]"
            ),
            arrayOf(
                "a solved ring stays solved after the clock goes back a day and forward again",
                "start 2027-03-27T21:32:21Z UTC, alarms 00:16 days 98 snooze 0x10, steps [wait 12480s, clock -120min, clock -1440min, clock +1440min]"
            ),
            arrayOf(
                "a reported ring isn't reported again after the clock is moved back (reboot)",
                "start 2027-03-14T05:18:32Z America/Los_Angeles, alarms 22:25 days 127 snooze 3x10, steps [wait 1500s, force-stop, wait 2640s, reboot, unlock, clock -120min]"
            ),
            arrayOf(
                "a reported ring isn't reported again after the clock is moved back (app opened)",
                "start 2027-04-03T10:32:13Z Australia/Sydney, alarms 01:24 days 0 snooze 3x10, steps [wait 1500s, wait 1200s, force-stop, wait 11940s, open app, clock -120min]"
            ),
            arrayOf(
                "a ring moved by a zone change after a force-stop follows the new zone",
                "start 2027-11-07T05:52:49Z Europe/Berlin, alarms 10:22 days 0 snooze 2x5, steps [force-stop, zone America/Los_Angeles, wait 12720s, clock -120min]"
            ),
            arrayOf(
                "a forward clock move undone while force-stopped leaves the ring ahead",
                "start 2027-03-14T05:40:25Z UTC, alarms 07:45 days 127 snooze 0x10, steps [wait 780s, force-stop, wait 720s, wait 2580s, wait 1740s, clock +30min, wait 87s, clock -120min, open app, zone Australia/Sydney]"
            ),
            arrayOf(
                "a ring waiting in line when the app is killed and force-stopped still rings or is reported",
                "start 2027-04-03T14:18:01Z Asia/Dhaka, alarms 21:13 days 127 snooze 3x5, 21:09 days 119 snooze 1x5, " +
                    "23:18 days 0 snooze 3x5, steps [wait 15660s, wait 115s, wait 83s, wait 2280s, kill(no restart), " +
                    "zone Europe/Berlin, force-stop, wait 1200s, wait 1200s, wait 1080s]"
            ),
            arrayOf(
                "a catch-up after the clock jumped a day ahead rings its full 3 hours",
                "start 2027-10-02T10:07:51Z Europe/Berlin, alarms 13:13 days 127 snooze 0x10, 14:24 days 27 snooze 0x10, " +
                    "12:19 days 0 snooze 0x5, steps [clock +1440min, wait 780s, clock +5min, wait 13920s]"
            ),
            arrayOf(
                "a wake re-ring erased by a force-stop is re-armed or reported",
                "start 2027-04-03T12:04:40Z Australia/Sydney, alarms 02:15 days 0 snooze 0x5, " +
                    "steps [clock -120min, wait 6660s, wait 17100s, solve+die, wait 104s, wait 76s, force-stop, confirm]"
            ),
            arrayOf(
                "two clock jumps past the same alarm: one catch-up ring covers both times",
                "start 2027-11-07T05:05:31Z America/New_York, alarms 04:52 days 0 snooze 2x10, steps [clock +1440min, clock +1440min]"
            ),
            arrayOf(
                "a ring that starts late keeps its alarm's next time if that came due while it waited",
                "start 2027-10-02T14:41:05Z America/Los_Angeles, alarms 11:48 days 103 snooze 1x5, 08:48 days 43 snooze 3x10, " +
                    "steps [wait 5760s, clock +1440min, wait 15840s]"
            ),
            arrayOf(
                "a snooze erased by a force-stop is reported when a reboot and a new snooze reuse its slot before unlock",
                "start 2027-01-10T20:12:01Z UTC, alarms 22:15 days 127 snooze 2x5, " +
                    "steps [wait 8040s, snooze, force-stop, wait 300s, reboot, clock +1440min, wait 61s, snooze]"
            ),
            arrayOf(
                "the same with two alarms in line and a restart before the first snooze",
                "start 2027-10-02T10:14:39Z America/New_York, alarms 07:00 days 127 snooze 1x5, 07:11 days 127 snooze 3x5, " +
                    "steps [wait 4740s, kill, wait 1800s, snooze, force-stop, wait 12180s, reboot, clock +1440min, wait 2040s, snooze]"
            ),
            arrayOf(
                "a queued catch-up reported missed after a restart in a new zone keeps its alarm's next time",
                "start 2027-03-27T23:37:54Z America/Los_Angeles, alarms 21:20 days 102 snooze 0x5, 21:18 days 127 snooze 0x10, " +
                    "steps [wait 720s, wait 1440s, wait 6780s, clock +1440min, wait 1860s, db down, wait 3900s, zone Asia/Dhaka, solve+die, wait 2280s]"
            )
        )

        private val STORY = Regex("""start (\S+) (\S+), alarms (.*), steps \[(.*)]""")
        private val ALARM = Regex("""(\d\d):(\d\d) days (\d+) snooze (\d)x(\d+)""")

        /** Reads a plan back from the form the property test prints it in. */
        fun parse(s: String): Plan {
            val (start, zone, alarms, steps) = STORY.matchEntire(s)!!.destructured
            return Plan(
                Instant.parse(start).toEpochMilli(),
                zone,
                ALARM.findAll(alarms).mapIndexed { i, m ->
                    val (h, min, days, count, len) = m.destructured
                    Alarm(hour = h.toInt(), minute = min.toInt(), days = days.toInt(), label = "a$i", snoozeCount = count.toInt(), snoozeMinutes = len.toInt())
                }.toList(),
                steps.split(", ").filter { it.isNotBlank() }.map(::step)
            )
        }

        private fun step(s: String): Step = when {
            s.startsWith("wait ") -> Step.Wait(s.removePrefix("wait ").removeSuffix("s").toLong() * 1000)
            s.startsWith("clock ") -> Step.MoveClock(s.removePrefix("clock ").removeSuffix("min").toLong() * 60_000)
            s.startsWith("zone ") -> Step.Zone(s.removePrefix("zone "))
            s == "solve" -> Step.Solve(dieBeforeStop = false)
            s == "solve+die" -> Step.Solve(dieBeforeStop = true)
            s == "snooze" -> Step.Snooze
            s == "confirm" -> Step.Confirm
            s == "open app" -> Step.OpenApp
            s == "kill" -> Step.Kill(androidRestarts = true)
            s == "kill(no restart)" -> Step.Kill(androidRestarts = false)
            s == "crash" -> Step.Crash
            s == "force-stop" -> Step.ForceStop
            s == "reboot" -> Step.Reboot
            s == "unlock" -> Step.Unlock
            s == "db up" -> Step.Database(up = true)
            s == "db down" -> Step.Database(up = false)
            s == "battery low" -> Step.Battery(low = true)
            s == "battery ok" -> Step.Battery(low = false)
            else -> error("unknown step: $s")
        }
    }
}
