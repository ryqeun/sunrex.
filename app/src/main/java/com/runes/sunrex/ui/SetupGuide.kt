package com.runes.sunrex.ui

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.PermissionState

/** One battery-saver step: what to do, and an optional shortcut that opens the right screen. */
private data class Step(
    @StringRes val text: Int,
    @StringRes val action: Int? = null,
    val open: ((Context) -> Unit)? = null,
    /** Lets the ring screen show over the lock screen: pointed out after a blocked screen check (S1). */
    val screen: Boolean = false
)

private val lockInRecents = Step(R.string.guide_lock_recents)
private fun appInfo(@StringRes text: Int) = Step(text, R.string.app_info, Permissions::openAppInfo)
private fun opener(@StringRes text: Int) = Step(text, R.string.open, Permissions::openAutostartSetting)
private fun lockScreen(@StringRes text: Int) = Step(text, R.string.open, Permissions::openAppPermissions, screen = true)
private val overlay = Step(R.string.guide_overlay, R.string.open, Permissions::openOverlaySetting, screen = true)

/** Steps per brand (brand name is null for "your phone"). Menu names drift, so each step says what to look for. */
private fun stepsFor(brand: String): Pair<String?, List<Step>> = when (brand) {
    "vivo", "iqoo" -> "Vivo" to listOf(
        opener(R.string.guide_vivo_power),
        appInfo(R.string.guide_vivo_autostart),
        lockScreen(R.string.guide_vivo_lockscreen),
        overlay,
        lockInRecents
    )

    "xiaomi", "redmi", "poco" -> "Xiaomi" to listOf(
        opener(R.string.guide_xiaomi_autostart),
        appInfo(R.string.guide_xiaomi_saver),
        lockScreen(R.string.guide_xiaomi_popups),
        overlay,
        lockInRecents
    )

    "samsung" ->
        "Samsung" to
            listOf(appInfo(R.string.guide_samsung_battery), Step(R.string.guide_samsung_sleeping, R.string.open, Permissions::openAutostartSetting))

    "oppo", "realme", "oneplus" -> (if (brand == "oneplus") "OnePlus" else brand.replaceFirstChar { it.uppercase() }) to
        listOf(appInfo(R.string.guide_oppo_battery), opener(R.string.guide_oppo_autolaunch), lockScreen(R.string.guide_oppo_lockscreen), overlay, lockInRecents)

    "tecno", "infinix", "itel" -> brand.replaceFirstChar { it.uppercase() } to
        listOf(opener(R.string.guide_tecno_autostart), appInfo(R.string.guide_tecno_battery), lockInRecents)

    "huawei", "honor" -> brand.replaceFirstChar { it.uppercase() } to listOf(opener(R.string.guide_huawei_launch), lockInRecents)

    else -> null to listOf(appInfo(R.string.guide_other_battery), lockInRecents)
}

@Composable
private fun stepSaid(n: Int, text: String) = stringResource(R.string.guide_step, n, text)

@Composable
fun brandName(): String = stepsFor(Build.MANUFACTURER.lowercase()).first ?: stringResource(R.string.brand_phone)

@Composable
fun SetupGuide(doneLabel: String = stringResource(R.string.guide_done_rang), onDone: () -> Unit) {
    val context = LocalContext.current
    val steps = stepsFor(Build.MANUFACTURER.lowercase()).second
    val blocked = PermissionState.read(context).let {
        it[PermissionState.Item.SCREEN] == PermissionState.Status.MISSING ||
            it[PermissionState.Item.MAKER_LOCK] == PermissionState.Status.MISSING ||
            it[PermissionState.Item.MAKER_POPUPS] == PermissionState.Status.MISSING
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.guide_title, brandName()), Modifier.semantics { heading() }, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.guide_body), style = MaterialTheme.typography.bodyMedium)
            // One step per card, its shortcut right under it: no remembering step 3 while you're in Android's settings.
            steps.forEachIndexed { i, step ->
                StepCard(i + 1, stringResource(step.text)) {
                    if (blocked && step.screen) {
                        Text(stringResource(R.string.guide_blocked_here), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                    if (step.open != null) {
                        OutlinedButton(onClick = {
                            step.open.invoke(context)
                        }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(step.action ?: R.string.open)) }
                    }
                }
            }
            // The last step is the proof, and "done" is the user's word after a real ring: nothing here ticks itself.
            StepCard(steps.size + 1, stringResource(R.string.guide_test_step)) {
                Button(onClick = onDone, Modifier.heightIn(min = 48.dp)) { Text(doneLabel) }
            }
        }
    }
}

/** A numbered step: the number in a gold disc, the instruction, then whatever acts on it. */
@Composable
private fun StepCard(n: Int, text: String, actions: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = MaroonDeep) {
        Row(Modifier.padding(12.dp)) {
            Box(
                Modifier.sizeIn(minWidth = 28.dp, minHeight = 28.dp).background(Gold, CircleShape).clearAndSetSemantics {
                },
                contentAlignment = Alignment.Center
            ) {
                Text("$n", color = MaroonDeep, fontWeight = FontWeight.Black)
            }
            Column(Modifier.padding(start = 12.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // TalkBack hears "Step 2: ..." since the disc itself is silent.
                val said = stepSaid(n, text)
                Text(text, Modifier.semantics { contentDescription = said })
                actions()
            }
        }
    }
}
