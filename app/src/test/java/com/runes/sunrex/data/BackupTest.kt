package com.runes.sunrex.data

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.R
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
    }

    @After fun close() = AppDatabase.reset()

    /** All <include>/<exclude> rules in a backup XML as "tag domain path". */
    private fun rules(res: Int): List<String> {
        val p = context.resources.getXml(res)
        val out = mutableListOf<String>()
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && (p.name == "include" || p.name == "exclude")) {
                out += "${p.name} ${p.getAttributeValue(null, "domain")} ${p.getAttributeValue(null, "path")}"
            }
        }
        return out
    }

    @Test
    fun onlyTheAlarmsDatabaseIsBackedUp() {
        assertEquals(listOf("include database sunrex.db", "include database sunrex.db"), rules(R.xml.data_extraction_rules))
        assertEquals(listOf("include database sunrex.db"), rules(R.xml.backup_rules))
    }

    @Test
    fun restoredAlarmsAreArmedImmediately() = runBlocking {
        AppDatabase.get(context).alarmDao().upsert(Alarm(hour = 7, minute = 0, days = 127))
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        assertTrue(alarms.scheduledAlarms.isEmpty())

        Robolectric.buildBackupAgent(RestoreAgent::class.java).create().get().onRestoreFinished()
        assertTrue("restored alarm not armed", alarms.scheduledAlarms.isNotEmpty())
    }
}
