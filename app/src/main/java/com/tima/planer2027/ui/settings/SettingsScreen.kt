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
import androidx.compose.ui.draw.clip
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
import com.tima.planer2027.track.Trail
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Lavender
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelDialog
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelSwitchRow
import com.tima.planer2027.ui.pixel.Round
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.update.UpdateSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun SettingsScreen(nav: Nav) {
    val app = LocalContext.current.planer
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val gate = rememberAccessGate()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
        Arrangement.spacedBy(20.dp),
    ) {
        ScreenHeader("Settings", null)
        LookPanel(settings.look) { look -> app.settings.update { it.copy(look = look) } }
        SettingsGroup("Goals", Sprite.CROWN) { GoalSteppers(settings, app.settings::update) }
        ScorePanel(settings, app.settings::update)
        ResultsPanel(settings, gate)
        TrackersPanel(settings, gate)
        HomePanel(settings, gate)
        HabitsPanel()
        BackupPanel()
        SettingsGroup("Updates", Sprite.GEM) { UpdateSettings() }
        AboutPanel()
    }
}

@Composable
private fun ScorePanel(settings: Settings, update: ((Settings) -> Settings) -> Unit) = SettingsGroup("Day score", Sprite.CHART) {
    val defaults = remember { Settings().weights }
    val share = shares(settings.weights)
    GroupNote("How much each part weighs in your 0-100 score. Parts without data that day are left out.")
    Column(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(16.dp)) {
        ScorePart.entries.forEach { p ->
            val weight = settings.weights[p] ?: p.defaultWeight
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StepperRow(p.label, "${share.getValue(p)}% of the score", null, weight.toString()) { up ->
                    update { it.copy(weights = it.weights + (p to stepped(it.weights[p] ?: p.defaultWeight, up, 5, 0..100))) }
                }
                PixelBar(share.getValue(p) / 100f)
            }
        }
        if (share.values.sum() == 0) StatusText("Every part is at 0, so no day gets a score.", Pixel.Pink)
    }
    PixelButton("Reset weights", { update { it.copy(weights = defaults) } }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, enabled = settings.weights != defaults)
}

@Composable
private fun ResultsPanel(settings: Settings, gate: AccessGate) = SettingsGroup("Day results", Sprite.BELL) {
    val app = LocalContext.current.planer
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    fun change(edit: (Settings) -> Settings) {
        app.settings.update(edit)
        DayResults.schedule(app)
    }
    val time = clockText(settings.resultsHour, settings.resultsMinute)
    PixelSwitchRow(
        "Evening results", if (settings.resultsEnabled) "Every day at $time, your local time" else "Off",
        settings.resultsEnabled, { on -> change { it.copy(resultsEnabled = on) } },
    )
    if (settings.resultsEnabled) Column(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
        StepperRow("Hour", null, null, settings.resultsHour.toString().padStart(2, '0')) { up -> change { it.copy(resultsHour = steppedClock(it.resultsHour, up, 1, 24)) } }
        StepperRow("Minute", null, null, settings.resultsMinute.toString().padStart(2, '0')) { up -> change { it.copy(resultsMinute = steppedClock(it.resultsMinute, up, 5, 60)) } }
    }
    Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(16.dp)) {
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
        outcome?.let { (ok, text) -> StatusText(text, if (ok) Pixel.Text else Pixel.Pink) }
    }
}

@Composable
private fun TrackersPanel(settings: Settings, gate: AccessGate) = SettingsGroup("Trackers", Sprite.EYE) {
    val app = LocalContext.current.planer
    fun change(edit: (Settings) -> Settings) {
        app.settings.update(edit)
        Trackers.start(app)
        app.scope.launch { Trackers.sync(app) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
            { on ->
                if (on && !gate.has(Access.LOCATION)) gate.request(Access.LOCATION) else change { it.copy(trackOutdoors = on, trackTrail = on && it.trackTrail) }
                if (!on) app.scope.launch(Dispatchers.IO) { Trail.erase(app) }
            },
            enabled = gate.supported(Access.LOCATION) || settings.trackOutdoors,
        )
        PixelSwitchRow(
            "Remember where I was", if (settings.trackTrail) "On. Erased after each day's results" else "For distance, places and time at home. Erased after each day's results",
            settings.trackTrail,
            { on ->
                change { it.copy(trackTrail = on, trackOutdoors = it.trackOutdoors || on && gate.has(Access.LOCATION)) }
                // Location, once granted, turns the tracker on.
                if (on && !gate.has(Access.LOCATION)) gate.request(Access.LOCATION)
                if (!on) app.scope.launch(Dispatchers.IO) { Trail.erase(app) }
            },
            enabled = gate.supported(Access.LOCATION) || settings.trackTrail,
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
        GroupNote("What you type in always wins over what is tracked. To take an access back, use app info.")
        PixelButton("Open app info", gate::openAppInfo, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
    }
}

@Composable
private fun HabitsPanel() = SettingsGroup("Habits", Sprite.FLAME) {
    val app = LocalContext.current.planer
    val flow = remember { app.repo.habits() }
    val habits by flow.collectAsStateWithLifecycle(null)
    /** -1: closed, 0: new, otherwise the habit's id. */
    var editing by rememberSaveable { mutableStateOf(-1L) }
    if (habits?.isEmpty() == true) GroupNote("No habits yet. Add one and it appears on every day it is due.")
    habits.orEmpty().forEach { h ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(Round.Small).clickable(onClickLabel = "Edit", role = Role.Button) { editing = h.id },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelIcon(Sprite.of(h.icon), null, size = 24.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(h.name, style = MaterialTheme.typography.bodyLarge)
                Text(daysText(h.daysMask), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
            }
            Spacer(Modifier.width(8.dp))
            PixelIcon(Sprite.EDIT, null, size = 20.dp, tint = Lavender)
        }
    }
    Spacer(Modifier.height(12.dp))
    PixelButton("Add habit", { editing = 0 }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, icon = Sprite.PLUS)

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
private fun BackupPanel() = SettingsGroup("Backup", Sprite.KEY) {
    val app = LocalContext.current.planer
    val state by BackupJob.state.collectAsStateWithLifecycle()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) BackupJob.export(app, uri) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) BackupJob.read(app, uri) }
    fun pick(launch: () -> Unit) = try { launch() } catch (_: Exception) { BackupJob.failed("This phone has no file picker.") }
    val idle = state !is BackupState.Working

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GroupNote("Saves every day, task, habit, goal and setting in one file. It is not encrypted, so keep it somewhere safe.")
        PixelButton("Export to a file", { pick { save.launch("planer-2027-backup-${LocalDate.now()}.json") } }, Modifier.fillMaxWidth(), enabled = idle)
        // Many file apps do not know the type of a .json file, so every file can be picked and is checked instead.
        PixelButton("Import from a file", { pick { open.launch(arrayOf("*/*")) } }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, enabled = idle)
        when (val s = state) {
            is BackupState.Working -> StatusText(s.text)
            is BackupState.Done -> StatusText(s.text, Pixel.Text)
            is BackupState.Failed -> StatusText(s.text, Pixel.Danger)
            BackupState.Idle, is BackupState.Confirm -> Unit
        }
    }
    (state as? BackupState.Confirm)?.let { (file) ->
        PixelDialog("Replace everything?", BackupJob::cancel) {
            DialogBody {
                Text(if (file.created == null) "The backup holds:" else "The backup from ${file.created.atZone(ZoneId.systemDefault()).toLocalDate()} holds:")
                Text("Days with data: ${file.days}\nTasks: ${file.quests}\nHabits: ${file.habits}\nGoals: ${file.goals}")
                Text("Everything in the planner now, settings included, is replaced. This cannot be undone.", color = Pixel.Pink)
            }
            Spacer(Modifier.height(16.dp))
            PixelButton("Replace my data", { BackupJob.restore(app) }, Modifier.fillMaxWidth(), ButtonKind.DANGER)
            Spacer(Modifier.height(8.dp))
            PixelButton("Cancel", BackupJob::cancel, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
        }
    }
}

@Composable
private fun AboutPanel() = SettingsGroup("About", Sprite.MOON) {
    var licence by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Planer 2027, version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
        GroupNote("Everything stays on this phone. The app goes online only to look for and download its own updates.")
        GroupNote("Font: Inter, under the SIL Open Font License 1.1.")
        PixelButton("Font licence", { licence = true }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
    }
    if (licence) PixelDialog("Font licence", { licence = false }) {
        DialogBody { Text(FONT_LICENCE, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft) }
        Spacer(Modifier.height(16.dp))
        PixelButton("Close", { licence = false }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
    }
}
