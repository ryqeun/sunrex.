package com.runes.sunrex.ui

import android.app.Application
import android.content.ComponentName
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.R
import com.runes.sunrex.alarm.DeviceStorage
import com.runes.sunrex.alarm.MissionPick
import com.runes.sunrex.alarm.MissionProgress
import com.runes.sunrex.alarm.Snooze
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

/** The missions played through their real screen: each can be finished, none can be cheated, and sums are always a way out. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class MissionScreenTest {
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

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private var solved = 0
    private var snoozed = 0

    @Before fun clean() {
        DeviceStorage.prefs(app, "mission").edit().clear().commit()
        compose.mainClock.autoAdvance = false // Sunrex never stops breathing: waiting for "idle" would wait for ever
    }

    private fun pump(ms: Long = 300) {
        compose.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idle()
        compose.mainClock.advanceTimeBy(50)
    }

    private fun show(kind: MissionPick.Kind, level: Int = 1, snoozes: Int = 0) {
        compose.setContent {
            SunrexTheme { Mission("Gym", Snooze(1, snoozes, 5, 0), "k", MissionPick(kind, level), { snoozed++ }) { solved++ } }
        }
        pump()
    }

    private fun press(node: androidx.compose.ui.test.SemanticsNodeInteraction) {
        node.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        pump()
    }

    private fun text(id: Int, vararg a: Any) = compose.onNodeWithText(app.getString(id, *a))

    private fun lit() = (1..9).filter { compose.onAllNodes(hasContentDescription(app.getString(R.string.tile_lit, it))).fetchSemanticsNodes().isNotEmpty() }

    private fun tile(i: Int) = compose.onNodeWithContentDescription(app.getString(R.string.tile, i))

    /** Reads the sum off the screen and types it on the keypad, like the emulator tests do. */
    private fun sum(right: Boolean = true) {
        val q = compose.onAllNodesWithText(" =", substring = true).fetchSemanticsNodes().first()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text
        val (a, op, b) = q.removeSuffix(" =").split(" ")
        val answer = when (op) {
            "+" -> a.toInt() + b.toInt()
            "×" -> a.toInt() * b.toInt()
            else -> a.toInt() - b.toInt()
        }
        (if (right) answer else answer + 1).toString().forEach { press(compose.onNodeWithContentDescription("$it")) }
        press(compose.onNodeWithContentDescription(app.getString(R.string.key_submit)))
    }

    @Test
    fun memoryIsSolvedByTappingTheTilesThatWereLit() {
        show(MissionPick.Kind.MEMORY)
        repeat(3) {
            assertEquals(0, solved)
            val want = lit()
            assertEquals(4, want.size)
            press(compose.onNodeWithContentDescription(app.getString(R.string.tile_lit, want[0]))) // still showing: does nothing
            pump(2_000)
            assertEquals("dark again", emptyList<Int>(), lit())
            want.forEach { press(tile(it)) }
        }
        assertEquals(1, solved)
    }

    @Test
    fun aWrongTileDealsNewOnesAndKeepsTheRounds() {
        show(MissionPick.Kind.MEMORY)
        val want = lit()
        pump(2_000)
        want.forEach { press(tile(it)) }
        assertEquals(1, MissionProgress.load(app, "k"))
        val second = lit()
        pump(2_000)
        press(tile((1..9).first { it !in second }))
        text(R.string.mission_memory_wrong).assertExists()
        assertEquals("a new set lights up", 4, lit().size)
        assertEquals(1, MissionProgress.load(app, "k"))
    }

    private fun motionSensor(): Sensor = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)
        .also { shadowOf(app.getSystemService(SensorManager::class.java)).addSensor(it) }

    @Test
    fun aPhoneThatCantFeelShakingAsksForSumsByItself() {
        show(MissionPick.Kind.SHAKE, level = 0, snoozes = 1)
        text(R.string.mission_no_sensor).assertExists()
        repeat(3) {
            assertEquals(0, solved)
            sum()
        }
        assertEquals(1, solved)
    }

    @Test
    fun shakingCountsDownToSolvedAndNothingElseDoes() {
        val sensor = motionSensor()
        val sensors = shadowOf(app.getSystemService(SensorManager::class.java))
        show(MissionPick.Kind.SHAKE, level = 0)
        var t = 1_000_000_000L
        fun feel(x: Float) {
            t += 300_000_000L
            sensors.sendSensorEventToListeners(SensorEventBuilder.newBuilder().setSensor(sensor).setTimestamp(t).setValues(floatArrayOf(x, 0f, 9.8f)).build())
            pump(20)
        }
        repeat(20) { feel(3f) }
        assertEquals(0, solved)
        repeat(14) { feel(25f) }
        assertEquals(0, solved)
        feel(25f)
        assertEquals(1, solved)
    }

    @Test
    fun typingTheSentenceSolvesItAndATypoSaysSo() {
        show(MissionPick.Kind.TYPE, level = 0)
        val all = app.resources.getStringArray(R.array.type_sentences)
        val sentence = all.single { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        val box = compose.onNode(androidx.compose.ui.test.hasSetTextAction())
        fun type(s: String) {
            box.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString(s)) }
            pump()
        }
        type("zz")
        text(R.string.mission_typo).assertExists()
        type(sentence.dropLast(4))
        assertEquals(0, solved)
        type(sentence.lowercase().replace(".", "").replace("'", "")) // capitals and dots don't count
        assertEquals(1, solved)
    }

    @Test
    fun sumsAreTheWayOutAndNeverAShorterOne() {
        motionSensor()
        show(MissionPick.Kind.SHAKE, level = 0)
        press(text(R.string.mission_sums_instead))
        repeat(3) {
            assertEquals(0, solved)
            sum()
        }
        assertEquals(1, solved)
    }

    @Test
    fun hardSumsMultiplyAndAWrongAnswerCountsForNothing() {
        show(MissionPick.Kind.MATH, level = 2)
        sum(right = false)
        text(R.string.mission_wrong).assertExists()
        repeat(3) { sum() }
        assertEquals(1, solved)
    }

    @Test
    fun aSnoozeCostsOneSumAndChangingYourMindLosesNothing() {
        show(MissionPick.Kind.MATH, snoozes = 2)
        repeat(2) { sum() }
        press(text(R.string.mission_snooze_left, 5, 2))
        press(text(R.string.mission_never_mind))
        text(R.string.mission_progress, 3, 3, 3).assertExists()
        press(text(R.string.mission_snooze_left, 5, 2))
        sum()
        assertEquals(listOf(1, 0), listOf(snoozed, solved))
    }
}
