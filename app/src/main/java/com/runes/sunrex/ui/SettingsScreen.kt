package com.runes.sunrex.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.runes.sunrex.BuildConfig
import com.runes.sunrex.R
import com.runes.sunrex.alarm.Holiday
import com.runes.sunrex.alarm.PermissionState
import com.runes.sunrex.alarm.Sounds
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.NewAlarm

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    alarms: List<Alarm> = emptyList(),
    onHoliday: (Long) -> Unit = {},
    start: Page = Page.SETTINGS,
    tester: Tester = Tester({}, {})
) {
    val context = LocalContext.current
    // Where you are and how you got there, as page numbers: "024".
    var trail by rememberSaveable { mutableStateOf("${start.ordinal}") }
    val page = Page.entries[trail.last().digitToInt()]
    fun open(p: Page) {
        // Going to a page you came through goes back to it, so help -> checks -> test never piles up.
        val at = trail.indexOf('0' + p.ordinal)
        trail = if (at >= 0) trail.take(at + 1) else trail + p.ordinal
    }
    fun back() = if (trail.length > 1) trail = trail.dropLast(1) else onBack()
    var defaults by rememberSaveable { mutableStateOf(false) }
    if (defaults) {
        AlarmEditor(NewAlarm.of(context), onDismiss = { defaults = false }, onSave = {
            NewAlarm.save(context, it)
            defaults = false
        }, onDelete = null, template = true)
        return
    }
    BackHandler { back() }

    // Bumped on resume so statuses refresh after returning from system settings.
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose {}
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            when (page) {
                                Page.SETTINGS -> R.string.settings
                                Page.CHECKS -> R.string.checks_page
                                Page.TEST -> R.string.test_title
                                Page.HELP -> R.string.help_title
                                Page.ABOUT -> R.string.about_title
                            }
                        ),
                        Modifier.semantics { heading() }
                    )
                },
                navigationIcon = { IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Wall, scrolledContainerColor = Wall)
            )
        }
    ) { padding ->
        key(page) {
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(PAGE_GAP)
            ) {
                // Kept outside the refresh: coming back from a fix must not close what you had open.
                val opened = rememberSaveable { mutableIntStateOf(-1) }
                key(tick) {
                    when (page) {
                        Page.SETTINGS -> Hub({ open(it) }, { defaults = true }, alarms, opened, onHoliday)
                        Page.CHECKS -> ChecksPage({ open(Page.TEST) }) { tick++ }
                        Page.TEST -> TestPage(tester) { open(Page.HELP) }
                        Page.HELP -> HelpPage(tick, opened, { open(Page.CHECKS) }, { open(Page.TEST) }) { tick++ }
                        Page.ABOUT -> AboutPage()
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Hub(open: (Page) -> Unit, onDefaults: () -> Unit, alarms: List<Alarm>, opened: MutableIntState, onHoliday: (Long) -> Unit) {
    val context = LocalContext.current
    val off = banners(PermissionState.read(context)).size
    Line(
        stringResource(R.string.checks_page),
        if (off == 0) stringResource(R.string.checks_ok) else pluralStringResource(R.plurals.checks_off, off, off),
        ok = off == 0
    ) { open(Page.CHECKS) }
    val (tested, fine) = lastTestText()
    Line(stringResource(R.string.test_title), tested, ok = if (fine) null else false) { open(Page.TEST) }
    LookChoice()
    val fresh = NewAlarm.of(context)
    val levels = listOf(R.string.level_easy, R.string.level_normal, R.string.level_hard)
    Line(
        stringResource(R.string.defaults_title),
        stringResource(
            R.string.label_days,
            stringResource(
                R.string.mission_value,
                stringResource(missionName(com.runes.sunrex.alarm.MissionPick.of(fresh).kind)),
                stringResource(levels[fresh.level])
            ),
            Sounds.builtIn(fresh.sound)?.let { stringResource(it.nameRes) } ?: stringResource(R.string.defaults_phone_sound)
        ),
        onClick = onDefaults
    )
    if (alarms.any { it.enabled && it.repeats }) Away(alarms, opened, onHoliday)
    Line(stringResource(R.string.help_title), stringResource(R.string.help_short)) { open(Page.HELP) }
    Line(stringResource(R.string.about_title), stringResource(R.string.privacy_short)) { open(Page.ABOUT) }
}

/** One settings line: what it is, how it stands now, and the whole line opens it. */
@Composable
private fun Line(title: String, value: String, ok: Boolean? = null, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Card) {
        Row(
            Modifier.fillMaxWidth().clickable(
                role = Role.Button,
                onClick = onClick
            ).heightIn(min = 72.dp).padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when (ok) {
                        true -> Good
                        false -> Warn
                        null -> Soft
                    }
                )
            }
            if (ok != null) Icon(if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning, null, Modifier.size(24.dp), tint = if (ok) Good else Warn)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(28.dp), tint = Soft)
        }
    }
}

/** Light, dark or like the phone. It changes under your finger, so there is nothing to explain. */
@Composable
private fun LookChoice() {
    val context = LocalContext.current
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Card) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.look_title), style = MaterialTheme.typography.titleMedium)
            Surface(Modifier.fillMaxWidth(), shape = CircleShape, color = Well) {
                Row {
                    listOf(
                        Looks.Mode.PHONE to R.string.look_phone,
                        Looks.Mode.LIGHT to R.string.look_light,
                        Looks.Mode.DARK to R.string.look_dark
                    ).forEach { (m, name) ->
                        val on = Looks.mode == m
                        Surface(
                            Modifier.weight(1f).heightIn(min = 48.dp).selectable(on, role = Role.RadioButton) { Looks.choose(context, m) },
                            shape = CircleShape,
                            color = if (on) Action else Color.Transparent,
                            contentColor = if (on) OnAction else Ink
                        ) {
                            Text(
                                stringResource(name),
                                Modifier.padding(horizontal = 4.dp, vertical = 14.dp),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Away(alarms: List<Alarm>, opened: MutableIntState, onHoliday: (Long) -> Unit) {
    val away = Holiday.current(alarms, System.currentTimeMillis())
    val open = opened.intValue == 0
    Fold(
        stringResource(R.string.holiday_title),
        if (away > 0) stringResource(R.string.holiday_until, dateText(away)) else stringResource(R.string.off),
        open,
        { opened.intValue = if (open) -1 else 0 }
    ) {
        Text(stringResource(R.string.holiday_about), color = Soft)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Holiday.CHOICES.forEach { d ->
                OutlinedButton({ onHoliday(Holiday.until(d)) }, Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) {
                    Text(pluralStringResource(R.plurals.unit_days, d, d), textAlign = TextAlign.Center)
                }
            }
        }
        if (away > 0) Button({ onHoliday(0) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.holiday_end)) }
    }
}

@Composable
private fun AboutPage() {
    val context = LocalContext.current
    Headline(stringResource(R.string.about_line), Mood.MUG)
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Card) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.privacy_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.privacy_body), color = Soft)
            // A6 (#8): no button until the page has an address; a dead one looks broken.
            PrivacyPolicy.intent()?.let { policy ->
                OutlinedButton({
                    runCatching { context.startActivity(policy) }
                }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.privacy_open)) }
            }
        }
    }
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Card) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.why_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            stringArrayResource(R.array.why_permissions).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = Soft) }
        }
    }
    Text(
        stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
        Modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = Soft
    )
}
