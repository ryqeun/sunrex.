package com.runes.sunrex.ui

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.NotificationManager
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.runes.sunrex.alarm.AlarmReceiver
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.RingService
import kotlinx.coroutines.delay
import com.runes.sunrex.alarm.RingState
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Full-screen ringing screen, shown over the lock screen. */
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Opened from the fallback notification: start the sound now that we are in the foreground.
        if (!RingState.ringing.value && intent.hasExtra(AlarmScheduler.EXTRA_ID)) {
            getSystemService(NotificationManager::class.java).cancel(AlarmReceiver.FALLBACK_ID)
            try {
                ContextCompat.startForegroundService(this, Intent(this, RingService::class.java).putExtras(intent))
            } catch (e: Exception) {
                EventLog.add(this, "ring screen could not start sound: $e")
            }
        }

        setContent {
            var waited by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { delay(3000); waited = true }
            SunrexTheme {
                val ringing by RingState.ringing.collectAsState()
                val label by RingState.label.collectAsState()
                LaunchedEffect(ringing, waited) { if (!ringing && waited) finish() }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.fillMaxSize().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
                            fontSize = 80.sp, fontWeight = FontWeight.Bold,
                        )
                        Text(label.ifBlank { "Up. Now. Please." }, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(64.dp))
                        Button(
                            onClick = { RingService.stop(this@RingActivity) },
                            modifier = Modifier.fillMaxWidth().height(96.dp),
                        ) {
                            Text("Stop", fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
