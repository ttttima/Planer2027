package com.tima.planer2027.ui.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.tima.planer2027.notify.DayResults
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.track.Access
import com.tima.planer2027.track.Trackers
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.Sprite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AccessStatus { GRANTED, MISSING, UNSUPPORTED }

private val AccessSetSaver = listSaver<MutableState<Set<Access>>, String>(
    save = { s -> s.value.map { it.name } },
    restore = { l -> mutableStateOf(l.map(Access::valueOf).toSet()) },
)

/** Asks for what the trackers need and knows what is granted. One per screen. */
@Stable
class AccessGate internal constructor(
    private val context: Context,
    private val activity: Activity?,
    private val scope: CoroutineScope,
    waiting: MutableState<Set<Access>>,
    refused: MutableState<Set<Access>>,
) {
    /** null until the first look. */
    var status by mutableStateOf<Map<Access, AccessStatus>?>(null)
        private set
    /** Asked for on this screen and not granted yet. */
    private var waiting by waiting
    /** Said no, maybe for good: Android may not ask again. */
    var refused by refused
        private set
    var error by mutableStateOf<String?>(null)
        private set
    internal var askRuntime: (Array<String>) -> Unit = {}
    internal var askHealth: (Set<String>) -> Unit = {}

    fun has(access: Access) = status?.get(access) == AccessStatus.GRANTED
    fun supported(access: Access) = status?.get(access) != AccessStatus.UNSUPPORTED

    fun request(access: Access) {
        error = null
        waiting = waiting + access
        val permissions = Trackers.permissions(access)
        try {
            // Not null if Health Connect itself is missing or too old: then only the store helps.
            val store = if (access == Access.HEALTH_CONNECT) Trackers.settingsIntent(context, access) else null
            when {
                store != null -> open(store)
                access == Access.HEALTH_CONNECT && permissions.isNotEmpty() -> askHealth(permissions.toSet())
                permissions.isNotEmpty() -> askRuntime(permissions)
                else -> open(Trackers.settingsIntent(context, access) ?: appInfo())
            }
        } catch (_: Exception) {
            error = tr("This phone could not open that question. Try the app info page.", "Telefon nie mógł otworzyć tego pytania. Spróbuj na stronie informacji o aplikacji.")
        }
    }

    /** Where a permission can be switched on after Android stopped asking. */
    fun openSettingsFor(access: Access) {
        waiting = waiting + access
        open(if (access == Access.HEALTH_CONNECT) Trackers.settingsIntent(context, access) ?: Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS) else appInfo())
    }

    fun openAppInfo() = open(appInfo())

    private fun appInfo() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    private fun open(intent: Intent) {
        error = null
        // Some phones lack the exact screen; app info always exists.
        runCatching { (activity ?: context).startActivity(intent.forTask()) }
            .recoverCatching { (activity ?: context).startActivity(appInfo().forTask()) }
            .onFailure { error = tr("This phone could not open its settings.", "Telefon nie mógł otworzyć ustawień.") }
    }
    private fun Intent.forTask() = if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else this

    internal fun onRuntimeResult(result: Map<String, Boolean>) {
        // No rationale after a refusal: closed without an answer, or refused for good. Android does not tell which.
        val silent = result.filter { (p, ok) -> !ok && activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, p) }.keys
        refused = refused + waiting.filter { a -> a != Access.HEALTH_CONNECT && Trackers.permissions(a).any { it in silent } }
        refresh()
    }

    internal fun onHealthResult(granted: Set<String>) {
        val ours = Trackers.permissions(Access.HEALTH_CONNECT).any { it in granted }
        if (ours) {
            // Some of the data is enough to be useful.
            waiting = waiting - Access.HEALTH_CONNECT
            refused = refused - Access.HEALTH_CONNECT
            scope.launch { onGranted(setOf(Access.HEALTH_CONNECT)) }
        } else {
            refused = refused + Access.HEALTH_CONNECT
            refresh()
        }
    }

    fun refresh() {
        scope.launch {
            status = read()
            // Its answer is not known at once, and may have changed in its own settings.
            Trackers.refreshHealth(context)
            val now = read()
            status = now
            val granted = now.filterValues { it == AccessStatus.GRANTED }.keys
            val fresh = waiting intersect granted
            waiting = waiting - granted
            refused = refused - granted
            if (fresh.isNotEmpty()) onGranted(fresh)
        }
    }

    private suspend fun onGranted(access: Set<Access>) {
        val app = context.planer
        if (Access.LOCATION in access) app.settings.update { it.copy(trackOutdoors = true) }
        if (Access.HEALTH_CONNECT in access) app.settings.update { it.copy(useHealthConnect = true) }
        if (Access.EXACT_ALARM in access || Access.NOTIFICATIONS in access) DayResults.schedule(app)
        Trackers.start(app)
        app.scope.launch { Trackers.sync(app) }.join()
        status = read()
    }

    private suspend fun read() = withContext(Dispatchers.Default) {
        Access.entries.associateWith {
            when {
                !Trackers.supported(context, it) -> AccessStatus.UNSUPPORTED
                Trackers.has(context, it) -> AccessStatus.GRANTED
                else -> AccessStatus.MISSING
            }
        }
    }
}

@Composable
fun rememberAccessGate(): AccessGate {
    val context = LocalContext.current.applicationContext
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val waiting = rememberSaveable(saver = AccessSetSaver) { mutableStateOf(emptySet()) }
    val refused = rememberSaveable(saver = AccessSetSaver) { mutableStateOf(emptySet()) }
    val gate = remember(activity) { AccessGate(context, activity, scope, waiting, refused) }
    val runtime = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions(), gate::onRuntimeResult)
    val health = rememberLauncherForActivityResult(remember { PermissionController.createRequestPermissionResultContract() }, gate::onHealthResult)
    gate.askRuntime = runtime::launch
    gate.askHealth = health::launch
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { gate.refresh() }
    return gate
}

private class AccessText(val title: String, val icon: Sprite, val reason: String)

private fun textOf(access: Access) = when (access) {
    Access.USAGE -> AccessText(tr("Screen time", "Czas ekranu"), Sprite.EYE, tr(
        "Reads how long the screen and each app were used, and from that guesses your sleep. In the list that opens, pick Planer 2027 and switch it on.",
        "Odczytuje, jak długo działał ekran i każda aplikacja, i na tej podstawie szacuje sen. Na liście „Dostęp do danych o użyciu”, która się otworzy, wybierz Planer 2027 i włącz dostęp.",
    ))
    Access.STEPS -> AccessText(tr("Steps", "Kroki"), Sprite.BOOT, tr("Reads the step counter inside your phone.", "Odczytuje licznik kroków w telefonie."))
    Access.LOCATION -> AccessText(tr("Time outdoors", "Czas na dworze"), Sprite.TREE, tr(
        "Tells walking and being outside from buildings and rides, by GPS signal, speed and steps. Shows a small permanent notification while it runs.",
        "Odróżnia spacer i pobyt na dworze od budynków i jazdy po sygnale GPS, prędkości i krokach. Gdy działa, pokazuje małe stałe powiadomienie.",
    ))
    Access.BACKGROUND_LOCATION -> AccessText(tr("Outdoors all the time", "Na dworze przez cały czas"), Sprite.MOON, tr(
        "Keeps counting while the app is closed. Android only does that if you pick \"Allow all the time\" for location.",
        "Liczy dalej, gdy aplikacja jest zamknięta. Android pozwala na to tylko wtedy, gdy dla lokalizacji wybierzesz „Zezwalaj zawsze”.",
    ))
    Access.HEALTH_CONNECT -> AccessText("Health Connect", Sprite.HEART, tr(
        "Takes workouts, sleep, steps, distance, calories and water from your watch or other health apps.",
        "Pobiera treningi, sen, kroki, dystans, kalorie i wodę z zegarka lub innych aplikacji zdrowotnych.",
    ))
    Access.NOTIFICATIONS -> AccessText(tr("Notifications", "Powiadomienia"), Sprite.BELL, tr(
        "Brings your day results every evening, so you can answer what you learned.",
        "Co wieczór przynosi wyniki dnia i pyta, co nowego dziś wiesz.",
    ))
    Access.EXACT_ALARM -> AccessText(tr("On the minute", "Co do minuty"), Sprite.HOURGLASS, tr("Without it Android may deliver your day results late.", "Bez zgody „Alarmy i przypomnienia” Android może dostarczyć wyniki dnia z opóźnieniem."))
}

/** The order that makes sense to ask in: background location must come after location. */
val ACCESS_ORDER = listOf(Access.USAGE, Access.STEPS, Access.LOCATION, Access.BACKGROUND_LOCATION, Access.HEALTH_CONNECT, Access.NOTIFICATIONS, Access.EXACT_ALARM)

/** One tracker: what it is for, whether it works, and the button that makes it work. */
@Composable
fun AccessRow(gate: AccessGate, access: Access, modifier: Modifier = Modifier) {
    val t = textOf(access)
    val status = gate.status?.get(access)
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(t.icon, null, size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Text(t.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(12.dp))
            when (status) {
                AccessStatus.GRANTED -> StatusChip(tr("Granted", "Zgoda"), good = true)
                AccessStatus.MISSING -> StatusChip(tr("Off", "Brak"))
                AccessStatus.UNSUPPORTED -> StatusChip(tr("Not on this phone", "Nie na tym telefonie"))
                null -> StatusChip("--")
            }
        }
        Text(t.reason, style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft)
        if (status != AccessStatus.MISSING) return@Column

        val needsLocation = access == Access.BACKGROUND_LOCATION && !gate.has(Access.LOCATION)
        val refused = access in gate.refused
        if (needsLocation) Text(tr("Allow \"Time outdoors\" first.", "Najpierw zezwól na „Czas na dworze”."), style = MaterialTheme.typography.bodyMedium)
        if (refused) Text(tr(
            "Android did not grant it. If it no longer asks, switch it on in the settings.",
            "Android nie dał zgody. Jeśli już nie pyta, włącz ją w ustawieniach.",
        ), style = MaterialTheme.typography.bodyMedium, color = Pixel.Pink)
        // Quiet: up to seven of these stand below each other, and every one is optional.
        PixelButton(if (refused) tr("Ask again", "Zapytaj ponownie") else tr("Allow", "Zezwól"), { gate.request(access) }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, enabled = !needsLocation)
        if (refused && !needsLocation) PixelButton(tr("Open settings", "Otwórz ustawienia"), { gate.openSettingsFor(access) }, Modifier.fillMaxWidth())
        // Android 13 and later lock this for apps that did not come from a store.
        if (access == Access.USAGE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Text(
                tr(
                    "Greyed out or \"Restricted setting\"? Android does that to apps installed from a file. Tap the greyed entry once, then open app info, tap the three dots at the top, choose \"Allow restricted settings\" and try again.",
                    "Opcja jest wyszarzona albo widzisz „Ustawienie z ograniczonym dostępem”? Android robi tak z aplikacjami zainstalowanymi z pliku. Dotknij raz wyszarzonej pozycji, otwórz informacje o aplikacji, dotknij trzech kropek u góry, wybierz „Zezwól na ustawienia z ograniczonym dostępem” i spróbuj ponownie.",
                ),
                style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft,
            )
            PixelButton(tr("Open app info", "Informacje o aplikacji"), gate::openAppInfo, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
        }
    }
}
