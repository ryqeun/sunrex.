package com.runes.sunrex.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.MemoryMission
import com.runes.sunrex.alarm.ShakeCounter
import kotlinx.coroutines.delay

/** Shake the phone: a big number counting down and a bar filling up. No permission needed. */
@Composable
internal fun Shakes(solved: Int, needed: Int, tight: Boolean, onBroken: () -> Unit, onStep: () -> Unit) {
    val context = LocalContext.current
    val step by rememberUpdatedState(onStep)
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val counter = ShakeCounter()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (counter.feed(e.values[0], e.values[1], e.values[2], e.timestamp / 1_000_000)) step()
            }

            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor == null || !sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)) onBroken()
        onDispose { sm?.unregisterListener(listener) }
    }
    Spacer(Modifier.height(if (tight) 12.dp else 28.dp))
    BigTime("${(needed - solved).coerceAtLeast(0)}", if (tight) 88.sp else 128.sp, Accent, Modifier.pop(solved))
    Text(stringResource(R.string.mission_shakes_left), style = MaterialTheme.typography.titleMedium)
    Box(Modifier.padding(vertical = if (tight) 16.dp else 32.dp).fillMaxWidth().height(20.dp).clip(MaterialTheme.shapes.small).background(Key)) {
        Box(Modifier.fillMaxWidth(solved / needed.toFloat()).fillMaxHeight().background(Action))
    }
}

/** Memory: some tiles light up, then go dark; tap the same ones. A wrong tile deals a new set, solved rounds stay. */
@Composable
internal fun Memory(level: Int, tight: Boolean, going: Going, onGoing: (Going) -> Unit, onStep: () -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    val lit = remember(round) { MemoryMission.deal(level) }
    var showing by remember(round) { mutableStateOf(true) }
    var left by remember(round) { mutableFloatStateOf(1f) }
    var found by remember(round) { mutableStateOf(emptySet<Int>()) }
    var misses by remember { mutableIntStateOf(0) }
    LaunchedEffect(round) {
        // Counted, not animated: how long is left is worth knowing with animations off too.
        repeat(BAR_STEPS) {
            delay(MemoryMission.SHOW_MS / BAR_STEPS)
            left = 1f - (it + 1f) / BAR_STEPS
        }
        showing = false
    }
    Text(
        stringResource(
            when {
                going == Going.WRONG && showing -> R.string.mission_memory_wrong
                showing -> R.string.mission_memory_look
                else -> R.string.mission_memory_tap
            },
            lit.size
        ),
        Modifier.padding(top = 4.dp, bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = if (going == Going.WRONG && showing) Accent else Soft
    )
    // Runs empty while the tiles show; afterwards only its room stays, so the tiles don't jump.
    Box(
        Modifier.padding(bottom = if (tight) 8.dp else 16.dp).width(200.dp).height(6.dp).clip(CircleShape).background(if (showing) Key else Color.Transparent)
    ) {
        if (showing) Box(Modifier.fillMaxWidth(left.coerceIn(0f, 1f)).fillMaxHeight().background(Action))
    }
    Column(Modifier.shakeNo(misses).widthIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(MemoryMission.SIDE) { y ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(MemoryMission.SIDE) { x ->
                    val i = y * MemoryMission.SIDE + x
                    val on = if (showing) i in lit else i in found
                    val said = stringResource(if (on) R.string.tile_lit else R.string.tile, i + 1)
                    Surface(
                        onClick = {
                            if (showing || i in found) return@Surface
                            onGoing(Going.NONE)
                            if (i in lit) {
                                found = found + i
                                if (found.size == lit.size) {
                                    round++
                                    onStep()
                                }
                            } else {
                                misses++
                                round++
                                onGoing(Going.WRONG)
                            }
                        },
                        modifier = Modifier.size(if (tight) 84.dp else 100.dp).pop(on).semantics { contentDescription = said },
                        shape = MaterialTheme.shapes.medium,
                        color = if (on) Action else Key,
                        content = {}
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(if (tight) 8.dp else 20.dp))
}

private const val BAR_STEPS = 18
