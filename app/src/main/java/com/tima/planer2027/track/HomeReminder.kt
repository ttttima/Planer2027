package com.tima.planer2027.track

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.location.LocationManagerCompat
import com.tima.planer2027.R
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.pixel.Pixel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * At home, asks whether a chosen app is really what the user wants now: when it opens, and every 10 minutes while it stays
 * in front. Runs inside [OutdoorService]. The location is looked up only when a question is due.
 */
object HomeReminder {
    private const val CHANNEL = "home_reminder"
    private const val ID = 7102
    private const val LOOK_EVERY_MS = 15_000L
    /** Not at home, or nobody knows: look again after this. */
    private const val AWAY_MS = 3 * MINUTE_MS

    /** Everything it cannot work without. */
    fun ready(context: Context): Boolean {
        val s = context.planer.settings.settings.value
        return s.homeReminder && s.home != null && Trackers.has(context, Access.USAGE) && Trackers.has(context, Access.LOCATION)
    }

    /** Until cancelled. [receiver]: where calls to the location service may hang without harm. */
    internal suspend fun run(context: Context, receiver: CoroutineDispatcher) {
        val power = context.getSystemService(PowerManager::class.java)
        var front: String? = null
        var readTo = System.currentTimeMillis() - HOUR_MS
        var watching: Watching? = null
        var quietUntil = 0L
        try {
            while (true) {
                // delay() stands still while the phone sleeps, so a dark screen costs nothing.
                if (power.isInteractive && ready(context)) try {
                    val s = context.planer.settings.settings.value
                    val to = System.currentTimeMillis()
                    // Events can arrive a little late; reading some of them twice changes nothing.
                    front = frontApp(front, withContext(Dispatchers.IO) { Usage.query(context, minOf(readTo, to) - 5_000, to) })
                    readTo = to
                    val app = front?.takeIf { it in s.homeApps }
                    val now = SystemClock.elapsedRealtime()
                    if (app == null) cancel(context)
                    else {
                        val w = watch(watching, app, now)
                        watching = w
                        if (w.due(now) && now >= quietUntil) {
                            if (isHome(context, s.home, receiver)) { ask(context, w); watching = w.copy(askedAt = now) }
                            else quietUntil = now + AWAY_MS
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("Trackers", "home reminder: ${e.javaClass.simpleName}")
                }
                delay(LOOK_EVERY_MS)
            }
        } finally {
            cancel(context)
        }
    }

    private suspend fun isHome(context: Context, home: Home?, receiver: CoroutineDispatcher): Boolean {
        val here = withContext(receiver) { locate(context, goodEnough = 100f) } ?: return false
        val metres = FloatArray(1)
        Location.distanceBetween((home ?: return false).lat, home.lon, here.latitude, here.longitude, metres)
        return atHome(metres[0], here.accuracy)
    }

    /** Where the phone is now, or null if it cannot tell to within 200 m. Stops at the first fix that is [goodEnough] in metres. */
    @SuppressLint("MissingPermission") // Callers check it; a permission taken away meanwhile ends in an exception they catch.
    suspend fun locate(context: Context, goodEnough: Float, satellites: Boolean = true): Location? {
        val manager = context.getSystemService(LocationManager::class.java)
        var best: Location? = null
        // Wi-Fi and cells work indoors, where the satellites often do not.
        val providers = listOfNotNull(if (Build.VERSION.SDK_INT >= 31) LocationManager.FUSED_PROVIDER else null, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER.takeIf { satellites })
        for (provider in providers) {
            if (provider !in manager.allProviders || !manager.isProviderEnabled(provider)) continue
            val fix = withTimeoutOrNull(12_000) {
                suspendCancellableCoroutine<Location?> { c ->
                    val stop = CancellationSignal()
                    c.invokeOnCancellation { stop.cancel() }
                    LocationManagerCompat.getCurrentLocation(manager, provider, stop, Runnable::run) { if (c.isActive) c.resume(it) }
                }
            } ?: continue
            if (fix.hasAccuracy() && fix.accuracy < (best?.accuracy ?: 200f)) best = fix
            if ((best?.accuracy ?: 999f) <= goodEnough) break
        }
        return best
    }

    private fun ask(context: Context, w: Watching) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Home reminder", "Przypomnienie w domu"), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = tr("Asks whether you really want to keep watching", "Pyta, czy na pewno chcesz oglądać dalej"); setShowBadge(false) },
        )
        val name = Usage.label(context, w.app)
        val minutes = (w.watched / MINUTE_MS).toInt()
        val first = w.askedAt == null
        val leave = PendingIntent.getActivity(
            context, ID, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stay = PendingIntent.getBroadcast(context, ID, Intent(context, KeepWatchingReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // A new question, so it has to pop up again.
        cancel(context)
        manager.notify(
            ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_tree).setColor(Pixel.Primary.toArgb())
                .setContentTitle(if (first) tr("Do you really want $name now?", "Na pewno chcesz teraz $name?") else tr("Still want to watch $name?", "Dalej chcesz oglądać $name?"))
                .setContentText(if (first) tr("You are at home. I will ask again in 10 minutes.", "Jesteś w domu. Zapytam znowu za 10 minut.")
                    else minutesText(minutes).let { tr("$it so far. Is it still what you want?", "Już $it. Nadal tego chcesz?") })
                .addAction(0, tr("Close it", "Zamknij"), leave).addAction(0, tr("Keep watching", "Oglądaj dalej"), stay)
                .setCategory(Notification.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH)
                .setTimeoutAfter(ASK_EVERY_MS).build(),
        )
    }

    internal fun cancel(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ID)
}

/** "Keep watching": only takes the question away, the next one comes in its time. */
class KeepWatchingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = HomeReminder.cancel(context)
}
