package com.runes.sunrex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.PermissionState
import com.runes.sunrex.alarm.PermissionState.Item
import com.runes.sunrex.alarm.PermissionState.Status

/** What each check is called here. The phone maker's own switches carry the maker's name, so no two rows sound alike. */
private val GROUPS = listOf(
    R.string.group_time to listOf(Item.NOT_KILLED, Item.EXACT, Item.BACKGROUND, Item.BATTERY),
    R.string.group_noise to listOf(Item.NOTIFICATIONS, Item.DND),
    R.string.group_screen to listOf(Item.SCREEN, Item.FULL_SCREEN, Item.MAKER_LOCK, Item.MAKER_POPUPS, Item.OVERLAY)
)

/** Only listed while something is wrong: facts about the last ring, not switches. */
private val ONLY_WHEN_WRONG = setOf(Item.NOT_KILLED, Item.SCREEN, Item.BACKGROUND)

/** "Can I ring?": everything Sunrex can read about this phone, by what it is for, then what only the user can tell. */
@Composable
internal fun ChecksPage(onTest: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val perms = PermissionState.read(context)
    val problems = banners(perms)
    Headline(
        if (problems.isEmpty()) stringResource(R.string.checks_good) else pluralStringResource(R.plurals.checks_bad, problems.size, problems.size),
        if (problems.isEmpty()) Mood.PROUD else Mood.SWEAT
    )
    GROUPS.forEach { (title, items) ->
        val shown = items.filter { perms[it] == Status.MISSING || (perms[it] == Status.ALLOWED && it !in ONLY_WHEN_WRONG) }
        if (shown.isEmpty()) return@forEach
        Group(stringResource(title)) {
            if (title == R.string.group_screen && shown.any { perms[it] == Status.MISSING }) {
                Text(stringResource(R.string.group_screen_why), style = MaterialTheme.typography.bodyMedium, color = Soft)
            }
            shown.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(color = Key)
                Check(item, perms[item] == Status.ALLOWED, optional = !needed(item), onTest) {
                    when (item) {
                        Item.NOT_KILLED -> {
                            com.runes.sunrex.alarm.AlarmScheduler(context).clearKilled()
                            onChanged()
                        }

                        else -> Permissions.openFor(context, item)
                    }
                }
            }
        }
    }
    if (perms[Item.BRAND_GUIDE] != Status.NOT_NEEDED) {
        Group(stringResource(R.string.group_you, brandName())) { SetupGuide(onChanged) }
    }
    OutlinedButton(onTest, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.test_title)) }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Card) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

/** A passing check is one quiet line; a failing one opens up with the reason and the button that fixes it. */
@Composable
private fun Check(item: Item, ok: Boolean, optional: Boolean, onTest: () -> Unit, onFix: () -> Unit) {
    val context = LocalContext.current
    val maker = brandName()
    val name = when (item) {
        Item.NOTIFICATIONS -> stringResource(R.string.check_notifications)
        Item.DND -> stringResource(R.string.check_dnd)
        Item.EXACT -> stringResource(R.string.check_exact)
        Item.BATTERY -> stringResource(R.string.check_battery)
        Item.BACKGROUND -> stringResource(R.string.check_background)
        Item.FULL_SCREEN -> stringResource(R.string.check_fsi)
        Item.OVERLAY -> stringResource(R.string.check_overlay)
        Item.MAKER_LOCK -> stringResource(R.string.check_maker_lock, maker)
        Item.MAKER_POPUPS -> stringResource(R.string.check_maker_popups, maker)
        Item.SCREEN -> stringResource(R.string.check_last_ring)
        else -> stringResource(R.string.check_killed)
    }
    val state = stringResource(
        when {
            item == Item.SCREEN || item == Item.NOT_KILLED -> R.string.state_last_time
            ok -> R.string.allowed
            optional -> R.string.state_optional
            else -> R.string.not_allowed
        }
    )
    StatusLine(ok, name, state, optional = optional)
    if (ok) return
    if (optional) Text(stringResource(R.string.optional_here), style = MaterialTheme.typography.bodyMedium, color = Soft)
    val why = when (item) {
        Item.NOTIFICATIONS -> R.string.check_notifications_why
        Item.DND -> R.string.check_dnd_why
        Item.EXACT -> R.string.check_exact_why
        Item.BATTERY -> if (optional) R.string.check_battery_how else R.string.setup_battery_body
        Item.BACKGROUND -> R.string.banner_restricted
        Item.OVERLAY -> R.string.check_overlay_why
        Item.SCREEN -> R.string.check_last_ring_why
        Item.NOT_KILLED -> R.string.check_killed_why
        else -> null // the group says it once for its switches
    }
    if (why != null) Text(stringResource(why), style = MaterialTheme.typography.bodyMedium)
    when (item) {
        // Nothing to switch: only a ring that shows its screen clears this one.
        Item.SCREEN -> Button(onTest, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.test_title)) }

        Item.NOT_KILLED -> Button(onFix, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.got_it)) }

        Item.BATTERY -> FitRow {
            FixButton(optional, onFix)
            OutlinedButton({ Permissions.openBatteryList(context) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.full_list)) }
        }

        else -> FixButton(optional, onFix)
    }
}

/** Orange for what can stop a ring; only an outline for an extra, so the ones that matter stand out. */
@Composable
private fun FixButton(optional: Boolean, onFix: () -> Unit) = if (optional) {
    OutlinedButton(onFix, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.fix_it)) }
} else {
    Button(onFix, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.fix_it)) }
}

/** A state you can read without colour: its own shape, its name, and the word for it. */
@Composable
internal fun StatusLine(ok: Boolean, name: String, state: String? = null, optional: Boolean = false, quiet: Boolean = false) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        val tint = when {
            ok -> Good
            optional -> Soft
            else -> Warn
        }
        val icon = when {
            ok -> Icons.Filled.CheckCircle
            optional -> Icons.Filled.Info
            else -> Icons.Filled.Warning
        }
        Icon(icon, null, Modifier.size(24.dp), tint = tint)
        val line = Modifier.padding(start = 12.dp).weight(1f)
        if (state == null) {
            Text(name, line, style = if (quiet) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium)
        } else {
            Column(line) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(state, style = MaterialTheme.typography.bodyMedium, color = tint)
            }
        }
    }
}

/** Between the cards of a page. */
internal val PAGE_GAP = 12.dp

/** The top of a page, with Sunrex standing on the card below it: how things stand, said by Sunrex, small enough that the first job is on screen too. */
@Composable
internal fun Headline(text: String, mood: Mood) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.Bottom) {
        val type = MaterialTheme.typography.headlineSmall
        Text(
            text,
            Modifier.weight(1f).padding(end = 8.dp, bottom = 16.dp),
            style = type.copy(fontSize = type.fontSize.capped(), lineHeight = type.lineHeight.capped())
        )
        Dino(mood, if (LocalDensity.current.fontScale > 1.3f) 64.dp else 96.dp, Modifier.offset(y = PAGE_GAP))
    }
}

/** One problem, one sentence, one button that goes straight to its fix. */
@Composable
internal fun ProblemRow(item: Item, modifier: Modifier = Modifier, onFix: () -> Unit) {
    val spec = bannerSpec(item)
    val text = if (item == Item.BRAND_GUIDE) stringResource(spec.text, brandName()) else stringResource(spec.text)
    Row(modifier) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = Warn, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        SideOrBelow(Modifier.padding(start = 12.dp).weight(1f), text = { Text(text, style = MaterialTheme.typography.bodyMedium) }) {
            Button(onClick = onFix, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(spec.action)) }
        }
    }
}

/** Where a problem's button goes: Android's page for it, or ours when the fix has more than one step. */
internal fun fixProblem(c: android.content.Context, item: Item, askNotifications: () -> Unit, onChecks: () -> Unit, onChanged: () -> Unit) = when (item) {
    Item.NOTIFICATIONS -> Permissions.fixNotifications(c, askNotifications)

    Item.NOT_KILLED, Item.SCREEN, Item.BRAND_GUIDE -> onChecks()

    Item.RECENTS_LOCK -> {
        PermissionState.confirmRecentsLock(c)
        EventLog.add(c, "user confirmed Sunrex is locked in recent apps")
        onChanged()
    }

    else -> Permissions.openFor(c, item)
}
