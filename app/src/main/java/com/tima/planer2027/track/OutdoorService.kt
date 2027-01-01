package com.tima.planer2027.track

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.drawable.Icon
import android.location.GnssStatus
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.ServiceCompat
import androidx.core.content.edit
import androidx.core.location.LocationListenerCompat
import com.tima.planer2027.MainActivity
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.planer
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.pixel.Sprites
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/**
 * Every 5 minutes looks at how strong the GPS satellites are, and counts the time outdoors. Locations are used only for
 * their accuracy and speed, in memory: they are never stored, logged or sent.
 */
class OutdoorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val main = Handler(Looper.getMainLooper())
    private val alarms by lazy { getSystemService(AlarmManager::class.java) }
    private val locations by lazy { getSystemService(LocationManager::class.java) }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val wakeLock by lazy { power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "planer:outdoors").apply { setReferenceCounted(false) } }
    private val onAlarm = AlarmManager.OnAlarmListener { sampleNow() }

    private var inForeground = false
    private var shownText = ""
    private var outdoors: Boolean? = null
    private var sampledAt = 0L
    private var steps: Long? = null
    private var still = 0
    private var sampling: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!wanted(this)) {
            // Once started as a foreground service it must show up, even only to stop.
            if (!inForeground && Build.VERSION.SDK_INT < 31) runCatching { startForeground(NOTIFICATION, notification("Starting to measure")) }
            stopSelf()
            return START_NOT_STICKY
        }
        // Again when the app is in front: that renews the right to use location.
        if (!inForeground || Trackers.visible()) {
            try {
                shownText = shownText.ifEmpty { "Starting to measure" }
                ServiceCompat.startForeground(this, NOTIFICATION, notification(shownText), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } catch (e: RuntimeException) {
                // ForegroundServiceStartNotAllowedException or SecurityException: Trackers.start tries again when the app is opened.
                Log.w("Trackers", "outdoors: $e")
                if (!inForeground) { stopSelf(); return START_NOT_STICKY }
            }
            if (!inForeground) { inForeground = true; running = true; sampleNow() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        alarms.cancel(onAlarm)
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    private fun sampleNow() {
        wakeLock.acquire(MINUTE_MS)
        // A listener alarm needs no exact alarm permission and wakes the phone, unlike delay().
        alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + SAMPLE_EVERY_MS, "planer:outdoors", onAlarm, main)
        // The last look may still hang in a location service that does not answer.
        if (sampling?.isActive == true) return
        sampling = scope.launch {
            try {
                if (wanted(this@OutdoorService)) sample() else stopSelf()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                stopSelf()
            } catch (e: Exception) {
                Log.w("Trackers", "outdoors: $e")
            } finally {
                if (wakeLock.isHeld) wakeLock.release()
            }
        }
    }

    private suspend fun sample() {
        val count = Steps.read(this)
        val walked = steps?.let { before -> count?.minus(before) }
        steps = count
        val screenOn = power.isInteractive
        still = if (screenOn || (walked ?: 0) != 0L) 0 else still + 1

        val after = when (skipSample(outdoors, screenOn, walked, still)) {
            Skip.STILL_INDOORS, Skip.LYING_STILL -> false
            null -> look()?.let { isOutdoors(it, outdoors == true) }
        }
        val elapsed = SystemClock.elapsedRealtime(); val now = System.currentTimeMillis()
        val span = outdoorSpan(outdoors, after, elapsed - sampledAt, now)
        outdoors = after; sampledAt = elapsed

        val zone = ZoneId.systemDefault()
        // From the first look of the day on, "0 minutes" is a fact.
        if (after != null) count(this, dayOf(now, zone), 0)
        if (span != null) splitByDay(span, zone).forEach { (day, ms) -> count(this, day, ms) }
        show(after, dayOf(now, zone))
    }

    /** What the receiver sees now; null if it is switched off or stays silent. */
    @SuppressLint("MissingPermission") // Checked by wanted(); if revoked meanwhile, sampleNow catches it.
    private suspend fun look(): SkyView? = withContext(receiver) {
        if (LocationManager.GPS_PROVIDER !in locations.allProviders || !locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) return@withContext null
        var signal: Float? = null; var used = 0; var fix: Location? = null
        val sky = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                val all = 0 until status.satelliteCount
                signal = signalOf(all.map { status.getCn0DbHz(it) }.filter { it > 0 })
                used = all.count { status.usedInFix(it) }
            }
        }
        val place = LocationListenerCompat { fix = it }
        fun view() = signal?.let { s -> SkyView(s, used, fix?.takeIf { it.hasAccuracy() }?.accuracy, fix?.takeIf { it.hasSpeed() }?.speed) }
        try {
            locations.registerGnssStatusCallback(sky, receiverHandler)
            locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, place, receiverHandler.looper)
            for (second in 1..LOOK_SECONDS) {
                delay(1000)
                val v = view() ?: continue
                // Done early with a good fix, or when there is clearly no sky.
                if (v.accuracy != null && isOutdoors(v, outdoors == true) || second >= 12 && v.signal < 20f) break
            }
            view()
        } finally {
            locations.removeUpdates(place)
            locations.unregisterGnssStatusCallback(sky)
        }
    }

    private suspend fun show(outdoors: Boolean?, today: LocalDate) {
        val minutes = planer.repo.dayNow(today)[Metric.OUTDOOR_MIN] ?: 0
        val text = when (outdoors) {
            null -> if (withContext(receiver) { locations.isProviderEnabled(LocationManager.GPS_PROVIDER) }) "Looking for a GPS signal" else "Location is switched off"
            true -> "Outdoors now. Today: ${minutesText(minutes)}"
            false -> "Indoors now. Today: ${minutesText(minutes)}"
        }
        if (text == shownText) return
        shownText = text
        // Without the notification permission this does nothing, and the service goes on.
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(text))
    }

    private fun notification(text: String): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Time outdoors", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Always there while time outdoors is measured"
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(this, NOTIFICATION, MainActivity.intent(this, Dest.Today), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(Icon.createWithBitmap(Sprites.bitmap(Sprite.TREE, 4, Color.WHITE)))
            .setContentTitle("Time outdoors").setContentText(text).setContentIntent(open)
            .setColor(Pixel.Primary.toArgb()).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED) }
            .build()
    }

    companion object {
        private const val CHANNEL = "outdoors"
        private const val NOTIFICATION = 7101
        private const val SAMPLE_EVERY_MS = 5 * MINUTE_MS
        private const val LOOK_SECONDS = 30

        @Volatile private var running = false

        /** Calls to the location service can hang for seconds: never on the main thread, or the whole app freezes. */
        private val receiverHandler by lazy { Handler(HandlerThread("satellites").apply { start() }.looper) }
        private val receiver by lazy { receiverHandler.asCoroutineDispatcher() }

        private fun wanted(context: Context) = context.planer.settings.settings.value.trackOutdoors && Trackers.has(context, Access.LOCATION)

        /** Starts or stops it to match settings and permissions. */
        fun apply(context: Context) {
            val intent = Intent(context, OutdoorService::class.java)
            val visible = Trackers.visible()
            when {
                !wanted(context) -> context.stopService(intent)
                // From the background, location works only if allowed all the time.
                visible || !running && Trackers.has(context, Access.BACKGROUND_LOCATION) ->
                    // Before Android 12 only this is allowed from the background, and the foreground is never refused. From 12 on
                    // it would crash the app if the system refuses the foreground, and boot and updates allow a plain start.
                    if (Build.VERSION.SDK_INT < 31 && !visible) context.startForegroundService(intent) else context.startService(intent)
            }
        }

        /** Adds [ms] to [day]. The database holds whole minutes, the rest waits here. */
        private suspend fun count(context: Context, day: LocalDate, ms: Long) {
            if (day !in YEAR_START..YEAR_END) return
            val prefs = trackPrefs(context)
            val known = prefs.getLong("outdoor_day", 0) == day.toEpochDay()
            val total = ms + if (known) prefs.getLong("outdoor_rest_ms", 0) else 0
            prefs.edit { putLong("outdoor_day", day.toEpochDay()); putLong("outdoor_rest_ms", total % MINUTE_MS) }
            if (!known || total >= MINUTE_MS) context.planer.repo.addAuto(day, Metric.OUTDOOR_MIN, (total / MINUTE_MS).toInt())
        }
    }
}
