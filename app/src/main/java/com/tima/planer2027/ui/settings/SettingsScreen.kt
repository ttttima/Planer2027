package com.tima.planer2027.ui.settings

import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.BuildConfig
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Settings
import com.tima.planer2027.notify.DayResults
import com.tima.planer2027.planer
import com.tima.planer2027.track.Access
import com.tima.planer2027.track.Trackers
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelDialog
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelSwitchRow
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.update.UpdateSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun SettingsScreen(nav: Nav) {
    val app = LocalContext.current.planer
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val gate = rememberAccessGate()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader("Settings", null)
        PixelPanel(Modifier.fillMaxWidth()) {
            SectionHeader("Goals", icon = Sprite.CROWN)
            GoalSteppers(settings, app.settings::update)
        }
        ScorePanel(settings, app.settings::update)
        ResultsPanel(settings, gate)
        TrackersPanel(settings, gate)
        HabitsPanel()
        BackupPanel()
        PixelPanel(Modifier.fillMaxWidth()) {
            SectionHeader("Updates", icon = Sprite.RAVEN)
            UpdateSettings()
        }
        AboutPanel()
    }
}

@Composable
private fun ScorePanel(settings: Settings, update: ((Settings) -> Settings) -> Unit) = PixelPanel(Modifier.fillMaxWidth()) {
    val defaults = remember { Settings().weights }
    val share = shares(settings.weights)
    SectionHeader("Day score", icon = Sprite.SWORD)
    Text("How much each part weighs in your 0-100 score. Parts without data that day are left out.", color = Pixel.TextSoft)
    ScorePart.entries.forEach { p ->
        val weight = settings.weights[p] ?: p.defaultWeight
        StepperRow(p.label, "${share.getValue(p)}% of the score", null, weight.toString()) { up ->
            update { it.copy(weights = it.weights + (p to stepped(it.weights[p] ?: p.defaultWeight, up, 5, 0..100))) }
        }
        PixelBar(share.getValue(p) / 100f)
    }
    Spacer(Modifier.height(12.dp))
    if (share.values.sum() == 0) {
        StatusText("Every part is at 0, so no day gets a score.", Pixel.Accent)
        Spacer(Modifier.height(8.dp))
    }
    PixelButton("Reset weights", { update { it.copy(weights = defaults) } }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, enabled = settings.weights != defaults)
}

@Composable
private fun ResultsPanel(settings: Settings, gate: AccessGate) = PixelPanel(Modifier.fillMaxWidth()) {
    val app = LocalContext.current.planer
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    fun change(edit: (Settings) -> Settings) {
        app.settings.update(edit)
        DayResults.schedule(app)
    }
    val time = clockText(settings.resultsHour, settings.resultsMinute)
    SectionHeader("Day results", icon = Sprite.BELL)
    PixelSwitchRow(
        "Evening results", if (settings.resultsEnabled) "Every day at $time, your local time" else "Off",
        settings.resultsEnabled, { on -> change { it.copy(resultsEnabled = on) } },
    )
    if (settings.resultsEnabled) {
        StepperRow("Hour", null, null, settings.resultsHour.toString().padStart(2, '0')) { up -> change { it.copy(resultsHour = steppedClock(it.resultsHour, up, 1, 24)) } }
        StepperRow("Minute", null, null, settings.resultsMinute.toString().padStart(2, '0')) { up -> change { it.copy(resultsMinute = steppedClock(it.resultsMinute, up, 5, 60)) } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(Access.NOTIFICATIONS, Access.EXACT_ALARM).filter(gate::supported).forEach {
            Divider()
            AccessRow(gate, it)
        }
        PixelButton(
            "Send a test now",
            {
                outcome = null
                if (!gate.has(Access.NOTIFICATIONS) && gate.supported(Access.NOTIFICATIONS)) {
                    outcome = false to "Allow notifications first, then send the test again."
                    gate.request(Access.NOTIFICATIONS)
                } else {
                    sending = true
                    scope.launch {
                        outcome = try {
                            DayResults.showNow(app)
                            true to "Sent. Pull down your notifications to see it."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("Settings", "test results failed", e)
                            false to "The phone did not show it: ${e.message ?: e.javaClass.simpleName}"
                        } finally {
                            sending = false
                        }
                    }
                }
            },
            Modifier.fillMaxWidth(), ButtonKind.SECONDARY, enabled = !sending && gate.status != null,
        )
        outcome?.let { (ok, text) -> StatusText(text, if (ok) Pixel.Pink else Pixel.Accent) }
    }
}

@Composable
private fun TrackersPanel(settings: Settings, gate: AccessGate) = PixelPanel(Modifier.fillMaxWidth()) {
    val app = LocalContext.current.planer
    fun change(edit: (Settings) -> Settings) {
        app.settings.update(edit)
        Trackers.start(app)
        app.scope.launch { Trackers.sync(app) }
    }
    SectionHeader("Trackers", icon = Sprite.EYE)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AccessRow(gate, Access.USAGE)
        Divider()
        AccessRow(gate, Access.STEPS)
        Divider()
        // The switch itself asks for what is missing and turns on once it is granted.
        PixelSwitchRow(
            "Track time outdoors",
            when {
                !settings.trackOutdoors -> "Off"
                gate.status != null && !gate.has(Access.LOCATION) -> "On, but waiting for location access"
                else -> "On"
            },
            settings.trackOutdoors,
            { on -> if (on && !gate.has(Access.LOCATION)) gate.request(Access.LOCATION) else change { it.copy(trackOutdoors = on) } },
            enabled = gate.supported(Access.LOCATION) || settings.trackOutdoors,
        )
        AccessRow(gate, Access.LOCATION)
        if (gate.supported(Access.BACKGROUND_LOCATION)) AccessRow(gate, Access.BACKGROUND_LOCATION)
        Divider()
        if (gate.supported(Access.HEALTH_CONNECT)) PixelSwitchRow(
            "Use Health Connect", if (settings.useHealthConnect) "On" else "Off", settings.useHealthConnect,
            { on -> if (on && !gate.has(Access.HEALTH_CONNECT)) gate.request(Access.HEALTH_CONNECT) else change { it.copy(useHealthConnect = on) } },
        )
        AccessRow(gate, Access.HEALTH_CONNECT)
        gate.error?.let { StatusText(it, Pixel.Danger) }
        Divider()
        Text("What you type in always wins over what is tracked. To take an access back, use app info.", color = Pixel.TextSoft)
        PixelButton("Open app info", gate::openAppInfo, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
    }
}

@Composable
private fun HabitsPanel() = PixelPanel(Modifier.fillMaxWidth()) {
    val app = LocalContext.current.planer
    val flow = remember { app.repo.habits() }
    val habits by flow.collectAsStateWithLifecycle(null)
    /** -1: closed, 0: new, otherwise the habit's id. */
    var editing by rememberSaveable { mutableStateOf(-1L) }
    SectionHeader("Habits", icon = Sprite.FLAME)
    if (habits?.isEmpty() == true) Text("No habits yet. Add one and it appears on every day it is due.", color = Pixel.TextSoft)
    habits.orEmpty().forEach { h ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Edit", role = Role.Button) { editing = h.id },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelIcon(Sprite.of(h.icon), null, size = 32.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(h.name, style = MaterialTheme.typography.bodyLarge)
                Text(daysText(h.daysMask), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
            }
            Spacer(Modifier.width(8.dp))
            PixelIcon(Sprite.EDIT, null, size = 24.dp)
        }
    }
    Spacer(Modifier.height(8.dp))
    PixelButton("Add habit", { editing = 0 }, Modifier.fillMaxWidth(), icon = Sprite.PLUS)

    val habit = habits?.firstOrNull { it.id == editing }
    if (editing == 0L || habit != null) HabitDialog(
        habit, { editing = -1 },
        onSave = { name, icon, days ->
            editing = -1
            app.scope.launch { if (habit == null) app.repo.addHabit(name, icon, days) else app.repo.updateHabit(habit.copy(name = name, icon = icon, daysMask = days)) }
        },
        onArchive = {
            editing = -1
            if (habit != null) app.scope.launch { app.repo.archiveHabit(habit.id) }
        },
    )
}

@Composable
private fun BackupPanel() = PixelPanel(Modifier.fillMaxWidth()) {
    val app = LocalContext.current.planer
    val state by BackupJob.state.collectAsStateWithLifecycle()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) BackupJob.export(app, uri) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) BackupJob.read(app, uri) }
    fun pick(launch: () -> Unit) = try { launch() } catch (_: Exception) { BackupJob.failed("This phone has no file picker.") }
    val idle = state !is BackupState.Working

    SectionHeader("Backup", icon = Sprite.KEY)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Saves every day, quest, habit, goal and setting in one file. It is not encrypted, so keep it somewhere safe.", color = Pixel.TextSoft)
        PixelButton("Export to a file", { pick { save.launch("planer-2027-backup-${LocalDate.now()}.json") } }, Modifier.fillMaxWidth(), enabled = idle)
        // Many file apps do not know the type of a .json file, so every file can be picked and is checked instead.
        PixelButton("Import from a file", { pick { open.launch(arrayOf("*/*")) } }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, enabled = idle)
        when (val s = state) {
            is BackupState.Working -> StatusText(s.text)
            is BackupState.Done -> StatusText(s.text, Pixel.Pink)
            is BackupState.Failed -> StatusText(s.text, Pixel.Danger)
            BackupState.Idle, is BackupState.Confirm -> Unit
        }
    }
    (state as? BackupState.Confirm)?.let { (file) ->
        PixelDialog("Replace everything?", BackupJob::cancel) {
            DialogBody {
                Text(if (file.created == null) "The backup holds:" else "The backup from ${file.created.atZone(ZoneId.systemDefault()).toLocalDate()} holds:")
                Text("Days with data: ${file.days}\nQuests: ${file.quests}\nHabits: ${file.habits}\nGoals: ${file.goals}")
                Text("Everything in the planner now, settings included, is replaced. This cannot be undone.", color = Pixel.Accent)
            }
            Spacer(Modifier.height(12.dp))
            PixelButton("Replace my data", { BackupJob.restore(app) }, Modifier.fillMaxWidth(), ButtonKind.DANGER)
            Spacer(Modifier.height(8.dp))
            PixelButton("Cancel", BackupJob::cancel, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
        }
    }
}

@Composable
private fun AboutPanel() = PixelPanel(Modifier.fillMaxWidth()) {
    var licence by rememberSaveable { mutableStateOf(false) }
    SectionHeader("About", icon = Sprite.CASTLE)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Planer 2027, version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
        Text("Everything stays on this phone. The app goes online only to look for and download its own updates.", color = Pixel.TextSoft)
        Text("Fonts: Jersey 15 and Jacquard 24, under the SIL Open Font License 1.1.", color = Pixel.TextSoft)
        PixelButton("Font licences", { licence = true }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
    }
    if (licence) PixelDialog("Font licences", { licence = false }) {
        DialogBody { Text(FONT_LICENCE, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(12.dp))
        PixelButton("Close", { licence = false }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
    }
}
