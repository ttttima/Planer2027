package com.tima.planer2027.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.Words
import com.tima.planer2027.planer
import com.tima.planer2027.ui.journal.JournalScreen
import com.tima.planer2027.ui.pixel.MaxContentWidth
import com.tima.planer2027.ui.pixel.PixelNavBar
import com.tima.planer2027.ui.pixel.PixelTheme
import com.tima.planer2027.ui.pixel.atmosphere
import com.tima.planer2027.ui.settings.OnboardingScreen
import com.tima.planer2027.ui.settings.SettingsScreen
import com.tima.planer2027.ui.stats.StatsScreen
import com.tima.planer2027.ui.today.DayScreen
import com.tima.planer2027.ui.today.ResultsScreen
import com.tima.planer2027.ui.today.TodayScreen
import com.tima.planer2027.ui.year.MonthScreen
import com.tima.planer2027.ui.year.YearScreen
import kotlinx.coroutines.flow.MutableStateFlow

private val NavSaver = Saver<Nav, ArrayList<String>>(
    save = { ArrayList(it.stack.map(Dest::encode)) },
    restore = { Nav(it.mapNotNull(Dest::decode).ifEmpty { listOf(Dest.Today) }) },
)

/** Screens fill the space they get, scroll themselves, and do not handle system bars or the keyboard. */
@Composable
fun AppRoot(requested: MutableStateFlow<Dest?>) = PixelTheme {
    val settings by LocalContext.current.planer.settings.settings.collectAsStateWithLifecycle()
    val nav = rememberSaveable(saver = NavSaver) { Nav() }
    val wanted by requested.collectAsStateWithLifecycle()
    LaunchedEffect(wanted) { wanted?.let { nav.open(it); requested.value = null } }
    // Texts are remembered in many places; a new language starts the screens afresh.
    key(Words.lang) { Box(Modifier.fillMaxSize().atmosphere()) {
        if (!settings.onboarded) {
            Centred(Modifier.fillMaxSize()) { OnboardingScreen() }
            return@Box
        }
        BackHandler(nav.canGoBack) { nav.back() }
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            val screens = rememberSaveableStateHolder()
            Centred(Modifier.weight(1f).imePadding()) {
                val dest = nav.current
                key(dest) {
                    screens.SaveableStateProvider(dest.encode()) {
                        when (dest) {
                            Dest.Today -> TodayScreen(nav)
                            Dest.Year -> YearScreen(nav)
                            Dest.Journal -> JournalScreen(nav)
                            Dest.Stats -> StatsScreen(nav)
                            Dest.Settings -> SettingsScreen(nav)
                            is Dest.Month -> MonthScreen(dest.month, nav)
                            is Dest.Day -> DayScreen(dest.date, nav)
                            is Dest.Results -> ResultsScreen(dest.date, nav)
                        }
                    }
                }
            }
            if (WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) == 0) PixelNavBar(nav.stack.first(), nav::open)
        }
    } }
}

/** Lines and tiles that run across a whole tablet are hard to read. */
@Composable
private fun Centred(modifier: Modifier, content: @Composable () -> Unit) =
    Box(modifier.fillMaxWidth(), Alignment.TopCenter) { Box(Modifier.widthIn(max = MaxContentWidth).fillMaxSize()) { content() } }
