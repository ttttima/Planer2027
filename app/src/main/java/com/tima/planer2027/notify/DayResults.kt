package com.tima.planer2027.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.edit
import com.tima.planer2027.MainActivity
import com.tima.planer2027.R
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.planer
import com.tima.planer2027.tr
import com.tima.planer2027.track.Trackers
import com.tima.planer2027.track.Trail
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.pixel.Sprites
import com.tima.planer2027.widget.PlannerWidget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime

/** The results notification, every day at the time in settings (23:00 local time). */
object DayResults {
    private const val CHANNEL = "day_results"
    private const val ID = 2300
    private const val DAY_MS = 24 * 60 * 60_000L
    /** Longer than the receiver works, so a retry never overlaps it. */
    private const val RETRY_MS = 60_000L
    private val running = Mutex()

    /** Plans the next one, or cancels it if switched off. Safe to call often. */
    fun schedule(context: Context) {
        runCatching { plan(context.applicationContext) }.onFailure { Log.w("Planer", "Results not scheduled", it) }
    }

    @Synchronized
    private fun plan(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val s = context.planer.settings.settings.value
        val now = ZonedDateTime.now()
        val late = planned(context)?.takeIf { isOverdue(it, now) }
        val next = if (s.resultsEnabled) late ?: nextResults(now, resultsTime(s)) else null
        val main = alarmIntent(context, 1)
        val spare = alarmIntent(context, 2)
        alarms.cancel(spare)
        if (next == null) {
            alarms.cancel(main)
            remember(context, null)
            return
        }
        remember(context, next)
        val at = if (late != null) System.currentTimeMillis() + RETRY_MS else next.at.atZone(now.zone).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            // The permission can be taken away between the check and the call.
            if (runCatching { alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, main) }.isSuccess) return
        }
        // The first gets through Doze but may be an hour late, the second is at most 10 minutes late but waits for
        // Doze to end. Whichever comes first does the work.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, main)
        alarms.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000L, spare)
    }

    private fun alarmIntent(context: Context, code: Int) = PendingIntent.getBroadcast(
        context, code, Intent(context, DayResultsReceiver::class.java).setAction(DayResultsReceiver.ALARM),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun prefs(context: Context) = context.getSharedPreferences("day_results", Context.MODE_PRIVATE)
    private fun planned(context: Context): Planned? = runCatching {
        val p = prefs(context)
        Planned(LocalDate.parse(p.getString("day", null)!!), LocalDateTime.parse(p.getString("at", null)!!))
    }.getOrNull()
    private fun remember(context: Context, p: Planned?) = prefs(context).edit {
        if (p == null) clear() else { putString("day", p.day.toString()); putString("at", p.at.toString()) }
    }
    @Synchronized
    private fun done(context: Context, p: Planned) { if (planned(context) == p) remember(context, null) }

    /** An alarm went off. */
    internal suspend fun onAlarm(context: Context) = running.withLock {
        // The plan is kept until the results are out: if the process dies now, this arms a retry.
        schedule(context)
        val p = planned(context)?.takeIf { isOverdue(it, ZonedDateTime.now()) } ?: return@withLock
        try {
            syncFor(context, 20_000)
            // Its numbers go into the results, the places themselves are deleted.
            runCatching { Trail.finish(context, p.day) }.onFailure { Log.w("Planer", "Trail not finished: ${it.javaClass.simpleName}") }
            post(context, p.day, alert = true)
        } finally {
            done(context, p)
            schedule(context)
        }
    }

    /** Shows it now, for the test button in settings. */
    suspend fun showNow(context: Context) {
        syncFor(context, 5_000)
        post(context, LocalDate.now().coerceIn(YEAR_START, YEAR_END), alert = true)
    }

    internal suspend fun reply(context: Context, date: LocalDate, text: String) = running.withLock {
        val repo = context.planer.repo
        if (text.isNotBlank()) repo.setLearned(date, appendLearned(repo.dayNow(date).learned, text))
        post(context, date, saved = text.isNotBlank())
    }

    /** The system shows a spinner on a reply until the notification is posted again. */
    internal fun replyFailed(context: Context, date: LocalDate, text: String) {
        val n = builder(context, date).setContentTitle(tr("Not saved, please try again", "Nie zapisano, spróbuj ponownie")).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).addAction(replyAction(context, date, tr("Try again", "Ponów"))).build()
        context.getSystemService(NotificationManager::class.java).notify(date.toString(), ID, n)
    }

    internal suspend fun post(context: Context, date: LocalDate, alert: Boolean = false, saved: Boolean = false) {
        val app = context.planer
        val s = app.settings.settings.value
        val day = app.repo.dayNow(date)
        val score = app.repo.scoreNow(date)
        val text = resultsText(day, score, s, saved, runCatching { Trail.stats(context, date) }.getOrNull())
        val learned = day.learned.isNotBlank()
        val b = builder(context, date)
            .setContentTitle(text.title).setContentText(text.line)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.full))
            .setLargeIcon(picture(Sprite.TREE))
            .addAction(replyAction(context, date, if (learned) tr("Add more", "Dodaj więcej") else tr("What did you learn?", "Co nowego wiesz?")))
        fun wanted(p: ScorePart) = (s.weights[p] ?: p.defaultWeight) > 0
        if (waterMissing(day, s) && wanted(ScorePart.WATER)) {
            b.addAction(0, tr("+${s.cupMl} ml water", "+${s.cupMl} ml wody"), actionIntent(context, DayResultsReceiver.WATER, date, 2))
        }
        if (workoutMissing(day, s) && wanted(ScorePart.WORKOUT)) {
            b.addAction(0, tr("Workout done", "Trening zrobiony"), actionIntent(context, DayResultsReceiver.WORKOUT, date, 3))
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (alert) manager.cancel(date.toString(), ID)
        manager.notify(date.toString(), ID, b.build())
    }

    private fun builder(context: Context, date: LocalDate): NotificationCompat.Builder {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Day results", "Wyniki dnia"), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = tr("Your score every evening, and what you learned", "Twój wynik co wieczór i to, co nowego wiesz") },
        )
        val open = PendingIntent.getActivity(
            context, requestCode(date, 0), MainActivity.intent(context, Dest.Results(date)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tree).setColor(Pixel.Primary.toArgb())
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_REMINDER).setTimeoutAfter(DAY_MS)
    }

    private fun replyAction(context: Context, date: LocalDate, label: String): NotificationCompat.Action {
        val input = RemoteInput.Builder(DayResultsReceiver.TEXT).setLabel(tr("What did you learn today?", "Co nowego dziś wiesz?")).build()
        // The system writes the typed text into this intent, so it has to be mutable.
        val intent = actionIntent(context, DayResultsReceiver.REPLY, date, 1, if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        return NotificationCompat.Action.Builder(0, label, intent).addRemoteInput(input).setAllowGeneratedReplies(false).build()
    }

    private fun actionIntent(context: Context, action: String, date: LocalDate, kind: Int, flag: Int = PendingIntent.FLAG_IMMUTABLE) =
        PendingIntent.getBroadcast(
            context, requestCode(date, kind),
            Intent(context, DayResultsReceiver::class.java).setAction(action).putExtra(DayResultsReceiver.DATE, date.toString()),
            PendingIntent.FLAG_UPDATE_CURRENT or flag,
        )

    /** On a dark tile, because the light outlines of the sprites would be lost on a light notification. */
    private fun picture(sprite: Sprite): Bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).apply {
        val canvas = Canvas(this)
        canvas.drawRoundRect(0f, 0f, 192f, 192f, 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Pixel.Card.toArgb() })
        canvas.drawBitmap(Sprites.bitmap(sprite, 8).apply { density = Bitmap.DENSITY_NONE }, 32f, 32f, null)
    }
}

/**
 * The alarm, the reply typed into the notification, and the buttons of the notification and the widget.
 * The widget's own receiver is exported, so other apps could press buttons there.
 */
class DayResultsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val action = intent.action
        // The widget sends no date: a tap just after midnight is for the new day even if it was not redrawn yet.
        val fromNotification = intent.getStringExtra(DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val date = fromNotification ?: LocalDate.now()
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(TEXT)?.toString().orEmpty()
        finishLater(app, 45_000) {
            try {
                when (action) {
                    ALARM -> DayResults.onAlarm(app)
                    REPLY -> try { DayResults.reply(app, date, text) } catch (e: Exception) {
                        Log.w("Planer", "Reply not saved", e)
                        DayResults.replyFailed(app, date, text)
                    }
                    WATER, WORKOUT -> if (date in YEAR_START..YEAR_END) {
                        val s = app.planer.settings.settings.value
                        if (action == WATER) app.planer.repo.addManual(date, Metric.WATER_ML, s.cupMl)
                        else if (workoutMissing(app.planer.repo.dayNow(date), s)) app.planer.repo.setManual(date, Metric.WORKOUT_MIN, workoutGoal(s))
                        if (fromNotification != null) DayResults.post(app, date)
                    }
                }
            } finally {
                // The process may be frozen right after this, before PlanerApp gets to redraw it.
                PlannerWidget.refresh(app)
            }
        }
    }

    internal companion object {
        const val ALARM = "com.tima.planer2027.RESULTS"
        const val REPLY = "com.tima.planer2027.REPLY"
        const val WATER = "com.tima.planer2027.WATER"
        const val WORKOUT = "com.tima.planer2027.WORKOUT"
        /** Only redraws the widget. */
        const val ROLLOVER = "com.tima.planer2027.ROLLOVER"
        const val DATE = "date"
        const val TEXT = "learned"
    }
}

/** Reboot, app update, and clock or time zone changes: alarms and trackers must be set up again. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        DayResults.schedule(app)
        WakeAlarm.restore(app, clockChanged = intent.action == Intent.ACTION_TIME_CHANGED)
        runCatching { Trackers.start(app) }
        finishLater(app, 9_000) {
            PlannerWidget.refresh(app)
            if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                // Right after an update the launcher may not know the new app yet and shows an error instead of the widget.
                delay(6_000)
                PlannerWidget.refresh(app)
            }
        }
    }
}

/** Runs [work] and tells the system when it is done, or after [limitMs]: blocking calls inside cannot be cancelled. */
internal fun BroadcastReceiver.finishLater(context: Context, limitMs: Long, work: suspend () -> Unit) {
    // null when called a second time for one broadcast.
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    val scope = context.planer.scope
    val job = scope.launch { try { work() } catch (e: Exception) { Log.w("Planer", "Broadcast failed", e) } }
    scope.launch { try { withTimeoutOrNull(limitMs) { job.join() } } finally { pending?.finish() } }
}

/** Syncs the trackers but waits no longer than [limitMs]; a slow one finishes in the background. */
internal suspend fun syncFor(context: Context, limitMs: Long) {
    val job = context.planer.scope.launch { runCatching { Trackers.sync(context) } }
    withTimeoutOrNull(limitMs) { job.join() }
}
