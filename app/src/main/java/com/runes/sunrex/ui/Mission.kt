package com.runes.sunrex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.alarm.MathMission
import java.time.LocalTime
import androidx.compose.ui.platform.LocalContext
import com.runes.sunrex.alarm.clockText

/** Math mission: solve [MathMission.PROBLEMS] sums to stop the alarm. */
@Composable
fun Mission(label: String, onSolved: () -> Unit) {
    var problem by remember { mutableStateOf(MathMission.next()) }
    var solved by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }

    fun submit() {
        if (typed.toIntOrNull() == problem.answer) {
            solved++
            wrong = false
            if (solved >= MathMission.PROBLEMS) return onSolved()
        } else {
            wrong = true
        }
        problem = MathMission.next()
        typed = ""
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val now = LocalTime.now()
            Text(clockText(now.hour, now.minute, android.text.format.DateFormat.is24HourFormat(LocalContext.current)), fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Text(label.ifBlank { "Up. Now. Please." }, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(16.dp))
            Text(
                if (wrong) "Wrong. Sunrex is disappointed. New one." else "Solve ${MathMission.PROBLEMS} to shut me up · ${solved + 1}/${MathMission.PROBLEMS}",
                style = MaterialTheme.typography.bodyLarge,
                color = if (wrong) Gold else MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            Text("${problem.text} =", fontSize = 48.sp, fontWeight = FontWeight.Bold)
            Text(typed.ifEmpty { "?" }, fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Gold)
            Spacer(Modifier.height(16.dp))
            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "✓"))
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { key ->
                        val desc = when (key) { "⌫" -> "Delete"; "✓" -> "Submit"; else -> key }
                        Button(
                            onClick = {
                                when (key) {
                                    "⌫" -> typed = typed.dropLast(1)
                                    "✓" -> if (typed.isNotEmpty()) submit()
                                    else -> if (typed.length < 4) typed += key
                                }
                            },
                            modifier = Modifier.weight(1f).height(64.dp).semantics { contentDescription = desc },
                            colors = if (key == "✓") ButtonDefaults.buttonColors() else
                                ButtonDefaults.buttonColors(containerColor = MaroonLight, contentColor = Cream),
                        ) { Text(key, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
