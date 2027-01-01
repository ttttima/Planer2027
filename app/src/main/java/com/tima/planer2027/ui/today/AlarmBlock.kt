package com.tima.planer2027.ui.today

import android.media.AudioManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.notify.WakeAlarm
import com.tima.planer2027.notify.alarmOver
import com.tima.planer2027.ui.clockText
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelIcon
import com.tima.planer2027.ui.pixel.PixelPanel
import com.tima.planer2027.ui.pixel.Sprite
import kotlinx.coroutines.delay

/** The time in milliseconds, renewed when a minute is over. */
@Composable
internal fun rememberMinute(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) { delay(60_000 - System.currentTimeMillis() % 60_000 + 20); value = System.currentTimeMillis() }
}

/** One button: an alarm after [sleepMin], the sleep goal, whatever time it is. */
@Composable
internal fun AlarmBlock(sleepMin: Int) {
    val context = LocalContext.current
    val at by WakeAlarm.at.collectAsStateWithLifecycle()
    val ringing by WakeAlarm.ringing.collectAsStateWithLifecycle()
    val minute by rememberMinute()
    var failed by remember { mutableStateOf(false) }
    val time = at
    PixelPanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(Sprite.BELL, null, size = 20.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(if (ringing) "Ringing" else if (time != null) clockText(context, time) else "Alarm", style = MaterialTheme.typography.titleMedium)
                // Counted from now when it was just set: the minute on screen may be almost over.
                val left = time?.let { ((it - maxOf(minute, System.currentTimeMillis()) + 59_999) / 60_000).toInt().coerceAtLeast(0) }
                val muted = time != null && remember(time, minute) { context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) == 0 }
                Hint(
                    when {
                        ringing -> alarmOver()
                        failed -> "The phone did not allow an alarm"
                        muted -> "The alarm volume of this phone is off"
                        left != null -> "Rings in ${minutesText(left)}"
                        else -> "Sleep goal ${minutesText(sleepMin)}. Rings once"
                    },
                )
            }
            Spacer(Modifier.width(12.dp))
            when {
                ringing -> PixelButton("Stop", { WakeAlarm.stop(context) })
                time != null -> PixelButton("Turn off", { WakeAlarm.clear(context) }, kind = ButtonKind.SECONDARY)
                else -> PixelButton("Ring in ${minutesText(sleepMin)}", { failed = !WakeAlarm.set(context, sleepMin) })
            }
        }
    }
}
