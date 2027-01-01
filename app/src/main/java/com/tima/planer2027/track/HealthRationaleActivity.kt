package com.tima.planer2027.track

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tima.planer2027.tr
import com.tima.planer2027.ui.pixel.MaxContentWidth
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.PixelTheme
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.SectionHeader
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.pixel.atmosphere

/** Health Connect shows this when asked why the app wants its data. */
class HealthRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        setContent { PixelTheme { Rationale(::finish) } }
    }
}

@Composable
private fun Rationale(onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().atmosphere().safeDrawingPadding().verticalScroll(rememberScrollState()).wrapContentWidth()
            .widthIn(max = MaxContentWidth).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(tr("Your health data", "Twoje dane o zdrowiu"), onClose)
        Block(
            tr("What is read", "Co jest odczytywane"), Sprite.HEART,
            tr(
                "Steps, sleep, workouts, distance, calories and water from Health Connect, for the last 7 days. Planer 2027 only reads: it never changes anything there.",
                "Kroki, sen, treningi, dystans, kalorie i woda z Health Connect, z ostatnich 7 dni. Planer 2027 tylko czyta: nigdy nic tam nie zmienia.",
            ),
        )
        Block(
            tr("What it is for", "Do czego to służy"), Sprite.CROWN,
            tr(
                "It fills in your day by itself and counts towards your daily score from 0 to 100. Nothing else.",
                "Samo uzupełnia Twój dzień i liczy się do wyniku dnia od 0 do 100. Do niczego więcej.",
            ),
        )
        Block(
            tr("Where it stays", "Gdzie to zostaje"), Sprite.LOCK,
            tr(
                "On this phone. There is no account, no server, no ads and no analytics. It leaves the phone only if you export a backup or move to a new phone yourself.",
                "Na tym telefonie. Nie ma konta, serwera, reklam ani analityki. Dane opuszczą telefon tylko wtedy, gdy wyeksportujesz kopię zapasową albo przeniesiesz się na nowy telefon.",
            ),
        )
        Block(
            tr("You decide", "Ty decydujesz"), Sprite.SHIELD,
            tr(
                "Every kind of data is optional, and you can take access back at any time in Health Connect. What was already filled in stays in the planner until you remove the app.",
                "Każdy rodzaj danych jest opcjonalny, a dostęp możesz w każdej chwili cofnąć w Health Connect. To, co już uzupełnione, zostaje w planerze, dopóki nie usuniesz aplikacji.",
            ),
        )
        PixelButton(tr("Close", "Zamknij"), onClose, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Block(title: String, icon: Sprite, text: String) = PixelPanel(Modifier.fillMaxWidth()) {
    SectionHeader(title, icon = icon)
    Spacer(Modifier.height(4.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Pixel.TextSoft)
}
