package com.tima.planer2027.notify

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tima.planer2027.tr
import com.tima.planer2027.ui.clockText
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.PixelTheme
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.today.rememberMinute

/** The ringing alarm, also over the lock screen. Closes itself when the alarm stops. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        // The manifest says the same, but only from Android 8.1 on.
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 27) window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val ringing by WakeAlarm.ringing.collectAsStateWithLifecycle()
            LaunchedEffect(ringing) { if (!ringing) finishAndRemoveTask() }
            val now by rememberMinute()
            PixelTheme {
                Box(Modifier.fillMaxSize().background(Pixel.Background), Alignment.Center) {
                    PixelScene(Scene.MIDNIGHT, Modifier.matchParentSize())
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Pixel.Background.copy(alpha = 0.55f), Color.Transparent, Pixel.Background))))
                    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                        Column(Modifier.padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(clockText(this@AlarmActivity, now), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 64.sp, lineHeight = 72.sp))
                            Text(alarmOver(), style = MaterialTheme.typography.titleMedium)
                        }
                        PixelButton(tr("Stop", "Zatrzymaj"), { WakeAlarm.stop(this@AlarmActivity) }, Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(min = 72.dp))
                    }
                }
            }
        }
    }
}
