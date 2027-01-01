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
import com.tima.planer2027.R
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.pixel.Pixel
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
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId

/**
 * Carries the two things that need location in the background: time outdoors, and [HomeReminder].
 *
 * For time outdoors it looks every 5 minutes at the GPS satellites, the speed and the steps, and counts the time outdoors. Locations are used only
 * for their accuracy, speed and the distance to the one before. They are never logged or sent, and stored only in [Trail]
 * if the user wants that, until the results of the day.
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
    private var place: Place? = null
    private var lastFix: Location? = null
    private var sampledAt = 0L
    private var steps: Long? = null
    private var still = 0
    private var sampling: Job? = null
    private var measuring = false
    private var reminding: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!wanted(this)) {
            // Once started as a foreground service it must show up, even only to stop.
            if (!inForeground && Build.VERSION.SDK_INT < 31) runCatching { startForeground(NOTIFICATION, notification(tr("Starting to measure", "Zaczynam mierzyć"))) }
            stopSelf()
            return START_NOT_STICKY
        }
        // Again when the app is in front: that renews the right to use location.
        if (!inForeground || Trackers.visible()) {
            try {
                shownText = shownText.ifEmpty { tr("Starting to measure", "Zaczynam mierzyć") }
                ServiceCompat.startForeground(this, NOTIFICATION, notification(shownText), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } catch (e: RuntimeException) {
                // ForegroundServiceStartNotAllowedException or SecurityException: Trackers.start tries again when the app is opened.
                Log.w("Trackers", "outdoors: $e")
                if (!inForeground) { stopSelf(); return START_NOT_STICKY }
            }
            inForeground = true; running = true
        }
        work()
        return START_STICKY
    }

    /** Starts and stops the two jobs to match the settings. */
    private fun work() {
        val measure = measures(this)
        if (measure && !measuring) { measuring = true; sampleNow() }
        if (!measure && measuring) { measuring = false; alarms.cancel(onAlarm); place = null; lastFix = null }
        if (!measure) say(tr("Home reminder is on", "Przypomnienie w domu jest włączone"))
        val remind = HomeReminder.ready(this)
        if (remind && reminding?.isActive != true) reminding = scope.launch { HomeReminder.run(this@OutdoorService, places) }
        if (!remind) { reminding?.cancel(); reminding = null }
    }

    override fun onDestroy() {
        running = false
        alarms.cancel(onAlarm)
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    private fun sampleNow() {
        wakeLock.acquire(2 * MINUTE_MS)
        schedule(SAMPLE_EVERY_MS)
        // The last look may still hang in a location service that does not answer.
        if (sampling?.isActive == true) return
        sampling = scope.launch {
            try {
                if (measures(this@OutdoorService)) sample() else if (!wanted(this@OutdoorService)) stopSelf() else work()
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

    /** Replaces the alarm before. A listener alarm needs no exact alarm permission and wakes the phone, unlike delay(). */
    private fun schedule(wait: Long) =
        alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + wait, "planer:outdoors", onAlarm, main)

    private suspend fun sample() {
        val count = Steps.read(this)
        val walked = steps?.let { before -> count?.minus(before) }
        steps = count
        val screenOn = power.isInteractive
        still = if (screenOn || (walked ?: 0) != 0L) 0 else still + 1

        val before = place; val gap = SystemClock.elapsedRealtime() - sampledAt
        var rode = false; var seen: Location? = null
        val trail = planer.settings.settings.value.trackTrail
        val after = when (skipSample(before, screenOn, walked, still).takeUnless { trail && before == Place.RIDING }) {
            Skip.UNCHANGED -> before.also { lastFix = null }
            Skip.LYING_STILL -> Place.INDOORS.also { lastFix = null }
            null -> {
                // null as well when the thread still hangs in the look before.
                val look = withTimeoutOrNull((LOOK_SECONDS + 10) * 1000L) { look(before) }
                seen = look?.fix
                val from = lastFix; val to = look?.fix?.takeIf { it.hasAccuracy() && it.accuracy <= 50f }
                lastFix = to
                if (from != null && to != null) {
                    val between = (to.elapsedRealtimeNanos - from.elapsedRealtimeNanos) / 1_000_000
                    rode = isRide(travelSpeed(from.distanceTo(to), from.accuracy + to.accuracy, between), walked, between)
                }
                look?.let { placeOf(it.view, before, walked, rode, gap) }
            }
        }
        val elapsed = SystemClock.elapsedRealtime(); val now = System.currentTimeMillis()
        val span = outdoorSpan(before?.outdoors, after?.outdoors, rode, elapsed - sampledAt, now)
        place = after; sampledAt = elapsed
        // Just gone out or come in: look again soon, so that short walks are measured well too.
        if (before != null && after != null && before.outdoors != after.outdoors) schedule(SOON_MS)

        val zone = ZoneId.systemDefault()
        // From the first look of the day on, "0 minutes" is a fact.
        if (after != null) count(this, dayOf(now, zone), 0)
        if (span != null) splitByDay(span, zone).forEach { (day, ms) -> count(this, day, ms) }
        show(after, dayOf(now, zone))
        if (trail) remember(seen, moved = screenOn || walked != 0L)
    }

    /** One point for the trail: the satellites' [fix], the last point again if nothing moved, or what Wi-Fi and cells say. */
    private suspend fun remember(fix: Location?, moved: Boolean) {
        val last = withContext(Dispatchers.IO) { Trail.last(this@OutdoorService) }
        val now = System.currentTimeMillis()
        val point = when {
            fix != null && fix.hasAccuracy() && fix.accuracy <= 100f -> TrailPoint(now, fix.latitude, fix.longitude, fix.accuracy)
            // In a bus without steps nothing seems to move either, so look anyway every third time.
            !moved && last != null && still % 3 != 0 && now - last.time < 30 * MINUTE_MS -> last.copy(time = now)
            else -> withContext(places) { HomeReminder.locate(this@OutdoorService, goodEnough = 200f, satellites = false) }
                ?.let { TrailPoint(now, it.latitude, it.longitude, it.accuracy) }
        } ?: return
        // Switched off during the look.
        if (planer.settings.settings.value.trackTrail) withContext(Dispatchers.IO) { Trail.add(this@OutdoorService, point) }
    }

    /** What the receiver sees now; null if it is switched off or stays silent. */
    @SuppressLint("MissingPermission") // Checked by wanted(); if revoked meanwhile, sampleNow catches it.
    private suspend fun look(before: Place?): Look? = withContext(receiver) {
        if (LocationManager.GPS_PROVIDER !in locations.allProviders || !locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) return@withContext null
        var signal: Float? = null; var used = 0; var fix: Location? = null; val speeds = ArrayList<Float>()
        val sky = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                val all = 0 until status.satelliteCount
                signal = signalOf(all.map { status.getCn0DbHz(it) }.filter { it > 0 })
                used = all.count { status.usedInFix(it) }
            }
        }
        val place = LocationListenerCompat {
            fix = it
            // A speed that may be wrong by more than a walk says nothing.
            if (it.hasSpeed() && !(it.hasSpeedAccuracy() && it.speedAccuracyMetersPerSecond > 1.5f)) speeds += it.speed
        }
        fun view() = signal?.let { s -> SkyView(s, used, fix?.takeIf { it.hasAccuracy() }?.accuracy, median(speeds)) }
        try {
            locations.registerGnssStatusCallback(sky, receiverHandler)
            locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, place, receiverHandler.looper)
            for (second in 1..LOOK_SECONDS) {
                delay(1000)
                val v = view() ?: continue
                // Done early with a good fix and a speed to trust, or when there is clearly no sky.
                if (speeds.size >= 5 && v.accuracy != null && openSky(v, before?.outdoors == true) || second >= 12 && v.signal < 20f) break
            }
            view()?.let { Look(it, fix) }
        } finally {
            // Stopping can hang in the location service for good, so the result does not wait for it.
            // One after the other: stopping both at once can lock up Android's location service, and then the whole phone.
            receiverHandler.post { runCatching { locations.unregisterGnssStatusCallback(sky) } }
            receiverHandler.postDelayed({ runCatching { locations.removeUpdates(place) } }, 500)
        }
    }

    private class Look(val view: SkyView, val fix: Location?)

    private suspend fun show(place: Place?, today: LocalDate) {
        val minutes = planer.repo.dayNow(today)[Metric.OUTDOOR_MIN] ?: 0
        val text = when (place) {
            null -> if (withContext(places) { locations.isProviderEnabled(LocationManager.GPS_PROVIDER) }) tr("Looking for a GPS signal", "Szukam sygnału GPS")
                else tr("Location is switched off", "Lokalizacja jest wyłączona")
            Place.WALKING -> tr("Walking outside. Today: ", "Spacer na dworze. Dziś: ") + minutesText(minutes)
            Place.OUTDOORS -> tr("Outdoors now. Today: ", "Teraz na dworze. Dziś: ") + minutesText(minutes)
            Place.RIDING -> tr("Riding, not counted. Today: ", "Jazda, nie liczy się. Dziś: ") + minutesText(minutes)
            Place.INDOORS -> tr("Indoors now. Today: ", "Teraz w budynku. Dziś: ") + minutesText(minutes)
        }
        // Switched off during the look.
        if (measures(this)) say(text)
    }

    private fun say(text: String) {
        if (text == shownText) return
        shownText = text
        // Without the notification permission this does nothing, and the service goes on.
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(text))
    }

    private fun notification(text: String): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Time outdoors", "Czas na dworze"), NotificationManager.IMPORTANCE_LOW).apply {
                description = tr("Always there while time outdoors is measured", "Widoczne zawsze, gdy mierzony jest czas na dworze")
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(this, NOTIFICATION, MainActivity.intent(this, Dest.Today), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tree)
            .setContentTitle(if (measures(this)) tr("Time outdoors", "Czas na dworze") else "Planer 2027").setContentText(text).setContentIntent(open)
            .setColor(Pixel.Primary.toArgb()).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED) }
            .build()
    }

    companion object {
        private const val CHANNEL = "outdoors"
        private const val NOTIFICATION = 7101
        private const val SAMPLE_EVERY_MS = 5 * MINUTE_MS
        private const val SOON_MS = 2 * MINUTE_MS
        private const val LOOK_SECONDS = 30

        @Volatile private var running = false

        /** Calls to the location service can hang for seconds: never on the main thread, or the whole app freezes. */
        private val receiverHandler by lazy { Handler(HandlerThread("satellites").apply { start() }.looper) }
        private val receiver by lazy { receiverHandler.asCoroutineDispatcher() }
        /** Everything about location but the satellites, so that it goes on when they hang. */
        private val places by lazy { Handler(HandlerThread("places").apply { start() }.looper).asCoroutineDispatcher() }

        private fun wanted(context: Context) = measures(context) || HomeReminder.ready(context)
        private fun measures(context: Context) = context.planer.settings.settings.value.trackOutdoors && Trackers.has(context, Access.LOCATION)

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
