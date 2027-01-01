package com.tima.planer2027.widget

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Settings
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.tr
import com.tima.planer2027.ui.capital
import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.litresText
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.numberText
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.Sprite
import com.tima.planer2027.ui.shortDate
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.sqrt

/** One number. [fraction] of its goal, null when unknown. */
internal data class Stat(val icon: Sprite, val label: String, val value: String, val fraction: Float?, val color: Int)

/** Everything the widget shows. */
internal data class Brief(
    val date: LocalDate, val score: Int?, val stats: List<Stat>, val quests: List<String>, val hasQuests: Boolean,
    val habitsDone: Int, val habitsDue: Int, val cupMl: Int, val workoutDone: Boolean,
    /** Results wait for an answer, for this day. */
    val askLearned: LocalDate?,
) {
    val inYear get() = date in YEAR_START..YEAR_END
    val rank: String get() = score?.let { Scoring.rank(it).second } ?: tr("No score", "Brak wyniku")
    val habitsText: String get() = if (habitsDue == 0) tr("No habits today", "Dziś bez nawyków") else tr("$habitsDone of $habitsDue habits", "Nawyki: $habitsDone z $habitsDue")
    val questText: String get() = quests.firstOrNull() ?: if (hasQuests) tr("All tasks done", "Zadania zrobione") else tr("No tasks today", "Dziś bez zadań")
    val outsideTitle: String get() = if (date < YEAR_START) tr("2027 is coming", "Nadchodzi 2027") else tr("2027 is complete", "Rok 2027 za nami")
    val outsideText: String
        get() = ChronoUnit.DAYS.between(date, YEAR_START).let {
            if (it == 1L) tr("It begins tomorrow", "Zaczyna się jutro") else if (it > 1) tr("It begins in $it days", "Zaczyna się za $it dni")
            else tr("Look back at your year", "Spójrz na swój rok")
        }

    fun spoken(): String = if (!inYear) "$outsideTitle. $outsideText." else listOfNotNull(
        dateText(date), if (score == null) rank else tr("Score $score, $rank", "Wynik $score, $rank"),
        stats.joinToString { "${it.label} ${if (it.value == "--") tr("unknown", "brak danych") else it.value}" },
        if (quests.isEmpty()) questText else tr("Next task: $questText", "Następne zadanie: $questText"), habitsText,
        tr("What did you learn? Tap to write it down", "Co nowego dziś wiesz? Dotknij, aby zapisać").takeIf { askLearned != null },
    ).joinToString(". ")
}

internal fun briefOf(day: DayData, score: Int?, s: Settings, workoutDone: Boolean, askLearned: LocalDate?): Brief {
    val g = s.goals
    fun stat(icon: Sprite, label: String, m: Metric, goal: Int, text: (Int) -> String, color: Int = Pixel.Light.toArgb()) =
        Stat(icon, label, day[m]?.let(text) ?: "--", day[m]?.let { (it.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f) }, color)
    val screen = day[Metric.SCREEN_MIN]
    return Brief(
        day.date, score,
        // Most wanted first: small widgets show only the first ones.
        listOf(
            stat(Sprite.POTION, tr("Water", "Woda"), Metric.WATER_ML, g.waterMl, ::litresText),
            // Here a full bar is a used up limit.
            stat(Sprite.EYE, tr("Screen", "Ekran"), Metric.SCREEN_MIN, g.screenMin, ::minutesText, (if (screen != null && screen > g.screenMin) Pixel.Danger else Pixel.Light).toArgb()),
            stat(Sprite.TREE, tr("Outdoors", "Dwór"), Metric.OUTDOOR_MIN, g.outdoorMin, ::minutesText),
            stat(Sprite.BOOT, tr("Steps", "Kroki"), Metric.STEPS, g.steps, ::numberText),
            stat(Sprite.BED, tr("Sleep", "Sen"), Metric.SLEEP_MIN, g.sleepMin, ::minutesText),
            stat(Sprite.SWORD, tr("Workout", "Trening"), Metric.WORKOUT_MIN, g.workoutMin, ::minutesText),
        ),
        day.tasks.filter { !it.done }.map { it.title.replace('\n', ' ').trim() }, day.tasks.isNotEmpty(),
        day.habits.count { it.done }, day.habits.size, s.cupMl, workoutDone, askLearned,
    )
}

// ---- layout ----

internal enum class Form { SMALL, SHORT, WIDE, LARGE }
/** From the widget's size in dp. */
internal fun formOf(w: Float, h: Float) = when {
    w < 220 -> Form.SMALL
    h < 160 -> Form.SHORT
    h < 270 -> Form.WIDE
    else -> Form.LARGE
}

/** The space around everything, sideways and up and down. Not [airy] is for sizes where more space would cost content. */
internal fun paddingOf(w: Float, h: Float, airy: Boolean): Pair<Float, Float> {
    val side = if (w < 160) 8f else if (airy && w >= 300 && formOf(w, h) == Form.LARGE) 16f else 12f
    return side to if (airy) maxOf(side, 12f) else 8f
}

/** What [paddingOf] and the sizes in widget_planner*.xml leave for the picture. Same numbers as dimens_widget.xml. */
internal const val BUTTON = 48f
internal const val SIDE = 64f
internal const val GAP = 8f
internal const val GAP_TIGHT = 4f
internal fun pictureSize(w: Float, h: Float, buttons: Boolean, airy: Boolean = false): Pair<Float, Float> {
    val side = buttons && formOf(w, h) == Form.SHORT
    val (px, py) = paddingOf(w, h, airy)
    return (w - 2 * px - if (side) SIDE + GAP else 0f).coerceAtLeast(40f) to
        (h - 2 * py - if (buttons && !side) BUTTON + GAP_TIGHT else 0f).coerceAtLeast(32f)
}

/** Shrinks the pictures when all sizes together would pass [maxBytes]; the system refuses the widget over its limit. */
internal fun pictureScale(sizes: List<Pair<Float, Float>>, density: Float, maxBytes: Long): Float {
    val bytes = sizes.sumOf { (w, h) -> (w * density).toDouble() * (h * density) * 4 }
    return if (bytes <= maxBytes) 1f else sqrt(maxBytes / bytes).toFloat()
}

/** The picture, as drawing steps in dp, so that the layout can be tested without Android. */
internal sealed interface Op {
    /** With rounded corners. */
    data class Fill(val x: Float, val y: Float, val w: Float, val h: Float, val color: Int, val radius: Float = 0f) : Op
    /** From the top, clockwise. [stroke] is inside [size]. */
    data class Ring(val x: Float, val y: Float, val size: Float, val stroke: Float, val fraction: Float, val color: Int, val track: Int) : Op
    data class Text(val x: Float, val baseline: Float, val text: String, val size: Float, val weight: Int, val color: Int, val width: Float) : Op
    /** In its own colours, or all in [tint]. */
    data class Icon(val x: Float, val y: Float, val sprite: Sprite, val size: Float, val tint: Int? = null) : Op
}

/** Inter's capitals are 0.73 of its size: this puts them in the middle of a line. */
internal const val CAP_HALF = 0.364f

/** Width in dp of a text: (text, size, weight). */
internal typealias Measure = (String, Float, Int) -> Float

internal class Arrangement(val airy: Boolean, val width: Float, val height: Float, val ops: List<Op>) {
    val texts get() = ops.count { it is Op.Text }
}

/** The picture for a widget of [w] x [h] dp: with generous spacing unless something would have to go for it. */
internal fun arrange(b: Brief, w: Float, h: Float, fontScale: Float, measure: Measure): Arrangement {
    fun spaced(airy: Boolean): Arrangement {
        val (pw, ph) = pictureSize(w, h, b.inYear, airy)
        return Arrangement(airy, pw, ph, layoutBrief(b, formOf(w, h), pw, ph, fontScale, airy, measure))
    }
    val tight = spaced(airy = false)
    if (h < 180) return tight
    return spaced(airy = true).takeIf { it.texts >= tight.texts } ?: tight
}

internal fun layoutBrief(b: Brief, form: Form, w: Float, h: Float, fontScale: Float, airy: Boolean, measure: Measure): List<Op> =
    BriefLayout(w, h, fontScale.coerceIn(0.85f, 1.3f), airy, measure).apply { draw(b, form) }.ops

private class BriefLayout(val w: Float, val h: Float, val fs: Float, val airy: Boolean, val measure: Measure) {
    val ops = mutableListOf<Op>()
    private val bright = Pixel.Text.toArgb()
    private val soft = Pixel.TextSoft.toArgb()
    private val raised = Pixel.Elevated.toArgb()
    /** Of rings and bars, like PixelBar. */
    private val track = lerp(Pixel.Elevated, Pixel.Border, 0.6f).toArgb()
    private val minRow = maxOf(18f, 17f * fs)
    private var row = minRow

    /** Spreads [count] rows over [room] instead of leaving a hole below them. */
    private fun spread(count: Int, room: Float) { row = (room / count).coerceIn(minRow, minRow * 1.4f) }

    fun draw(b: Brief, form: Form) {
        if (!b.inYear) return outside(b)
        val ask = b.askLearned != null
        // Away from the buttons below.
        val foot = if (airy) 8f else 0f
        val strip = if (h < 60) 20f else if (airy) 28f * fs else 20f * fs
        val bottom = h - foot - if (ask) strip + (if (airy) 8 else 3) else 0f
        when (form) {
            Form.SMALL -> small(b, bottom)
            Form.SHORT, Form.WIDE -> wide(b, bottom)
            Form.LARGE -> large(b, bottom)
        }
        if (ask) {
            val y = h - foot - strip
            fill(0f, y, w, strip, raised, 8f)
            icon(Sprite.QUILL, 6f, y, strip, Pixel.Pink.toArgb())
            val question = if (w < 160 && fs > 1.1f) tr("Learned today?", "Co nowego?") else if (w < 200) tr("What did you learn?", "Co nowego wiesz?")
                else tr("What did you learn today?", "Co nowego dziś wiesz?")
            text(question, 28f, y, w - 34, strip, 13f * fs, 600, bright)
        }
    }

    private fun outside(b: Brief) {
        val title = minOf(24f, h * 0.35f)
        val moon = if (h >= 110) 32f else 0f
        val block = title * 1.3f + 20 * fs + if (moon > 0) moon + 12 else 0f
        var y = ((h - block) / 2).coerceAtLeast(0f)
        if (moon > 0) { ops += Op.Icon((w - moon) / 2, y, Sprite.MOON, moon); y += moon + 12 }
        text(b.outsideTitle, 0f, y, w, title * 1.3f, title, 700, bright, center = true)
        text(b.outsideText, 0f, y + title * 1.3f, w, 20 * fs, 13 * fs, 400, soft, center = true)
    }

    private fun small(b: Brief, bottom: Float) {
        // The smallest widget with a large font keeps the score and drops the date.
        val head = (15f * fs).takeIf { it + 2 + 20 <= bottom } ?: 0f
        if (head > 0) text(shortDate(b.date).capital(), 0f, 0f, w, head, 12f * fs, 500, soft)
        val high = (if (bottom - head >= 52) 32f else 26f).coerceAtMost(bottom - head - 2)
        chip(b.score, 0f, head + 2, 48f, high)
        text(b.rank, 56f, head + 2, w - 56, high, 14f * fs, 600, bright, least = 0.6f)
        val top = head + high + 6
        spread(4, bottom - top)
        val used = grid(b.stats, 0f, top, w, bottom, 2)
        lines(b, 0f, top + used, w, bottom, quests = 1)
    }

    private fun wide(b: Brief, bottom: Float) {
        val left = (w * 0.3f).coerceIn(72f, 104f)
        val head = 16f * fs
        val name = 18f * fs
        // The day number only goes where the score stays large.
        val rest = bottom - head - name - 6
        val score = if (rest - head >= 44) minOf(rest - head, 68f) else rest.coerceIn(24f, 48f)
        // A short widget with a large font has no room for the name below the score.
        val named = head + 2 + score + 2 + name <= bottom + 0.5f
        val dayLine = named && head + score + name + 4 + head <= bottom
        val top = ((bottom - head - 2 - score - (if (named) name + 2 else 0f) - if (dayLine) head else 0f) / 2).coerceAtLeast(0f)
        text(shortDate(b.date).capital(), 0f, top, left, head, 12f * fs, 500, soft, center = true)
        if (score >= 44) ring(b.score, (left - score) / 2, top + head + 2, score)
        else minOf(score, bottom - head - 2).let { chip(b.score, (left - 56) / 2, top + head + 2, 56f, it) }
        if (named) text(b.rank, 0f, top + head + score + 4, left, name, 14f * fs, 600, bright, center = true, least = 0.6f)
        if (dayLine) text(tr("Day ${b.date.dayOfYear} of 365", "Dzień ${b.date.dayOfYear} z 365"), 0f, top + head + score + 4 + name, left, head, 12f * fs, 400, soft, center = true)
        fill(left + 6, 4f, 1f, bottom - 8, Pixel.Border.toArgb())
        val x = left + 14
        val cols = ((w - x) / (66 * fs)).toInt().coerceIn(1, 3)
        spread((b.stats.size + cols - 1) / cols + 2, bottom)
        val used = grid(b.stats, x, 0f, w - x, bottom, cols)
        lines(b, x, used, w - x, bottom, quests = 1)
    }

    private fun large(b: Brief, bottom: Float) {
        // Day, date and how it went on the left, the score on the right.
        val title = if (airy) 30f else 28f
        val line = (if (airy) 18f else 17f) * fs
        val ring = title + 2 * line
        val side = w - ring - 12
        text(dateText(b.date).substringBefore(','), 0f, 0f, side, title, 24f, 700, bright)
        text("${dateText(b.date).substringAfter(", ")}, ${tr("day", "dzień")} ${b.date.dayOfYear}", 0f, title, side, line, 13f * fs, 400, soft)
        text(b.rank, 0f, title + line, side, line, 14f * fs, 600, Pixel.scoreText(b.score).toArgb())
        ring(b.score, w - ring, 0f, ring)
        val cell = (if (airy) 10f else 7f) + 30 * fs
        // The space left by two lines below the numbers goes around them.
        val least = if (airy) 12f else 6f
        val extra = ((bottom - ring - 2 * cell - 2 * row - 3 * least) / 3).coerceIn(0f, 8f)
        val gap = least + extra
        val top = ring + gap
        val cw = (w - 32) / 3
        b.stats.forEachIndexed { i, s ->
            val x = i % 3 * (cw + 16)
            val y = top + i / 3 * (cell + gap)
            if (y + cell > bottom + 0.5f) return@forEachIndexed
            icon(s.icon, x, y, 16 * fs)
            text(s.value, x + 22, y, cw - 22, 16 * fs, 15f * fs, 600, if (s.value == "--") soft else bright)
            text(s.label, x, y + 16 * fs + (cell - 4 - 30 * fs) / 3, cw, 14 * fs, 12f * fs, 400, soft)
            bar(s.fraction, x, y + cell - 4, cw, 4f, s.color)
        }
        val used = b.stats.indices.count { top + it / 3 * (cell + gap) + cell <= bottom + 0.5f }.let { (it + 2) / 3 } * (cell + gap)
        val y = top + used
        // Open tasks and habits breathe when the widget is tall.
        spread(1 + b.quests.size.coerceIn(1, 8), bottom - y)
        lines(b, 0f, y, w, bottom, quests = 8)
    }

    /** As many stats as fit; returns the height used. */
    private fun grid(stats: List<Stat>, x: Float, y: Float, width: Float, bottom: Float, cols: Int): Float {
        val rows = ((bottom - y + 0.5f) / row).toInt().coerceIn(0, (stats.size + cols - 1) / cols)
        val cw = width / cols
        // All numbers in one size.
        val size = fit(stats.map { it.value }, cw - 27, 14f * fs, 600)
        stats.take(rows * cols).forEachIndexed { i, s ->
            val cx = x + i % cols * cw
            val cy = y + i / cols * row
            icon(s.icon, cx, cy, row)
            text(s.value, cx + 21, cy, cw - 23, row, size, 600, if (s.value == "--") soft else bright)
        }
        return rows * row
    }

    /** Habits, then open tasks, as far as there is room. */
    private fun lines(b: Brief, x: Float, y: Float, width: Float, bottom: Float, quests: Int) {
        var room = ((bottom - y + 0.5f) / row).toInt()
        var cy = y
        fun line(icon: Sprite, s: String, color: Int) {
            icon(icon, x, cy, row)
            text(s, x + 21, cy, width - 21, row, 13f * fs, 500, color)
            cy += row; room--
        }
        if (room <= 0) return
        if (room >= 2) line(Sprite.FLAME, b.habitsText, if (b.habitsDue == 0) soft else bright)
        if (b.quests.isEmpty()) return line(Sprite.SCROLL, b.questText, soft)
        b.quests.take(minOf(quests, room)).forEach { line(Sprite.SCROLL, it, bright) }
    }

    /** The score where there is little height. */
    private fun chip(score: Int?, x: Float, y: Float, bw: Float, bh: Float) {
        fill(x, y, bw, bh, Pixel.score(score).toArgb(), minOf(10f, bh / 2))
        text(score?.toString() ?: "--", x + 4, y, bw - 8, bh, minOf(bh * 0.68f, 20f), 700, Pixel.onScore(score).toArgb(), center = true)
    }

    private fun ring(score: Int?, x: Float, y: Float, size: Float) {
        // The low steps of the score scale are too dark for a thin line.
        ops += Op.Ring(x, y, size, size * 0.085f, (score ?: 0) / 100f, Pixel.score(score?.coerceAtLeast(65)).toArgb(), track)
        text(score?.toString() ?: "--", x + size * 0.15f, y, size * 0.7f, size, size * 0.36f, 700, if (score == null) soft else bright, center = true)
    }

    private fun bar(fraction: Float?, x: Float, y: Float, bw: Float, bh: Float, color: Int) {
        fill(x, y, bw, bh, track, bh / 2)
        if (fraction != null && fraction > 0) fill(x, y, maxOf(bh, bw * fraction), bh, color, bh / 2)
    }

    private fun fill(x: Float, y: Float, fw: Float, fh: Float, color: Int, radius: Float = 0f) { ops += Op.Fill(x, y, fw, fh, color, radius) }
    /** In the middle of a line of [line] height. */
    private fun icon(s: Sprite, x: Float, y: Float, line: Float, tint: Int? = null) { ops += Op.Icon(x, y + (line - 16) / 2, s, 16f, tint) }

    /** [size], or a little less if one of [texts] is longer than [max]. */
    private fun fit(texts: List<String>, max: Float, size: Float, weight: Int, least: Float = 0.75f): Float {
        var fit = size
        while (fit - 0.5f >= maxOf(10f, size * least) && texts.any { measure(it, fit, weight) > max }) fit -= 0.5f
        return fit
    }

    /** In the middle of a line of [line] height. Shrinks a little if too long, then cuts. */
    private fun text(s: String, x: Float, y: Float, max: Float, line: Float, size: Float, weight: Int, color: Int, center: Boolean = false, least: Float = 0.75f) {
        val fit = fit(listOf(s), max, size, weight, least)
        val shown = ellipsize(s, max) { measure(it, fit, weight) }
        val tw = measure(shown, fit, weight)
        ops += Op.Text(if (center) x + (max - tw) / 2 else x, y + line / 2 + fit * CAP_HALF, shown, fit, weight, color, tw)
    }
}

internal fun ellipsize(s: String, max: Float, width: (String) -> Float): String {
    if (width(s) <= max) return s
    var lo = 0
    var hi = s.length
    while (lo < hi) {
        val mid = (lo + hi + 1) / 2
        if (width(s.take(mid).trimEnd() + "...") <= max) lo = mid else hi = mid - 1
    }
    // Not in the middle of a surrogate pair.
    if (lo > 0 && s[lo - 1].isHighSurrogate()) lo--
    return s.take(lo).trimEnd() + "..."
}
