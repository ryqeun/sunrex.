package com.runes.sunrex.ui

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.PermissionState

/** One battery-saver step: what to do, and an optional shortcut that opens the right screen. */
private data class Step(
    @StringRes val text: Int,
    @StringRes val action: Int? = null,
    val open: ((Context) -> Unit)? = null,
    /** Lets the ring screen show over the lock screen. */
    val screen: Boolean = false
)

private val lockInRecents = Step(R.string.guide_lock_recents)
private fun appInfo(@StringRes text: Int) = Step(text, R.string.app_info, Permissions::openAppInfo)
private fun opener(@StringRes text: Int) = Step(text, R.string.open, Permissions::openAutostartSetting)
private fun lockScreen(@StringRes text: Int) = Step(text, R.string.open, Permissions::openAppPermissions, screen = true)

/** Steps per brand (brand name is null for "your phone"). Menu names drift, so each step says what to look for. */
private fun stepsFor(brand: String): Pair<String?, List<Step>> = when (brand) {
    "vivo", "iqoo" -> "Vivo" to listOf(
        opener(R.string.guide_vivo_power),
        appInfo(R.string.guide_vivo_autostart),
        lockScreen(R.string.guide_vivo_lockscreen),
        lockInRecents
    )

    "xiaomi", "redmi", "poco" -> "Xiaomi" to listOf(
        opener(R.string.guide_xiaomi_autostart),
        appInfo(R.string.guide_xiaomi_saver),
        lockScreen(R.string.guide_xiaomi_popups),
        lockInRecents
    )

    "samsung" ->
        "Samsung" to
            listOf(appInfo(R.string.guide_samsung_battery), Step(R.string.guide_samsung_sleeping, R.string.open, Permissions::openAutostartSetting))

    "oppo", "realme", "oneplus" -> (if (brand == "oneplus") "OnePlus" else brand.replaceFirstChar { it.uppercase() }) to
        listOf(appInfo(R.string.guide_oppo_battery), opener(R.string.guide_oppo_autolaunch), lockScreen(R.string.guide_oppo_lockscreen), lockInRecents)

    "tecno", "infinix", "itel" -> brand.replaceFirstChar { it.uppercase() } to
        listOf(opener(R.string.guide_tecno_autostart), appInfo(R.string.guide_tecno_battery), lockInRecents)

    "huawei", "honor" -> brand.replaceFirstChar { it.uppercase() } to listOf(opener(R.string.guide_huawei_launch), lockInRecents)

    else -> null to listOf(appInfo(R.string.guide_other_battery), lockInRecents)
}

@Composable
fun brandName(): String = stepsFor(Build.MANUFACTURER.lowercase()).first ?: stringResource(R.string.brand_phone)

/**
 * The steps this phone needs by hand. What Sunrex can read itself (on Vivo the lock-screen switches) has a
 * check of its own and is never asked for twice.
 */
private fun stepsByHand(s: PermissionState.Snapshot): List<Step> {
    val readable = listOf(PermissionState.Item.MAKER_LOCK, PermissionState.Item.MAKER_POPUPS).all {
        s[it] == PermissionState.Status.ALLOWED || s[it] == PermissionState.Status.MISSING
    }
    return stepsFor(Build.MANUFACTURER.lowercase()).second.filter { !(it.screen && readable) }
}

/** Which steps the user says are done. A step is known by its place in the brand's list: add new ones at the end. */
private object Ticks {
    private fun prefs(c: Context) = c.getSharedPreferences("guide", Context.MODE_PRIVATE)
    private fun key(step: Step) = "step_${stepsFor(Build.MANUFACTURER.lowercase()).second.indexOf(step)}"

    fun isOn(c: Context, step: Step) =
        if (step === lockInRecents) PermissionState.recentsLocked(c) else PermissionState.brandGuideDone(c) || prefs(c).getBoolean(key(step), false)

    fun set(c: Context, step: Step, on: Boolean, all: List<Step>) {
        if (step === lockInRecents) {
            PermissionState.confirmRecentsLock(c, if (on) System.currentTimeMillis() else 0)
        } else {
            val mine = all.filter { it !== lockInRecents }
            val now = mine.filter { if (it == step) on else isOn(c, it) }
            prefs(c).edit().apply { mine.forEach { putBoolean(key(it), it in now) } }.apply()
            PermissionState.markBrandGuideDone(c, now.size == mine.size)
        }
        EventLog.add(c, "guide: user ${if (on) "ticked" else "unticked"} ${key(step)}")
    }
}

/** What Android won't let Sunrex look at: each step with its shortcut, and a tick that is the user's own word. */
@Composable
fun SetupGuide(onChanged: () -> Unit) {
    val context = LocalContext.current
    val steps = stepsByHand(PermissionState.read(context))
    var changes by remember { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.guide_body), style = MaterialTheme.typography.bodyMedium, color = Soft)
        steps.forEachIndexed { i, step ->
            if (i > 0) HorizontalDivider(color = Key)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val on = remember(changes) { Ticks.isOn(context, step) }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = on, role = Role.Checkbox) {
                        Ticks.set(context, step, it, steps)
                        changes++
                        onChanged()
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = on, onCheckedChange = null)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(stringResource(step.text))
                        if (on) Text(stringResource(R.string.guide_you_said), style = MaterialTheme.typography.bodyMedium, color = Soft)
                    }
                }
                if (step.open != null && !on) {
                    OutlinedButton({ step.open.invoke(context) }, Modifier.padding(start = 36.dp).heightIn(min = 48.dp)) {
                        Text(stringResource(step.action ?: R.string.open))
                    }
                }
            }
        }
    }
}
