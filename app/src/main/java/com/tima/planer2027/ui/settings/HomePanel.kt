package com.tima.planer2027.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tima.planer2027.data.Settings
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.track.Access
import com.tima.planer2027.track.Home
import com.tima.planer2027.track.HomeReminder
import com.tima.planer2027.track.TIKTOK
import com.tima.planer2027.track.Trackers
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelCheckRow
import com.tima.planer2027.ui.pixel.PixelDialog
import com.tima.planer2027.ui.pixel.PixelSwitchRow
import com.tima.planer2027.ui.pixel.Sprite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where home is, and the apps to ask about there. */
@Composable
internal fun HomePanel(settings: Settings, gate: AccessGate) = SettingsGroup(tr("Home reminder", "Przypomnienie w domu"), Sprite.CASTLE) {
    val app = LocalContext.current.planer
    val scope = rememberCoroutineScope()
    var looking by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val needed = listOf(Access.USAGE, Access.LOCATION, Access.BACKGROUND_LOCATION, Access.NOTIFICATIONS).filter { gate.supported(it) && gate.status != null && !gate.has(it) }
    fun change(edit: (Settings) -> Settings) { app.settings.update(edit); Trackers.start(app) }
    fun setHome() {
        if (!gate.has(Access.LOCATION)) { gate.request(Access.LOCATION); return }
        looking = true; outcome = null
        scope.launch {
            val here = try { withContext(Dispatchers.Default) { HomeReminder.locate(app, goodEnough = 30f) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            looking = false
            outcome = if (here == null) false to tr(
                "Could not find this place. Check that location is switched on, go near a window and try again.",
                "Nie udało się ustalić tego miejsca. Sprawdź, czy lokalizacja jest włączona, podejdź do okna i spróbuj ponownie.",
            )
            else {
                // The first time this is what the button is for; later the switch keeps its position.
                change { it.copy(home = Home(here.latitude, here.longitude), homeReminder = it.homeReminder || it.home == null) }
                true to tr(
                    "Home is set to where you are now, to within about ${here.accuracy.toInt().coerceAtLeast(1)} m.",
                    "Dom jest ustawiony tu, gdzie teraz jesteś, z dokładnością do około ${here.accuracy.toInt().coerceAtLeast(1)} m.",
                )
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GroupNote(tr(
            "At home, asks if you really want the app you opened, and again every 10 minutes while you keep watching.",
            "W domu pyta, czy na pewno chcesz korzystać z otwartej aplikacji, i ponawia pytanie co 10 minut, dopóki z niej korzystasz.",
        ))
        PixelSwitchRow(
            tr("Ask me at home", "Pytaj mnie w domu"),
            when {
                settings.home == null -> tr("Set your home first", "Najpierw ustaw dom")
                !settings.homeReminder -> tr("Off", "Wyłączone")
                needed.isNotEmpty() -> tr("On, but waiting for access", "Włączone, ale czeka na dostęp")
                else -> tr("On", "Włączone")
            },
            settings.homeReminder && settings.home != null,
            { on -> change { it.copy(homeReminder = on) } }, enabled = settings.home != null,
        )
        PixelButton(
            if (looking) tr("Looking for this place...", "Szukam tego miejsca...") else if (settings.home == null) tr("Set home to where I am now", "Ustaw dom tu, gdzie jestem") else tr("Move home to where I am now", "Przenieś dom tu, gdzie jestem"),
            ::setHome, Modifier.fillMaxWidth(), if (settings.home == null) ButtonKind.PRIMARY else ButtonKind.SECONDARY, enabled = !looking && gate.status != null,
        )
        if (settings.home != null) PixelButton(tr("Forget my home", "Usuń zapisany dom"), { outcome = null; change { it.copy(home = null, homeReminder = false) } }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, enabled = !looking)
        outcome?.let { (ok, text) -> StatusText(text, if (ok) Pixel.Text else Pixel.Pink) }
        PixelButton(tr("Apps: ${appsText(app, settings.homeApps)}", "Aplikacje: ${appsText(app, settings.homeApps)}"), { choosing = true }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
        if (settings.homeReminder) needed.forEach { Divider(); AccessRow(gate, it) }
        GroupNote(tr("Your home stays on this phone. It is not in backup files.", "Twój dom zostaje na tym telefonie. Nie ma go w plikach kopii zapasowej."))
    }
    if (choosing) AppsDialog(settings.homeApps, { choosing = false }) { chosen -> change { it.copy(homeApps = chosen) } }
}

@Composable
private fun AppsDialog(chosen: Set<String>, onDismiss: () -> Unit, onChange: (Set<String>) -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<Pair<String, String>>?>(null) { value = withContext(Dispatchers.IO) { installedApps(context) } }
    // Those chosen at the start come first and do not jump while the list is open.
    val first = remember { chosen }
    PixelDialog(tr("Ask about", "Pytaj o"), onDismiss) {
        LazyColumn(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.55f).dp)) {
            items(apps.orEmpty().sortedByDescending { it.first in first }, key = { it.first }) { (pkg, name) ->
                PixelCheckRow(name, pkg in chosen, { on -> onChange(if (on) chosen + pkg else chosen - pkg) })
            }
        }
        Spacer(Modifier.height(16.dp))
        PixelButton(tr("Done", "Gotowe"), onDismiss, Modifier.fillMaxWidth())
    }
}

/** Everything with an icon in the launcher, as package and name, except this app. */
private fun installedApps(context: Context): List<Pair<String, String>> {
    val pm = context.packageManager
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .filter { it.activityInfo.packageName != context.packageName }.distinctBy { it.activityInfo.packageName }
        .map { it.activityInfo.packageName to it.activityInfo.applicationInfo.loadLabel(pm).toString() }.sortedBy { it.second.lowercase() }
}

private fun appsText(context: Context, chosen: Set<String>): String {
    val names = chosen.filter { it !in TIKTOK }.mapNotNull { runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(it, 0)).toString() } }.getOrNull() }.sorted()
    val all = (if (chosen.any { it in TIKTOK }) listOf("TikTok") else emptyList()) + names
    return when { all.isEmpty() -> tr("none", "brak"); all.size <= 2 -> all.joinToString(", "); else -> all.take(2).joinToString(", ") + tr(" and ${all.size - 2} more", " i jeszcze ${all.size - 2}") }
}
