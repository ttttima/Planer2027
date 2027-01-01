package com.tima.planer2027.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.toArgb
import com.tima.planer2027.MainActivity
import com.tima.planer2027.R
import com.tima.planer2027.notify.DayResultsReceiver
import com.tima.planer2027.notify.finishLater
import com.tima.planer2027.notify.openResultsDay
import com.tima.planer2027.notify.resultsTime
import com.tima.planer2027.notify.syncFor
import com.tima.planer2027.notify.workoutMissing
import com.tima.planer2027.planer
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.pixel.Sprites
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

/** The home screen brief: today's score and numbers. */
class PlannerWidget : AppWidgetProvider() {
    /** Placed, or the half-hourly update: a good moment to look at the trackers too. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext
        finishLater(app, 8_000) { refresh(app); syncFor(app, 5_000); refresh(app) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        val app = context.applicationContext
        finishLater(app, 8_000) { refresh(app) }
    }

    override fun onDisabled(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(rollover(context))

    companion object {
        private val drawing = Mutex()
        private const val FIT = 0.85f

        /** Redraws every placed widget with the current data. */
        suspend fun refresh(context: Context) {
            try {
                val app = context.applicationContext
                val manager = AppWidgetManager.getInstance(app) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(app, PlannerWidget::class.java))
                if (ids.isEmpty()) return
                drawing.withLock {
                    planRollover(app)
                    val brief = brief(app)
                    ids.forEach { manager.updateAppWidget(it, views(app, brief, manager.getAppWidgetOptions(it))) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // PlanerApp stops refreshing for good if this throws.
                Log.w("Planer", "Widget not updated", e)
            }
        }

        private suspend fun brief(context: Context): Brief {
            val app = context.planer
            val s = app.settings.settings.value
            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            val day = app.repo.dayNow(today)
            val ask = openResultsDay(now, resultsTime(s))
                ?.takeIf { (if (it == today) day else app.repo.dayNow(it)).learned.isBlank() }
            return briefOf(day, app.repo.scoreNow(today).total, s, !workoutMissing(day, s), ask)
        }

        /** Not a wake-up alarm: nobody looks at the widget of a sleeping phone. */
        private fun planRollover(context: Context) {
            val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            context.getSystemService(AlarmManager::class.java).setWindow(AlarmManager.RTC, midnight + 2_000, 10 * 60_000L, rollover(context))
        }
        private fun rollover(context: Context) = broadcast(context, DayResultsReceiver.ROLLOVER, 10)

        private fun broadcast(context: Context, action: String, code: Int) = PendingIntent.getBroadcast(
            context, code, Intent(context, DayResultsReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun views(context: Context, brief: Brief, options: Bundle): RemoteViews {
            val upright = size(options, AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            val sideways = size(options, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val sizes = (if (Build.VERSION.SDK_INT >= 31) exactSizes(options) else emptyList()).ifEmpty { listOf(upright, sideways).distinct() }
            val dm = context.resources.displayMetrics
            // The system allows 1.5 screens of pixels for all pictures together; stay at half of that.
            val scale = pictureScale(sizes.map { pictureSize(it.first, it.second, brief.inYear) }, dm.density, dm.widthPixels.toLong() * dm.heightPixels * 3)
            val views = sizes.map { (w, h) -> views(context, brief, w, h, scale) }
            return when {
                views.size == 1 -> views[0]
                // Some launchers report a little more room than the widget gets. A size that does not fit is not chosen, and
                // the one for the other orientation would be squeezed in instead.
                Build.VERSION.SDK_INT >= 31 -> RemoteViews(sizes.zip(views).associate { (s, v) -> SizeF(s.first * FIT, s.second * FIT) to v })
                else -> RemoteViews(views[1], views[0])
            }
        }

        private fun size(o: Bundle, width: String, height: String): Pair<Float, Float> {
            val w = o.getInt(width); val h = o.getInt(height)
            return if (w > 0 && h > 0) w.toFloat() to h.toFloat() else 320f to 180f
        }

        @RequiresApi(31)
        private fun exactSizes(o: Bundle): List<Pair<Float, Float>> {
            @Suppress("DEPRECATION")
            val sizes = o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
            // Foldables report a few; a RemoteViews map takes at most 16.
            return sizes.filter { it.width > 0 && it.height > 0 }.map { it.width to it.height }.distinct().take(6)
        }

        private fun views(context: Context, b: Brief, w: Float, h: Float, scale: Float): RemoteViews {
            val form = formOf(w, h)
            val v = RemoteViews(context.packageName, if (form == Form.SHORT) R.layout.widget_planner_short else R.layout.widget_planner)
            val (pw, ph) = pictureSize(w, h, b.inYear)
            val art = WidgetArt(context, scale)
            v.setImageViewBitmap(R.id.widget_picture, art.picture(pw, ph, layoutBrief(b, form, pw, ph, art.fontScale, art::measure)))
            v.setContentDescription(R.id.widget_picture, b.spoken())
            val today = open(context, Dest.Today, 11)
            val tap = b.askLearned?.let { open(context, Dest.Results(it), 12) } ?: if (b.inYear) today else open(context, Dest.Year, 13)
            v.setOnClickPendingIntent(R.id.widget_picture, tap)
            v.setViewVisibility(R.id.widget_buttons, if (b.inYear) View.VISIBLE else View.GONE)
            if (!b.inYear) return v

            val inner = w - 2 * PAD
            val max = (if (form == Form.SHORT) SIDE else (inner - GAP) / 2) - 8
            val roomy = max >= 84
            v.setImageViewBitmap(R.id.widget_water, art.button(Sprite.POTION, if (roomy) "+${b.cupMl} ml" else "+", max))
            v.setContentDescription(R.id.widget_water, "Add ${b.cupMl} ml of water")
            v.setOnClickPendingIntent(R.id.widget_water, broadcast(context, DayResultsReceiver.WATER, 14))
            v.setImageViewBitmap(R.id.widget_workout, art.button(if (b.workoutDone) Sprite.CHECK else Sprite.SWORD, if (!roomy) "" else if (b.workoutDone) "Trained" else "Workout", max))
            v.setContentDescription(R.id.widget_workout, if (b.workoutDone) "Workout done. Open today" else "Mark workout done")
            v.setOnClickPendingIntent(R.id.widget_workout, if (b.workoutDone) today else broadcast(context, DayResultsReceiver.WORKOUT, 15))
            return v
        }

        private fun open(context: Context, dest: Dest, code: Int) = PendingIntent.getActivity(
            context, code, MainActivity.intent(context, dest), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Draws into bitmaps, because launchers cannot load the app's fonts. */
private class WidgetArt(context: Context, private val scale: Float) {
    // The application's own configuration, not the one of a small window.
    private val config: Configuration = context.resources.configuration
    private val metrics = context.resources.displayMetrics
    val fontScale: Float get() = config.fontScale
    private val pixel = context.resources.getFont(R.font.jersey15)
    private val gothic = context.resources.getFont(R.font.jacquard24)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    private fun font(size: Float, isGothic: Boolean) {
        paint.typeface = if (isGothic) gothic else pixel
        // Jersey's letters are small for their size: 1.2 makes them as tall as the layout expects.
        paint.textSize = if (isGothic) size else size * 1.2f
    }

    fun measure(s: String, size: Float, weight: Int, isGothic: Boolean): Float {
        // Measured large: tiny sizes are rounded.
        font(size * 8, isGothic)
        return paint.measureText(s) / 8
    }

    fun picture(w: Float, h: Float, ops: List<Op>, s: Float = metrics.density * scale): Bitmap {
        val bitmap = Bitmap.createBitmap((w * s).roundToInt().coerceAtLeast(1), (h * s).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        bitmap.density = metrics.densityDpi
        val canvas = Canvas(bitmap)
        ops.forEach { op ->
            when (op) {
                is Op.Fill -> {
                    paint.color = op.color
                    canvas.drawRect(Rect((op.x * s).roundToInt(), (op.y * s).roundToInt(), ((op.x + op.w) * s).roundToInt(), ((op.y + op.h) * s).roundToInt()), paint)
                }
                is Op.Text -> {
                    font(op.size * s, op.gothic)
                    paint.color = op.color
                    canvas.drawText(op.text, op.x * s, op.baseline * s, paint)
                }
                is Op.Icon -> {
                    // Whole pixels only, so every art pixel is the same size.
                    val k = (op.size * s / 16).roundToInt().coerceAtLeast(1)
                    val off = (op.size * s - 16 * k) / 2
                    canvas.drawBitmap(Sprites.bitmap(op.sprite, k).apply { density = Bitmap.DENSITY_NONE }, (op.x * s + off).roundToInt().toFloat(), (op.y * s + off).roundToInt().toFloat(), null)
                }
            }
        }
        return bitmap
    }

    /** Icon and label, as wide as they are; the background is a drawable. */
    fun button(icon: Sprite, label: String, max: Float): Bitmap {
        var size = 14f * fontScale.coerceIn(0.85f, 1.3f)
        while (size > 10 && measure(label, size, 600, false) > max - 22) size -= 0.5f
        val tw = if (label.isEmpty()) 0f else measure(label, size, 600, false) + 4
        return picture(20 + tw, 24f, listOf(Op.Icon(2f, 4f, icon, 16f), Op.Text(22f, 12 + size * 0.33f, label, size, 600, Pixel.Moon.toArgb(), tw)), metrics.density)
    }
}
