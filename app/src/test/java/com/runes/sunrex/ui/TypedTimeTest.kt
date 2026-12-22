package com.runes.sunrex.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A8: typing the time instead of using the dial. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class TypedTimeTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule val rules: RuleChain = RuleChain.outerRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
                base.evaluate()
            }
        }
    }.around(compose)

    private var saved: Alarm? = null

    private fun open(hour: Int, minute: Int) {
        compose.setContent { SunrexTheme { AlarmEditor(Alarm(hour = hour, minute = minute), {}, { saved = it }, null) } }
        compose.onNodeWithText("Type the time instead").performClick()
    }

    private fun type(box: String, text: String) {
        compose.onNodeWithText(box).performClick()
        compose.onNodeWithText(box).performTextInput(text)
    }

    @Test
    fun typedTimeIsSaved() {
        open(7, 0)
        type("Hour", "6")
        type("Minute", "45")
        compose.onNodeWithText("PM").performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(18 to 45, saved!!.hour to saved!!.minute)
    }

    @Test
    fun aBoxLeftEmptyKeepsItsTime() {
        open(21, 30)
        compose.onNodeWithText("Hour").performClick() // emptied, nothing typed
        compose.onNodeWithText("Save").performClick()
        assertEquals(21 to 30, saved!!.hour to saved!!.minute)
    }

    @Test
    fun a24HourNumberSwitchesToPm() {
        open(7, 0)
        type("Hour", "19")
        compose.onNodeWithText("PM").assertIsSelected()
        compose.onNodeWithText("Save").performClick()
        assertEquals(19, saved!!.hour)
    }

    @Test
    fun nonsenseIsNotSavedAndSaysSo() {
        open(7, 0)
        type("Minute", "75")
        compose.onNodeWithText("That's not a time. Even I know that.").assertExists()
        compose.onNodeWithText("Save").performClick()
        assertNull(saved)
        type("Minute", "15") // the full box starts over
        compose.onNodeWithText("Save").performClick()
        assertEquals(7 to 15, saved!!.hour to saved!!.minute)
    }

    @Test
    fun aLeadingZeroKeepsPm() {
        open(21, 0)
        type("Hour", "0")
        compose.onNodeWithText("Hour").performTextInput("8")
        compose.onNodeWithText("Save").performClick()
        assertEquals(20, saved!!.hour)
    }

    @Test
    fun aMistyped13DoesNotSwitchToPm() {
        open(7, 0)
        type("Hour", "13")
        type("Hour", "10")
        compose.onNodeWithText("Save").performClick()
        assertEquals(10, saved!!.hour)
    }

    @Test
    fun minutesTypedAfterAmOrPmLeaveTheHourAlone() {
        open(7, 0)
        type("Hour", "19")
        compose.onNodeWithText("AM").performClick()
        type("Minute", "30")
        compose.onNodeWithText("Save").performClick()
        assertEquals(7 to 30, saved!!.hour to saved!!.minute)
    }

    @Test
    fun midnightTypedAsZeroThenPmIsNoon() {
        open(7, 0)
        type("Hour", "00")
        compose.onNodeWithText("PM").performClick()
        type("Minute", "15")
        compose.onNodeWithText("Save").performClick()
        assertEquals(12 to 15, saved!!.hour to saved!!.minute)
    }

    @Test
    fun aWrongNumberLeftBehindGoesBackToTheOldMinute() {
        open(7, 20)
        type("Minute", "75")
        compose.onNodeWithText("Hour").performClick()
        compose.onNodeWithText("Minute").performClick() // empties the box
        compose.onNodeWithText("Save").performClick()
        assertEquals(7 to 20, saved!!.hour to saved!!.minute)
    }

    @Test
    fun hoursOnBothClocks() {
        assertEquals(0, typedHour("12", is24 = false, pm = false))
        assertEquals(12, typedHour("12", is24 = false, pm = true))
        assertEquals(1, typedHour("1", is24 = true, pm = true))
        assertEquals(0, typedHour("0", is24 = false, pm = true))
        assertNull(typedHour("24", is24 = true, pm = false))
        assertNull(typedMinute("60"))
        assertEquals("12", hourText(0, is24 = false))
        assertEquals("00", hourText(0, is24 = true))
    }
}
