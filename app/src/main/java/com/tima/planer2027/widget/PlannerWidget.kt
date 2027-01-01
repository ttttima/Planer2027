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
import android.graphics.RectF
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
import com.tima.planer2027.tr
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.pixel.Look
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
            val (panel, main, plain) = when (Pixel.look) {
                Look.MIDNIGHT -> Triple(R.drawable.widget_panel, R.drawable.widget_button_main, R.drawable.widget_button)
                Look.FOREST -> Triple(R.drawable.widget_panel_forest, R.drawable.widget_button_main_forest, R.drawable.widget_button_forest)
                Look.WHITE -> Triple(R.drawable.widget_panel_white, R.drawable.widget_button_main_white, R.drawable.widget_button_white)
                Look.BLACK -> Triple(R.drawable.widget_panel_black, R.drawable.widget_button_main_black, R.drawable.widget_button_black)
            }
            fun back(id: Int, drawable: Int) = v.setInt(id, "setBackgroundResource", drawable)
            back(android.R.id.background, panel); back(R.id.widget_water, main); back(R.id.widget_workout, plain)
            val art = WidgetArt(context, scale)
            val a = arrange(b, w, h, art.fontScale, art::measure)
            val (px, py) = paddingOf(w, h, a.airy)
            val density = context.resources.displayMetrics.density
            val side = (px * density).roundToInt(); val top = (py * density).roundToInt()
            v.setViewPadding(android.R.id.background, side, top, side, top)
            v.setImageViewBitmap(R.id.widget_picture, art.picture(a.width, a.height, a.ops))
            v.setContentDescription(R.id.widget_picture, b.spoken())
            val today = open(context, Dest.Today, 11)
            val tap = b.askLearned?.let { open(context, Dest.Results(it), 12) } ?: if (b.inYear) today else open(context, Dest.Year, 13)
            v.setOnClickPendingIntent(R.id.widget_picture, tap)
            v.setViewVisibility(R.id.widget_buttons, if (b.inYear) View.VISIBLE else View.GONE)
            if (!b.inYear) return v

            val max = (if (form == Form.SHORT) SIDE else (w - 2 * px - GAP) / 2) - 8
            val roomy = max >= 78
            v.setImageViewBitmap(R.id.widget_water, art.button(Sprite.POTION, if (roomy) "+${b.cupMl} ml" else "+", max, (if (Pixel.look.mono) Pixel.Background else Pixel.Text).toArgb()))
            v.setContentDescription(R.id.widget_water, tr("Add ${b.cupMl} ml of water", "Dodaj ${b.cupMl} ml wody"))
            v.setOnClickPendingIntent(R.id.widget_water, broadcast(context, DayResultsReceiver.WATER, 14))
            val workout = if (!roomy) "" else if (b.workoutDone) tr("Trained", "Gotowe") else tr("Workout", "Trening")
            v.setImageViewBitmap(R.id.widget_workout, art.button(if (b.workoutDone) Sprite.CHECK else Sprite.SWORD, workout, max))
            v.setContentDescription(
                R.id.widget_workout,
                if (b.workoutDone) tr("Workout done. Open today", "Trening zrobiony. Otwórz dzisiejszy dzień") else tr("Mark workout done", "Oznacz trening jako zrobiony"),
            )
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
    private val inter = context.resources.getFont(R.font.inter)
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    // One paint for each weight: a paint keeps its variation only as long as its typeface is not set again.
    private val letters = HashMap<Int, Paint>()

    private fun font(size: Float, weight: Int): Paint = letters.getOrPut(weight) {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = inter; fontVariationSettings = "'wght' $weight" }
    }.apply { textSize = size }

    /** Measured large: tiny sizes are rounded. */
    fun measure(s: String, size: Float, weight: Int): Float = font(size * 8, weight).measureText(s) / 8

    fun picture(w: Float, h: Float, ops: List<Op>, s: Float = metrics.density * scale): Bitmap {
        val bitmap = Bitmap.createBitmap((w * s).roundToInt().coerceAtLeast(1), (h * s).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        bitmap.density = metrics.densityDpi
        val canvas = Canvas(bitmap)
        ops.forEach { op ->
            when (op) {
                is Op.Fill -> {
                    shape.style = Paint.Style.FILL
                    shape.color = op.color
                    canvas.drawRoundRect(op.x * s, op.y * s, (op.x + op.w) * s, (op.y + op.h) * s, op.radius * s, op.radius * s, shape)
                }
                is Op.Ring -> {
                    val half = op.stroke / 2
                    val box = RectF((op.x + half) * s, (op.y + half) * s, (op.x + op.size - half) * s, (op.y + op.size - half) * s)
                    shape.style = Paint.Style.STROKE
                    shape.strokeCap = Paint.Cap.ROUND
                    shape.strokeWidth = op.stroke * s
                    shape.color = op.track
                    canvas.drawOval(box, shape)
                    shape.color = op.color
                    if (op.fraction > 0) canvas.drawArc(box, -90f, 360 * op.fraction.coerceAtMost(1f), false, shape)
                }
                is Op.Text -> canvas.drawText(op.text, op.x * s, op.baseline * s, font(op.size * s, op.weight).apply { color = op.color })
                is Op.Icon -> {
                    // Whole pixels only, so every art pixel is the same size.
                    val k = (op.size * s / 16).roundToInt().coerceAtLeast(1)
                    val off = (op.size * s - 16 * k) / 2
                    canvas.drawBitmap(Sprites.bitmap(op.sprite, k, op.tint).apply { density = Bitmap.DENSITY_NONE }, (op.x * s + off).roundToInt().toFloat(), (op.y * s + off).roundToInt().toFloat(), null)
                }
            }
        }
        return bitmap
    }

    /** Icon and label, as wide as they are; the background is a drawable. */
    fun button(icon: Sprite, label: String, max: Float, ink: Int = Pixel.Text.toArgb()): Bitmap {
        if (label.isEmpty()) return picture(20f, 24f, listOf(Op.Icon(2f, 4f, icon, 16f, ink)), metrics.density)
        var size = 14f * fontScale.coerceIn(0.85f, 1.3f)
        while (size > 10 && measure(label, size, 600) > max - 25) size -= 0.5f
        val tw = measure(label, size, 600)
        return picture(25 + tw, 24f, listOf(Op.Icon(0f, 4f, icon, 16f, ink), Op.Text(24f, 12 + size * CAP_HALF, label, size, 600, ink, tw)), metrics.density)
    }
}
