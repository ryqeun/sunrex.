package com.runes.sunrex.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One battery-saver step: what to do, and an optional shortcut that opens the right screen. */
private data class Step(val text: String, val action: String? = null, val open: ((Context) -> Unit)? = null)

private val LOCK_IN_RECENTS = "Open recent apps, press and hold Sunrex (or pull its card down) and tap Lock. Then \"clear all\" can't kill it."
private val appInfo = Step("", "App info", Permissions::openAppInfo)

/** Steps per brand. Menu names drift between phone versions, so each step says what to look for. */
private fun stepsFor(brand: String): Pair<String, List<Step>> = when (brand) {
    "vivo", "iqoo" -> "Vivo" to listOf(
        Step("Settings → Battery → Background power consumption management → Sunrex → Allow.", "Open", Permissions::openAutostartSetting),
        appInfo.copy(text = "App info → Autostart: on (if your phone shows it)."),
        Step(LOCK_IN_RECENTS),
    )
    "xiaomi", "redmi", "poco" -> "Xiaomi" to listOf(
        Step("Autostart: on for Sunrex.", "Open", Permissions::openAutostartSetting),
        appInfo.copy(text = "App info → Battery saver → No restrictions."),
        appInfo.copy(text = "App info → Other permissions → allow \"Show on Lock screen\" and \"Display pop-up windows while running in the background\"."),
        Step(LOCK_IN_RECENTS),
    )
    "samsung" -> "Samsung" to listOf(
        appInfo.copy(text = "App info → Battery → Unrestricted."),
        Step("Settings → Battery → Background usage limits: Sunrex must not be in Sleeping or Deep sleeping apps. Add it to Never sleeping apps."),
    )
    "oppo", "realme", "oneplus" -> brand.replaceFirstChar { it.uppercase() } to listOf(
        appInfo.copy(text = "App info → Battery → allow background activity and auto launch."),
        Step("Auto launch / Startup manager: on for Sunrex.", "Open", Permissions::openAutostartSetting),
        Step(LOCK_IN_RECENTS),
    )
    "tecno", "infinix", "itel" -> brand.replaceFirstChar { it.uppercase() } to listOf(
        Step("Phone Master → App management → Auto-start → Sunrex on.", "Open", Permissions::openAutostartSetting),
        appInfo.copy(text = "App info → Battery → don't restrict background activity."),
        Step(LOCK_IN_RECENTS),
    )
    "huawei", "honor" -> brand.replaceFirstChar { it.uppercase() } to listOf(
        Step("Settings → Battery → App launch → Sunrex → Manage manually, turn all three on.", "Open", Permissions::openAutostartSetting),
        Step(LOCK_IN_RECENTS),
    )
    else -> "phone" to listOf(
        appInfo.copy(text = "App info → Battery → Unrestricted (or \"Don't optimize\")."),
        Step(LOCK_IN_RECENTS),
    )
}

fun brandName(): String = stepsFor(Build.MANUFACTURER.lowercase()).first

@Composable
fun SetupGuide(doneLabel: String = "Done, it rang", onDone: () -> Unit) {
    val context = LocalContext.current
    val (name, steps) = stepsFor(Build.MANUFACTURER.lowercase())
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Make Sunrex unkillable on your $name", fontWeight = FontWeight.Bold)
            Text(
                "Your phone's battery saver freezes or force-closes apps, and a force-close erases alarms. Do these once. Menu names can differ a little.",
                style = MaterialTheme.typography.bodyMedium,
            )
            steps.forEachIndexed { i, step ->
                Text("${i + 1}. ${step.text}")
                if (step.open != null) OutlinedButton(onClick = { step.open.invoke(context) }) { Text(step.action ?: "Open") }
            }
            Text("${steps.size + 1}. Test it: tap \"Test alarm in 1 minute\", swipe Sunrex away, lock the phone. If it rings, you're set.")
            Button(onClick = onDone) { Text(doneLabel) }
        }
    }
}

private const val PREFS = "setup"
fun setupDone(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("done", false)
fun markSetupDone(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("done", true).apply()
