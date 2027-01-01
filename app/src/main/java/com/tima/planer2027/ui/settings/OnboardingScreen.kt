package com.tima.planer2027.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.PlanerApp
import com.tima.planer2027.notify.DayResults
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.track.Trackers
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelCheckRow
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.Round
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.pixel.Sprite
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val LAST_PAGE = 3

/** Shown until settings.onboarded is true. Handles its own system bar insets. */
@Composable
fun OnboardingScreen() {
    val app = LocalContext.current.planer
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val gate = rememberAccessGate()
    var page by rememberSaveable { mutableIntStateOf(0) }
    /** Bit per entry of STARTER_HABITS. */
    var picked by rememberSaveable { mutableIntStateOf(0) }
    var finishing by remember { mutableStateOf(false) }
    BackHandler(page > 0 && !finishing) { page-- }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), Arrangement.spacedBy(16.dp)) {
        // Every page starts at its top.
        key(page) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                PixelScene(Scene.HORIZON, Modifier.fillMaxWidth().height(if (page == 0) 260.dp else 112.dp).clip(Round.Card))
                when (page) {
                    0 -> {
                        LanguageRow(settings.lang) { lang -> app.settings.update { it.copy(lang = lang) } }
                        Welcome()
                    }
                    1 -> {
                        Title(page, tr("Your goals", "Twoje cele"), tr(
                            "They decide how your days are scored. You can change them any time in Settings.",
                            "Od nich zależy wynik każdego dnia. Możesz je zmienić w każdej chwili w Ustawieniach.",
                        ))
                        PixelPanel(Modifier.fillMaxWidth()) { GoalSteppers(settings, app.settings::update) }
                    }
                    2 -> {
                        Title(page, tr("Automatic tracking", "Automatyczne śledzenie"), tr(
                            "Each access fills in a part of your day by itself. Skip what you do not want; you can still type it in.",
                            "Każdy dostęp sam uzupełnia część dnia. Pomiń to, czego nie chcesz; nadal możesz wpisać to ręcznie.",
                        ))
                        gate.error?.let { StatusText(it, Pixel.Danger) }
                        ACCESS_ORDER.filter(gate::supported).forEach { a ->
                            key(a) { PixelPanel(Modifier.fillMaxWidth(), if (gate.has(a)) Pixel.Primary else Pixel.Border) { AccessRow(gate, a) } }
                        }
                    }
                    else -> {
                        Title(page, tr("First habits", "Pierwsze nawyki"), tr("Pick a few to start with, or none. Add your own in Settings.", "Wybierz kilka na początek albo żadnego. Własne dodasz w Ustawieniach."))
                        PixelPanel(Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                STARTER_HABITS.forEachIndexed { i, h ->
                                    PixelCheckRow(h.name, picked shr i and 1 == 1, { picked = picked xor (1 shl i) }, icon = h.icon)
                                }
                            }
                        }
                    }
                }
            }
        }
        PixelBar((page + 1f) / (LAST_PAGE + 1))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (page > 0) PixelButton(tr("Back", "Wstecz"), { page-- }, Modifier.weight(1f), ButtonKind.SECONDARY, enabled = !finishing)
            PixelButton(
                when (page) { 0 -> tr("Get started", "Zaczynamy"); LAST_PAGE -> tr("Finish", "Zakończ"); else -> tr("Next", "Dalej") },
                {
                    if (page < LAST_PAGE) page++ else {
                        finishing = true
                        finish(app, STARTER_HABITS.filterIndexed { i, _ -> picked shr i and 1 == 1 })
                    }
                },
                Modifier.weight(1f), enabled = !finishing,
            )
        }
    }
}

private fun finish(app: PlanerApp, habits: List<StarterHabit>) = app.scope.launch {
    // Android may have closed the app halfway through an earlier try.
    runCatching {
        val have = app.repo.habits().first().map { it.name }
        habits.filter { it.name !in have }.forEach { app.repo.addHabit(it.name, it.icon.name) }
    }
    app.settings.update { it.copy(onboarded = true) }
    DayResults.schedule(app)
    Trackers.start(app)
    Trackers.sync(app)
}

@Composable
private fun Title(page: Int, title: String, text: String) = Column(Modifier.padding(top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
    Text(tr("Step ${page + 1} of ${LAST_PAGE + 1}", "Krok ${page + 1} z ${LAST_PAGE + 1}"), style = MaterialTheme.typography.labelMedium, color = Pixel.Pink)
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
    Text(text, style = MaterialTheme.typography.bodyLarge, color = Pixel.TextSoft)
}

@Composable
private fun Welcome() = Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
    Text("Planer 2027", Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
    Text(
        tr(
            "A whole year lies ahead. Plan your days, let the phone keep track, and see your score from 0 to 100 every night.",
            "Przed Tobą cały rok. Planuj dni, telefon zadba o pomiary, a co wieczór zobaczysz swój wynik od 0 do 100.",
        ),
        style = MaterialTheme.typography.bodyLarge, color = Pixel.TextSoft, textAlign = TextAlign.Center,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        PixelIcon(Sprite.LOCK, null, size = 16.dp, tint = Pixel.Light)
        Spacer(Modifier.width(8.dp))
        Text(tr("Everything stays on this phone.", "Wszystko zostaje na tym telefonie."), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium)
    }
}
