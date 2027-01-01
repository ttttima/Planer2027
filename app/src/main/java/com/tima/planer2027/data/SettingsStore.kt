package com.tima.planer2027.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Settings(
    val onboarded: Boolean = false,
    val goals: Goals = Goals(),
    val weights: Map<ScorePart, Int> = ScorePart.entries.associateWith { it.defaultWeight },
    /** When the day results arrive, local time. */
    val resultsHour: Int = 23,
    val resultsMinute: Int = 0,
    val resultsEnabled: Boolean = true,
    /** Runs the foreground service that estimates time outdoors. */
    val trackOutdoors: Boolean = false,
    val useHealthConnect: Boolean = false,
    /** One tap on "drink". */
    val cupMl: Int = 250,
)

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<Settings> = state.asStateFlow()

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        val s = change(state.value)
        prefs.edit {
            putBoolean("onboarded", s.onboarded)
            putInt("goal_screen", s.goals.screenMin); putInt("goal_outdoor", s.goals.outdoorMin)
            putInt("goal_water", s.goals.waterMl); putInt("goal_workout", s.goals.workoutMin)
            putInt("goal_steps", s.goals.steps); putInt("goal_sleep", s.goals.sleepMin)
            s.weights.forEach { (p, w) -> putInt("weight_${p.key}", w) }
            putInt("results_hour", s.resultsHour); putInt("results_minute", s.resultsMinute)
            putBoolean("results_enabled", s.resultsEnabled)
            putBoolean("track_outdoors", s.trackOutdoors); putBoolean("health_connect", s.useHealthConnect)
            putInt("cup_ml", s.cupMl)
        }
        state.value = s
    }

    private fun read(): Settings {
        val d = Settings(); val g = d.goals
        return Settings(
            onboarded = prefs.getBoolean("onboarded", false),
            goals = Goals(
                prefs.getInt("goal_screen", g.screenMin), prefs.getInt("goal_outdoor", g.outdoorMin),
                prefs.getInt("goal_water", g.waterMl), prefs.getInt("goal_workout", g.workoutMin),
                prefs.getInt("goal_steps", g.steps), prefs.getInt("goal_sleep", g.sleepMin),
            ),
            weights = ScorePart.entries.associateWith { prefs.getInt("weight_${it.key}", it.defaultWeight) },
            resultsHour = prefs.getInt("results_hour", d.resultsHour),
            resultsMinute = prefs.getInt("results_minute", d.resultsMinute),
            resultsEnabled = prefs.getBoolean("results_enabled", d.resultsEnabled),
            trackOutdoors = prefs.getBoolean("track_outdoors", d.trackOutdoors),
            useHealthConnect = prefs.getBoolean("health_connect", d.useHealthConnect),
            cupMl = prefs.getInt("cup_ml", d.cupMl),
        )
    }
}
