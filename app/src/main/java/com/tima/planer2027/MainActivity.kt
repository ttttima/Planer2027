package com.tima.planer2027

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.lifecycleScope
import com.tima.planer2027.track.Trackers
import com.tima.planer2027.ui.AppRoot
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.pixel.Look
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.systemBars
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** A screen asked for by a notification or the widget; AppRoot opens it and sets null. */
    private val requested = MutableStateFlow<Dest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(systemBars(), systemBars())
        // Reopened from Recents, the intent is an old one: yesterday's notification must not open again.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) requested.value = destOf(intent)
        setContent {
            val look = Pixel.look
            LaunchedEffect(look) {
                enableEdgeToEdge(systemBars(), systemBars())
                window.setBackgroundDrawable(Pixel.Background.toArgb().toDrawable())
                // Remembered by the system for the next start.
                if (Build.VERSION.SDK_INT >= 31) splashScreen.setSplashScreenTheme(when (look) {
                    Look.MIDNIGHT -> R.style.Theme_Planer; Look.FOREST -> R.style.Theme_Planer_Forest
                    Look.WHITE -> R.style.Theme_Planer_White; Look.BLACK -> R.style.Theme_Planer_Black
                })
            }
            AppRoot(requested)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested.value = destOf(intent)
    }

    override fun onResume() {
        super.onResume()
        // The user may have just granted a permission in system settings.
        Trackers.start(this)
        lifecycleScope.launch { Trackers.sync(this@MainActivity) }
    }

    companion object {
        private const val EXTRA_DEST = "dest"
        /** Opens the app on [dest]. */
        fun intent(context: Context, dest: Dest): Intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_DEST, dest.encode()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        private fun destOf(intent: Intent): Dest? = intent.getStringExtra(EXTRA_DEST)?.let(Dest::decode)
    }
}
