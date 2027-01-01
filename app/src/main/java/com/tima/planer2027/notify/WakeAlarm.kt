package com.tima.planer2027.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.edit
import com.tima.planer2027.MainActivity
import com.tima.planer2027.R
import com.tima.planer2027.tr
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.pixel.Pixel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One alarm, a night of sleep (the sleep goal) after the button was pressed. It rings once and is then forgotten, like when it is switched off. */
object WakeAlarm {
    private const val DAY_MS = 24 * 60 * 60_000L
    /** After a restart of the phone it still rings if it is no later than this. */
    private const val LATE_MS = 30 * 60_000L

    private val next = MutableStateFlow<Long?>(null)
    /** When it rings, in epoch milliseconds; null: no alarm. */
    val at: StateFlow<Long?> = next
    internal val sounding = MutableStateFlow(false)
    val ringing: StateFlow<Boolean> = sounding
    /** How long the alarm that is set, or rang last, was planned for. */
    @Volatile internal var minutes = 0
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("wake_alarm", Context.MODE_PRIVATE)

    /** False if the system refused. */
    fun set(context: Context, minutes: Int): Boolean {
        this.minutes = minutes
        return plan(context.applicationContext, System.currentTimeMillis() + minutes * 60_000L)
    }

    fun clear(context: Context) {
        val app = context.applicationContext
        app.getSystemService(AlarmManager::class.java).cancel(intent(app))
        prefs(app).edit(commit = true) { clear() }
        next.value = null
    }

    fun stop(context: Context) { context.stopService(Intent(context, AlarmService::class.java)) }

    /** The system forgets alarms when it restarts or the app is stopped. [clockChanged]: the length of the night stays the same. */
    @Synchronized
    fun restore(context: Context, clockChanged: Boolean = false) {
        val app = context.applicationContext
        val p = prefs(app)
        val saved = p.getLong("at", 0).takeIf { it > 0 } ?: return
        minutes = p.getInt("minutes", 0)
        val now = System.currentTimeMillis()
        val left = p.getLong("elapsed", 0) - SystemClock.elapsedRealtime()
        val due = if (clockChanged && left in 0..DAY_MS) now + left else saved
        // Just due: this process may have been started by the alarm itself, which then takes this one back.
        if (now - due > LATE_MS) clear(app) else plan(app, maxOf(due, now + 5_000))
    }

    private fun plan(app: Context, time: Long): Boolean {
        val show = PendingIntent.getActivity(app, 81, MainActivity.intent(app, Dest.Today), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val ok = runCatching { app.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(time, show), intent(app)) }
            .onFailure { Log.w("Planer", "Alarm not set", it) }.isSuccess
        if (!ok) { clear(app); return false }
        prefs(app).edit(commit = true) { putLong("at", time); putInt("minutes", minutes); putLong("elapsed", SystemClock.elapsedRealtime() + time - System.currentTimeMillis()) }
        next.value = time
        return true
    }

    private fun intent(app: Context) = PendingIntent.getBroadcast(
        app, 80, Intent(app, AlarmReceiver::class.java).setAction(AlarmReceiver.RING), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

internal fun alarmOver() = if (WakeAlarm.minutes > 0) minutesText(WakeAlarm.minutes).let { tr("Your $it of sleep are over", "Koniec snu: $it") } else tr("Time to get up", "Pora wstawać")

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RING) return WakeAlarm.stop(context)
        // Switched off in the last moment.
        if (WakeAlarm.at.value == null) return
        // Keeps the phone awake until the sound plays.
        context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "planer:alarm").acquire(10_000)
        WakeAlarm.clear(context)
        runCatching { context.startForegroundService(Intent(context, AlarmService::class.java)) }.onFailure { Log.e("Planer", "Alarm could not ring", it) }
    }

    internal companion object {
        const val RING = "com.tima.planer2027.RING"
        const val STOP = "com.tima.planer2027.STOP_ALARM"
    }
}

/** Rings until somebody stops it, or for [MAX_MS]. */
class AlarmService : Service() {
    private var player: MediaPlayer? = null
    private val vibrator by lazy { getSystemService(Vibrator::class.java) }
    private val timeout = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(this, ID, notification(), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0)
        if (WakeAlarm.sounding.value) return START_NOT_STICKY
        WakeAlarm.sounding.value = true
        timeout.postDelayed({ stopSelf() }, MAX_MS)
        val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        @Suppress("DEPRECATION") // The newer call needs Android 13.
        runCatching { vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 500), 0), sound) }
        // The chosen alarm sound can be missing, for example on a removed card.
        player = listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION).firstNotNullOfOrNull { type ->
            val p = MediaPlayer()
            runCatching {
                p.setAudioAttributes(sound)
                p.setDataSource(this, requireNotNull(RingtoneManager.getDefaultUri(type)))
                p.isLooping = true
                p.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
                p.prepare()
                p.start()
                p
            }.onFailure { Log.w("Planer", "Alarm sound $type", it); p.release() }.getOrNull()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        timeout.removeCallbacksAndMessages(null)
        runCatching { vibrator.cancel() }
        player?.release()
        WakeAlarm.sounding.value = false
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Alarm", "Budzik"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("The ringing alarm", "Dzwoniący budzik")
                // The service makes the sound.
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val screen = PendingIntent.getActivity(this, 82, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
        val stop = PendingIntent.getBroadcast(this, 83, Intent(this, AlarmReceiver::class.java).setAction(AlarmReceiver.STOP), flags)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tree).setColor(Pixel.Primary.toArgb())
            .setContentTitle(tr("Alarm", "Budzik")).setContentText(alarmOver())
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true).setContentIntent(screen).setFullScreenIntent(screen, true).addAction(0, tr("Stop", "Zatrzymaj"), stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private companion object {
        const val CHANNEL = "alarm"
        const val ID = 7103
        const val MAX_MS = 10 * 60_000L
    }
}
