package com.tima.planer2027.ui.journal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDate

/** The local date, kept right over midnight and time zone changes while the screen is visible. */
@Composable
internal fun rememberToday(): LocalDate {
    val owner = LocalLifecycleOwner.current
    val today by produceState(LocalDate.now(), owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { value = LocalDate.now(); delay(15_000) }
        }
    }
    return today
}
