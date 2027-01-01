package com.tima.planer2027.ui.today

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.Repository
import com.tima.planer2027.data.Settings
import com.tima.planer2027.planer
import com.tima.planer2027.track.Trackers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/** Today's date, updated at midnight; looked at every minute because the clock and the time zone can change. */
@Composable
internal fun rememberToday(): State<LocalDate> {
    val owner = LocalLifecycleOwner.current
    val today = remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = ZonedDateTime.now()
                today.value = now.toLocalDate()
                val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
                delay(Duration.between(now, midnight).toMillis().plus(20).coerceIn(20, 60_000))
            }
        }
    }
    return today
}

/** Keeps today's tracked numbers moving while they are on screen. The activity syncs once on resume. */
@Composable
internal fun KeepSynced() {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { delay(120_000); Trackers.sync(context) }
        }
    }
}

/** null until known. Read again on every return to the app, as access is granted on system screens. */
@Composable
internal fun rememberTrackerStates(settings: Settings): Map<Metric, TrackerState>? {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val states by produceState<Map<Metric, TrackerState>?>(null, settings, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            value = withContext(Dispatchers.IO) {
                Metric.entries.associateWith { m -> trackerState(m, settings, { Trackers.has(context, it) }, { Trackers.supported(context, it) }) }
            }
        }
    }
    return states
}

/** A write that finishes even if the screen is left. */
internal fun Context.write(block: suspend Repository.() -> Unit) {
    val app = planer
    app.scope.launch { app.repo.block() }
}
