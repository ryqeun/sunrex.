package com.runes.sunrex.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.alarm.PermissionState.Item
import com.runes.sunrex.data.Alarm
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** D6: what the home card shows, in order of what matters most. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeMoodTest {
    private val noon = ZonedDateTime.now(ZoneId.systemDefault()).withHour(12).withMinute(0).toInstant().toEpochMilli()
    private val night = ZonedDateTime.now(ZoneId.systemDefault()).withHour(23).withMinute(0).toInstant().toEpochMilli()
    private val alarm = Alarm(id = 1, hour = 7, minute = 0, days = 0b1111111)
    private val none = Wins.State(0, 0)

    @Test
    fun forceCloseBeatsEverything() {
        assertEquals(HomeMood.Killed, homeMood(emptyList(), listOf(Item.NOTIFICATIONS, Item.NOT_KILLED), none, noon))
    }

    @Test
    fun noAlarmsKeepsTheEmptyTextEvenWithSetupWarnings() {
        assertEquals(HomeMood.Empty, homeMood(emptyList(), listOf(Item.NOTIFICATIONS), none, noon))
    }

    @Test
    fun warningsWorrySunrexButKeepTheCountdown() {
        val worried = homeMood(listOf(alarm), listOf(Item.EXACT), none, noon)
        val calm = homeMood(listOf(alarm), emptyList(), none, noon)
        assertTrue(worried is HomeMood.Next && worried.worried)
        assertTrue(calm is HomeMood.Next && !calm.worried)
        assertEquals((calm as HomeMood.Next).at, (worried as HomeMood.Next).at)
    }

    @Test
    fun allOffSleeps() {
        assertEquals(HomeMood.AllOff, homeMood(listOf(alarm.copy(enabled = false)), emptyList(), none, noon))
    }

    @Test
    fun aRecentWinShowsTheStreakThenFadesAfterThreeHours() {
        val won = homeMood(listOf(alarm), emptyList(), Wins.State(noon - 60_000, 4), noon)
        assertTrue(won is HomeMood.Won && won.streak == 4)
        assertTrue(homeMood(listOf(alarm), emptyList(), Wins.State(noon - 4 * 3_600_000L, 4), noon) is HomeMood.Next)
    }

    @Test
    fun aHolidaySleepsUnlessAOneTimeAlarmRingsFirst() {
        val until = com.runes.sunrex.alarm.Holiday.until(7)
        val away = alarm.copy(pauseUntil = until)
        assertEquals(until, (homeMood(listOf(away), emptyList(), none, noon) as HomeMood.Away).until)
        assertTrue(homeMood(listOf(away, alarm.copy(id = 2, days = 0)), emptyList(), none, noon) is HomeMood.Next)
    }

    @Test
    fun allOffAndAMorningWonStayWhatTheyAreWithWarnings() {
        assertEquals(HomeMood.AllOff, homeMood(listOf(alarm.copy(enabled = false)), listOf(Item.EXACT), none, noon))
        assertTrue(homeMood(listOf(alarm), listOf(Item.EXACT), Wins.State(noon - 60_000, 1), noon) is HomeMood.Won)
    }

    @Test
    fun nightCountdownYawns() {
        val day = homeMood(listOf(alarm), emptyList(), none, noon)
        val late = homeMood(listOf(alarm), emptyList(), none, night)
        assertTrue(day is HomeMood.Next && !day.night)
        assertTrue(late is HomeMood.Next && late.night)
    }

    @Test
    fun winsCountMorningsInARowAndResetAfterAGap() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val day = 86_400_000L
        Wins.record(c, noon - 2 * day)
        Wins.record(c, noon - day)
        Wins.record(c, noon - day + 60_000) // twice the same day counts once
        Wins.record(c, noon)
        assertEquals(3, Wins.read(c, noon).streak)
        assertEquals(3, Wins.read(c, noon + day).streak) // tomorrow morning the run is still alive
        assertEquals(0, Wins.read(c, noon + 2 * day).streak) // a day missed
        Wins.record(c, noon + 3 * day)
        assertEquals(1, Wins.read(c, noon + 3 * day).streak)
    }
}
