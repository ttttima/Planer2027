package com.tima.planer2027.update

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.BuildConfig
import com.tima.planer2027.R
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelSwitchRow
import com.tima.planer2027.ui.pixel.Sprite

/**
 * For the app's first screen: checks once a day and draws nothing at all unless there is a new
 * version, a download in progress or a failed update.
 */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    val updater = Updater.get(LocalContext.current)
    LaunchedEffect(updater) { updater.checkIfDue() }
    UpdateCard(showOutcome = false, modifier = modifier)
}

/** For the settings screen: the automatic check switch, "Check for updates", and its result. */
@Composable
fun UpdateSettings(modifier: Modifier = Modifier) {
    val updater = Updater.get(LocalContext.current)
    val auto by updater.autoCheck.collectAsStateWithLifecycle()
    val state by updater.state.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        PixelSwitchRow(stringResource(R.string.update_auto), stringResource(R.string.update_auto_sub), auto, updater::setAutoCheck)
        Text(stringResource(R.string.update_installed, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft)
        PixelButton(
            stringResource(R.string.update_check), updater::check, Modifier.fillMaxWidth(), ButtonKind.SECONDARY,
            enabled = state !is UpdateState.Checking && state !is UpdateState.Downloading,
        )
        UpdateCard(showOutcome = true)
    }
}

/** The updater's state as a card. [showOutcome] also shows "checking" and "up to date", and leaves out the card: settings have their own. */
@Composable
fun UpdateCard(showOutcome: Boolean, modifier: Modifier = Modifier) {
    val updater = Updater.get(LocalContext.current)
    val state by updater.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { updater.resumeAfterPermission() }
    val visible = state !is UpdateState.Idle && (showOutcome || state.isActionable)
    // Keep drawing the last state while the card folds away.
    var shown by remember { mutableStateOf(state) }
    if (visible) shown = state
    AnimatedVisibility(visible, modifier, enter = expandVertically(), exit = shrinkVertically()) {
        if (showOutcome) {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp)) { UpdateCardContent(shown, updater) }
            return@AnimatedVisibility
        }
        val accent = if (shown is UpdateState.Failed) Pixel.Danger else if (shown.isActionable) Pixel.Accent else Pixel.Border
        PixelPanel(Modifier.fillMaxWidth(), accent) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { UpdateCardContent(shown, updater) }
        }
    }
}

@Composable
private fun UpdateCardContent(state: UpdateState, updater: Updater) {
    val context = LocalContext.current
    when (state) {
        UpdateState.Idle -> Unit
        UpdateState.Checking -> Heading(Sprite.HOURGLASS, stringResource(R.string.update_checking))
        is UpdateState.UpToDate -> Text(
            if (state.latestTag == null) stringResource(R.string.update_none_found)
            else stringResource(R.string.update_latest, state.latestTag.removePrefix("v")),
        )
        is UpdateState.Available -> {
            NewVersion(state.release)
            PixelButton(stringResource(R.string.update_now), { updater.downloadAndInstall(state.release) }, Modifier.fillMaxWidth())
        }
        is UpdateState.Downloading -> {
            Heading(Sprite.KEY, stringResource(R.string.update_downloading, state.release.versionName))
            DownloadProgress(state.progress, state.release.apkSize)
        }
        is UpdateState.Installing -> {
            Text(stringResource(R.string.update_installing, state.release.versionName))
            val confirm by updater.confirmation.collectAsStateWithLifecycle()
            if (confirm != null) PixelButton(stringResource(R.string.update_confirm), updater::showConfirmation, Modifier.fillMaxWidth())
        }
        is UpdateState.NeedsInstallPermission -> {
            NewVersion(state.release)
            val appName = remember { context.applicationInfo.loadLabel(context.packageManager).toString() }
            Text(stringResource(R.string.update_permission, appName))
            PixelButton(stringResource(R.string.update_allow), { context.startActivity(updater.installPermissionIntent()) }, Modifier.fillMaxWidth())
        }
        is UpdateState.Failed -> {
            Text(stringResource(state.message, state.detail), color = Pixel.Danger)
            PixelButton(
                stringResource(R.string.update_retry), { state.release?.let(updater::downloadAndInstall) ?: updater.check() },
                Modifier.fillMaxWidth(), ButtonKind.SECONDARY,
            )
        }
    }
}

@Composable
private fun Heading(icon: Sprite, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    PixelIcon(icon, null, size = 20.dp)
    Spacer(Modifier.width(10.dp))
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun NewVersion(release: ReleaseInfo) {
    Heading(Sprite.GEM, stringResource(R.string.update_new_version, release.versionName))
    if (release.apkSize > 0) {
        Text(stringResource(R.string.update_download_size, sizeText(release.apkSize)), style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
    }
    if (release.notes.isNotBlank()) Text(release.notes, maxLines = 6, overflow = TextOverflow.Ellipsis, color = Pixel.TextSoft)
}

/** A progress bar with "45% of 2.4 MB" under it; [progress] is null while the size is unknown. */
@Composable
private fun DownloadProgress(progress: Float?, bytes: Long) {
    PixelBar(progress, color = Pixel.Accent)
    Text(
        if (progress == null) stringResource(R.string.update_progress_unknown)
        else stringResource(R.string.update_progress, (progress * 100).toInt(), sizeText(bytes)),
        style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft,
    )
}

@Composable
private fun sizeText(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)
