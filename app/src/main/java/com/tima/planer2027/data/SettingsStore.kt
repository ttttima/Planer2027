package com.tima.planer2027.data

import android.content.Context
import androidx.core.content.edit
import com.tima.planer2027.Lang
import com.tima.planer2027.track.Home
import com.tima.planer2027.track.TIKTOK
import com.tima.planer2027.ui.pixel.Look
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
    /** At home, asks whether [homeApps] are really wanted. These and [trackTrail] belong to this phone and are not in backup files. */
    val homeReminder: Boolean = false,
    val home: Home? = null,
    val homeApps: Set<String> = TIKTOK,
    /** Keeps the places of the day until its results are out. Needs [trackOutdoors], whose service does the work. */
    val trackTrail: Boolean = false,
    val look: Look = Look.MIDNIGHT,
    val lang: Lang = Lang.ENGLISH,
)

/** The first look for a name this version does not know. */
fun lookOf(name: String?): Look = Look.entries.firstOrNull { it.name == name } ?: Look.MIDNIGHT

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
            putString("look", s.look.name); putString("lang", s.lang.name); putBoolean("track_trail", s.trackTrail); putBoolean("home_reminder", s.homeReminder); putStringSet("home_apps", s.homeApps)
            // As text: preferences have no doubles, and a float is off by metres.
            if (s.home == null) { remove("home_lat"); remove("home_lon") } else { putString("home_lat", s.home.lat.toString()); putString("home_lon", s.home.lon.toString()) }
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
            look = lookOf(prefs.getString("look", null)),
            lang = Lang.of(prefs.getString("lang", null)),
            trackTrail = prefs.getBoolean("track_trail", d.trackTrail),
            homeReminder = prefs.getBoolean("home_reminder", d.homeReminder),
            home = prefs.getString("home_lat", null)?.toDoubleOrNull()?.let { lat -> prefs.getString("home_lon", null)?.toDoubleOrNull()?.let { Home(lat, it) } },
            homeApps = prefs.getStringSet("home_apps", null)?.toSet() ?: d.homeApps,
        )
    }
}
