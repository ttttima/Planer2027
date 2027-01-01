package com.tima.planer2027.track

import android.Manifest
import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.AlarmManager
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.planer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** What a tracker needs before it can work, for onboarding and settings. */
enum class Access { USAGE, STEPS, LOCATION, BACKGROUND_LOCATION, HEALTH_CONNECT, NOTIFICATIONS, EXACT_ALARM }

/** The one entry point to everything that is tracked automatically. */
object Trackers {
    /** Everything read from Health Connect. The user may grant only some of it. */
    val HEALTH_PERMISSIONS: Set<String> get() = Health.PERMISSIONS

    private val started = AtomicBoolean()
    private val syncing = Mutex()

    /** Starts or stops background work to match settings and permissions. Cheap, safe to call often, never throws. */
    fun start(context: Context) {
        val app = context.applicationContext
        if (started.compareAndSet(false, true)) attempt("start") {
            WorkManager.getInstance(app).enqueueUniquePeriodicWork(
                "track", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).build(),
            )
            app.planer.scope.launch {
                app.planer.settings.settings.map { listOf(it.trackOutdoors, it.useHealthConnect, it.homeReminder && it.home != null) }.distinctUntilChanged().drop(1).collect {
                    start(app)
                    sync(app)
                }
            }
        }
        attempt("steps") { Steps.listen(app) }
        attempt("outdoors") { OutdoorService.apply(app) }
    }

    /** Reads every source now and stores today and the last days. Never throws. */
    suspend fun sync(context: Context) {
        val app = context.applicationContext
        withContext(Dispatchers.IO) {
            syncing.withLock { attempt("sync") { syncLocked(app) } }
        }
    }

    private suspend fun syncLocked(app: Context) {
        val zone = ZoneId.systemDefault(); val repo = app.planer.repo
        checkPhone(app, zone)
        var nights = emptyMap<LocalDate, Int>()
        var steps = emptyMap<LocalDate, Int>()
        var health = emptyMap<LocalDate, Map<Metric, Int>>()
        // Yesterday's points go even if no results came and nothing new was recorded.
        attempt("trail") { Trail.finish(app, LocalDate.now(zone).minusDays(1)) }
        attempt("usage") { nights = Usage.collect(app, zone) }
        attempt("steps") { steps = Steps.collect(app, zone) }
        attempt("health") {
            if (app.planer.settings.settings.value.useHealthConnect) health = withTimeoutOrNull(30_000) { Health.collect(app, zone) }.orEmpty()
            else withTimeoutOrNull(5_000) { Health.refresh(app) }
        }

        // Nights measured by Health Connect stay, even if it cannot be read this time.
        val prefs = trackPrefs(app)
        val measured = prefs.getStringSet(MEASURED_NIGHTS, null).orEmpty() + health.filterValues { Metric.SLEEP_MIN in it }.keys.map { it.toString() }
        prefs.edit { putStringSet(MEASURED_NIGHTS, measured) }

        for (day in nights.keys + steps.keys + health.keys) {
            if (day !in YEAR_START..YEAR_END) continue
            val values = HashMap(health[day].orEmpty())
            if (day.toString() !in measured) nights[day]?.let { values[Metric.SLEEP_MIN] = it }
            // Steps of a day only go up: the sensor and Health Connect each miss some.
            listOfNotNull(steps[day], values[Metric.STEPS]).maxOrNull()?.let {
                values[Metric.STEPS] = maxOf(it, repo.dayNow(day).metrics[Metric.STEPS]?.auto ?: 0)
            }
            attempt("store") { repo.setAuto(day, values) }
        }
    }

    /** Moving to a new phone copies the preferences, but its sensors and events start anew. */
    private fun checkPhone(app: Context, zone: ZoneId) {
        val prefs = trackPrefs(app)
        val id = Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID) ?: return
        val before = prefs.getString(PHONE, null)
        if (before == id) return
        prefs.edit(commit = true) {
            if (before != null) prefs.all.keys.filter { it != MEASURED_NIGHTS }.forEach { remove(it) }
            putString(PHONE, id)
        }
        if (before != null) Usage.startToday(app, zone)
    }

    /** After a backup was restored: this phone's own events must not replace the days that came with it. */
    fun onImported(context: Context) = Usage.startToday(context.applicationContext, ZoneId.systemDefault())

    /** Whether [access] is granted now. For Health Connect, as of the last sync or [refreshHealth]. */
    fun has(context: Context, access: Access): Boolean = when (access) {
        Access.USAGE -> hasUsage(context)
        Access.STEPS -> Build.VERSION.SDK_INT < 29 || granted(context, Manifest.permission.ACTIVITY_RECOGNITION)
        // Approximate location does not include the satellites.
        Access.LOCATION -> granted(context, Manifest.permission.ACCESS_FINE_LOCATION)
        Access.BACKGROUND_LOCATION -> if (Build.VERSION.SDK_INT >= 29) granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) else has(context, Access.LOCATION)
        Access.HEALTH_CONNECT -> Health.granted(context)
        Access.NOTIFICATIONS -> NotificationManagerCompat.from(context).areNotificationsEnabled()
        Access.EXACT_ALARM -> Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    /** Asks Health Connect what is granted, e.g. after its permission screen, and returns whether anything is. Never throws. */
    suspend fun refreshHealth(context: Context): Boolean {
        withContext(Dispatchers.IO) { attempt("health") { withTimeoutOrNull(5_000) { Health.refresh(context.applicationContext) } } }
        return has(context, Access.HEALTH_CONNECT)
    }

    /** Whether this phone supports it at all. */
    fun supported(context: Context, access: Access): Boolean = when (access) {
        Access.STEPS -> Steps.supported(context)
        Access.LOCATION -> context.packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)
        // Part of LOCATION before Android 10.
        Access.BACKGROUND_LOCATION -> Build.VERSION.SDK_INT >= 29 && supported(context, Access.LOCATION)
        Access.HEALTH_CONNECT -> Health.status(context) != HealthConnectClient.SDK_UNAVAILABLE
        Access.USAGE, Access.NOTIFICATIONS, Access.EXACT_ALARM -> true
    }

    /**
     * Runtime permissions to request for [access]; empty when it is granted on a system screen instead.
     * HEALTH_CONNECT needs PermissionController.createRequestPermissionResultContract(). Ask for BACKGROUND_LOCATION alone, after LOCATION.
     */
    fun permissions(access: Access): Array<String> = when (access) {
        Access.STEPS -> if (Build.VERSION.SDK_INT >= 29) arrayOf(Manifest.permission.ACTIVITY_RECOGNITION) else emptyArray()
        Access.LOCATION -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        Access.BACKGROUND_LOCATION -> if (Build.VERSION.SDK_INT >= 29) arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION) else emptyArray()
        Access.HEALTH_CONNECT -> HEALTH_PERMISSIONS.toTypedArray()
        Access.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()
        Access.USAGE, Access.EXACT_ALARM -> emptyArray()
    }

    /** The system screen that grants [access]; null when [permissions] is enough. */
    fun settingsIntent(context: Context, access: Access): Intent? = when (access) {
        Access.USAGE -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, own(context)).orElse(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        Access.EXACT_ALARM -> if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, own(context)) else null
        Access.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) null
            else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        // Health Connect itself is missing or too old: its store page.
        Access.HEALTH_CONNECT -> if (Health.status(context) != HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) null
            else Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$HEALTH_APP&url=healthconnect%3A%2F%2Fonboarding"))
                .orElse(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$HEALTH_APP")))
        Access.STEPS, Access.LOCATION, Access.BACKGROUND_LOCATION -> null
    }

    /** Whether the user sees the app now. */
    internal fun visible(): Boolean =
        RunningAppProcessInfo().also(ActivityManager::getMyMemoryState).importance == RunningAppProcessInfo.IMPORTANCE_FOREGROUND

    private fun own(context: Context) = Uri.fromParts("package", context.packageName, null)
    private fun Intent.orElse(context: Context, other: Intent) = if (resolveActivity(context.packageManager) != null) this else other
    private fun granted(context: Context, permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun hasUsage(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return if (mode == AppOpsManager.MODE_DEFAULT) granted(context, Manifest.permission.PACKAGE_USAGE_STATS) else mode == AppOpsManager.MODE_ALLOWED
    }

    private const val PHONE = "phone"
    private const val MEASURED_NIGHTS = "measured_nights"
    private const val HEALTH_APP = "com.google.android.apps.healthdata"
}

/** What trackers remember between runs: baselines, not the user's data. */
internal fun trackPrefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("track", Context.MODE_PRIVATE)

/** The background sync. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Trackers.start(applicationContext)
        Trackers.sync(applicationContext)
        return Result.success()
    }
}
