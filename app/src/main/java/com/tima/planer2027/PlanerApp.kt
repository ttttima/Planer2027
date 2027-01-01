package com.tima.planer2027

import android.app.Application
import android.content.Context
import com.tima.planer2027.data.Repository
import com.tima.planer2027.data.Settings
import com.tima.planer2027.data.SettingsStore
import com.tima.planer2027.notify.DayResults
import com.tima.planer2027.notify.WakeAlarm
import com.tima.planer2027.track.Trackers
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.widget.PlannerWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

class PlanerApp : Application() {
    /** Lives as long as the process: for work that must outlast a screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings by lazy { SettingsStore(this) }
    val repo by lazy { Repository(this, settings) }

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        fun apply(s: Settings) { Pixel.look = s.look; Words.lang = s.lang }
        apply(settings.settings.value)
        scope.launch { settings.settings.collect(::apply) }
        DayResults.schedule(this)
        WakeAlarm.restore(this)
        Trackers.start(this)
        scope.launch {
            combine(repo.changes, settings.settings) { _, _ -> }.debounce(400).collect { PlannerWidget.refresh(this@PlanerApp) }
        }
    }
}

val Context.planer: PlanerApp get() = applicationContext as PlanerApp
