package com.tima.planer2027.widget

import androidx.compose.ui.graphics.toArgb
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.data.Settings
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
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
    val rank: String get() = score?.let { Scoring.rank(it).second } ?: "No score"
    val habitsText: String get() = if (habitsDue == 0) "No habits today" else "$habitsDone of $habitsDue habits"
    val questText: String get() = quests.firstOrNull() ?: if (hasQuests) "All quests done" else "No quests today"
    val outsideTitle: String get() = if (date < YEAR_START) "2027 awaits" else "2027 is complete"
    val outsideText: String
        get() = ChronoUnit.DAYS.between(date, YEAR_START).let { if (it == 1L) "It begins tomorrow" else if (it > 1) "It begins in $it days" else "Open your chronicle" }

    fun spoken(): String = if (!inYear) "$outsideTitle. $outsideText." else listOfNotNull(
        dateText(date), if (score == null) rank else "Score $score, $rank",
        stats.joinToString { "${it.label} ${if (it.value == "--") "unknown" else it.value}" },
        if (quests.isEmpty()) questText else "Next quest: $questText", habitsText,
        "What did you learn? Tap to write it down".takeIf { askLearned != null },
    ).joinToString(". ")
}

internal fun briefOf(day: DayData, score: Int?, s: Settings, workoutDone: Boolean, askLearned: LocalDate?): Brief {
    val g = s.goals
    fun stat(icon: Sprite, label: String, m: Metric, goal: Int, color: Int, text: (Int) -> String) =
        Stat(icon, label, day[m]?.let(text) ?: "--", day[m]?.let { (it.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f) }, color)
    val screen = day[Metric.SCREEN_MIN]
    return Brief(
        day.date, score,
        // Most wanted first: small widgets show only the first ones.
        listOf(
            stat(Sprite.POTION, "Water", Metric.WATER_ML, g.waterMl, Pixel.Royal.toArgb(), ::litresText),
            // Here a full bar is a used up limit.
            stat(Sprite.EYE, "Screen", Metric.SCREEN_MIN, g.screenMin, (if (screen != null && screen > g.screenMin) Pixel.Danger else Pixel.Light).toArgb(), ::minutesText),
            stat(Sprite.TREE, "Outdoors", Metric.OUTDOOR_MIN, g.outdoorMin, Pixel.Pink.toArgb(), ::minutesText),
            stat(Sprite.BOOT, "Steps", Metric.STEPS, g.steps, Pixel.Accent.toArgb(), ::numberText),
            stat(Sprite.BED, "Sleep", Metric.SLEEP_MIN, g.sleepMin, Pixel.Primary.toArgb(), ::minutesText),
            stat(Sprite.SWORD, "Workout", Metric.WORKOUT_MIN, g.workoutMin, Pixel.Warm.toArgb(), ::minutesText),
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

/** What widget_planner*.xml leaves for the picture. Same numbers as dimens_widget.xml. */
internal const val PAD = 8f
internal const val BUTTON = 48f
internal const val SIDE = 64f
internal const val GAP = 4f
internal fun pictureSize(w: Float, h: Float, buttons: Boolean): Pair<Float, Float> {
    val side = buttons && formOf(w, h) == Form.SHORT
    return (w - 2 * PAD - if (side) SIDE + GAP else 0f).coerceAtLeast(40f) to
        (h - 2 * PAD - if (buttons && !side) BUTTON + GAP else 0f).coerceAtLeast(32f)
}

/** Shrinks the pictures when all sizes together would pass [maxBytes]; the system refuses the widget over its limit. */
internal fun pictureScale(sizes: List<Pair<Float, Float>>, density: Float, maxBytes: Long): Float {
    val bytes = sizes.sumOf { (w, h) -> (w * density).toDouble() * (h * density) * 4 }
    return if (bytes <= maxBytes) 1f else sqrt(maxBytes / bytes).toFloat()
}

/** The picture, as drawing steps in dp, so that the layout can be tested without Android. */
internal sealed interface Op {
    data class Fill(val x: Float, val y: Float, val w: Float, val h: Float, val color: Int) : Op
    data class Text(val x: Float, val baseline: Float, val text: String, val size: Float, val weight: Int, val color: Int, val width: Float, val gothic: Boolean = false) : Op
    data class Icon(val x: Float, val y: Float, val sprite: Sprite, val size: Float) : Op
}

/** Width in dp of a text: (text, size, weight, gothic). */
internal typealias Measure = (String, Float, Int, Boolean) -> Float

internal fun layoutBrief(b: Brief, form: Form, w: Float, h: Float, fontScale: Float, measure: Measure): List<Op> =
    BriefLayout(w, h, fontScale.coerceIn(0.85f, 1.3f), measure).apply { draw(b, form) }.ops

private class BriefLayout(val w: Float, val h: Float, val fs: Float, val measure: Measure) {
    val ops = mutableListOf<Op>()
    private val moon = Pixel.Text.toArgb()
    private val mist = Pixel.TextSoft.toArgb()
    private val void = Pixel.Ink.toArgb()
    private val minRow = maxOf(18f, 17f * fs)
    private var row = minRow

    /** Spreads [count] rows over [room] instead of leaving a hole below them. */
    private fun spread(count: Int, room: Float) { row = (room / count).coerceIn(minRow, minRow * 1.4f) }

    fun draw(b: Brief, form: Form) {
        if (!b.inYear) return outside(b)
        val ask = b.askLearned != null
        val strip = if (h < 60) 20f else 20f * fs
        val bottom = if (ask) h - strip - 3 else h
        when (form) {
            Form.SMALL -> small(b, bottom)
            Form.SHORT, Form.WIDE -> wide(b, bottom)
            Form.LARGE -> large(b, bottom)
        }
        if (ask) {
            notched(0f, h - strip, w, strip, Pixel.Accent.toArgb())
            icon(Sprite.QUILL, 4f, h - strip, strip)
            text(if (w < 160 && fs > 1.1f) "Learned today?" else if (w < 200) "What did you learn?" else "What did you learn today?", 24f, h - strip, w - 28, strip, 13f * fs, 600, void)
        }
    }

    private fun outside(b: Brief) {
        val title = minOf(30f, h * 0.35f)
        val top = ((h - title * 1.3f - 20 * fs) / 2).coerceAtLeast(0f)
        text(b.outsideTitle, 0f, top, w, title * 1.3f, title, 400, Pixel.Accent.toArgb(), gothic = title >= 22, center = true)
        text(b.outsideText, 0f, top + title * 1.3f, w, 20 * fs, 13 * fs, 400, mist, center = true)
    }

    private fun small(b: Brief, bottom: Float) {
        // The smallest widget with a large font keeps the score and drops the date.
        val head = (15f * fs).takeIf { it + 2 + 20 <= bottom } ?: 0f
        if (head > 0) text(shortDate(b.date), 0f, 0f, w, head, 12f * fs, 500, mist)
        val badge = (if (bottom - head >= 52) 32f else 26f).coerceAtMost(bottom - head - 2)
        badge(b.score, 0f, head + 2, 52f, badge)
        text(b.rank, 58f, head + 2, w - 58, badge, 14f * fs, 600, moon)
        val top = head + badge + 6
        spread(4, bottom - top)
        val used = grid(b.stats, 0f, top, w, bottom, 2)
        lines(b, 0f, top + used, w, bottom, quests = 1)
    }

    private fun wide(b: Brief, bottom: Float) {
        val left = (w * 0.3f).coerceIn(74f, 104f)
        val head = 16f * fs
        val name = 18f * fs
        val badge = (bottom - head - name - 4).coerceIn(24f, 48f)
        // A short widget with a large font has no room for the name below the score.
        val named = head + 2 + badge + 2 + name <= bottom + 0.5f
        val dayLine = named && head + badge + name + 4 + head <= bottom
        val top = ((bottom - head - 2 - badge - (if (named) name + 2 else 0f) - if (dayLine) head else 0f) / 2).coerceAtLeast(0f)
        text(shortDate(b.date), 0f, top, left, head, 12f * fs, 500, mist)
        badge(b.score, 0f, top + head + 2, left, minOf(badge, bottom - head - 2))
        if (named) text(b.rank, 0f, top + head + badge + 4, left, name, 14f * fs, 600, moon, center = true)
        if (dayLine) text("Day ${b.date.dayOfYear} of 365", 0f, top + head + badge + 4 + name, left, head, 12f * fs, 400, mist, center = true)
        fill(left + 5, 0f, 2f, bottom, Pixel.Elevated.toArgb())
        val x = left + 13
        val cols = ((w - x) / (72 * fs)).toInt().coerceIn(1, 3)
        spread((b.stats.size + cols - 1) / cols + 2, bottom)
        val used = grid(b.stats, x, 0f, w - x, bottom, cols)
        lines(b, x, used, w - x, bottom, quests = 1)
    }

    private fun large(b: Brief, bottom: Float) {
        val badgeW = 72f
        val badgeH = 40f
        text(dateText(b.date).substringBefore(','), 0f, 0f, w - badgeW - 8, 28f, 26f, 400, moon, gothic = true)
        text("${dateText(b.date).substringAfter(", ")}, day ${b.date.dayOfYear}", 0f, 29f, w - badgeW - 8, 17f * fs, 13f * fs, 500, mist)
        badge(b.score, w - badgeW, 0f, badgeW, badgeH)
        val name = 18f * fs
        text(b.rank, w - 110, badgeH + 1, 110f, name, 14f * fs, 600, moon, right = true)
        bar(b.score?.div(100f), 0f, badgeH + name + 4, w, 6f, scoreColor(b.score))
        val top = badgeH + name + 16
        // Cells grow a little to use the space left by the lines below them.
        val lines = 2 * row + 4
        val cell = ((bottom - top - lines) / 2 - 4).coerceIn(28f + 15 * fs, 64f)
        val cw = (w - 8) / 3
        b.stats.forEachIndexed { i, s ->
            val x = i % 3 * (cw + 4)
            val y = top + i / 3 * (cell + 4)
            if (y + cell > bottom + 0.5f) return@forEachIndexed
            notched(x, y, cw, cell, Pixel.Card.toArgb())
            val inner = (cell - 8 - 30 * fs) / 2
            icon(s.icon, x + 4, y + inner, 16 * fs)
            text(s.value, x + 24, y + inner, cw - 28, 16 * fs, 15f * fs, 600, if (s.value == "--") mist else moon)
            text(s.label, x + 6, y + inner + 16 * fs, cw - 10, 14 * fs, 12f * fs, 400, mist)
            bar(s.fraction, x + 6, y + cell - 7, cw - 12, 4f, s.color)
        }
        val used = b.stats.indices.count { top + it / 3 * (cell + 4) + cell <= bottom + 0.5f }.let { (it + 2) / 3 } * (cell + 4)
        lines(b, 0f, top + used, w, bottom, quests = 8)
    }

    /** As many stats as fit; returns the height used. */
    private fun grid(stats: List<Stat>, x: Float, y: Float, width: Float, bottom: Float, cols: Int): Float {
        val rows = ((bottom - y + 0.5f) / row).toInt().coerceIn(0, (stats.size + cols - 1) / cols)
        val cw = width / cols
        stats.take(rows * cols).forEachIndexed { i, s ->
            val cx = x + i % cols * cw
            val cy = y + i / cols * row
            icon(s.icon, cx, cy, row)
            text(s.value, cx + 21, cy, cw - 24, row, 14f * fs, 600, if (s.value == "--") mist else moon)
        }
        return rows * row
    }

    /** Habits, then open quests, as far as there is room. */
    private fun lines(b: Brief, x: Float, y: Float, width: Float, bottom: Float, quests: Int) {
        var room = ((bottom - y + 0.5f) / row).toInt()
        var cy = y
        fun line(icon: Sprite, s: String, color: Int) {
            icon(icon, x, cy, row)
            text(s, x + 21, cy, width - 21, row, 13f * fs, 500, color)
            cy += row; room--
        }
        if (room <= 0) return
        if (room >= 2) line(Sprite.FLAME, b.habitsText, if (b.habitsDue == 0) mist else moon)
        if (b.quests.isEmpty()) return line(Sprite.SCROLL, b.questText, mist)
        b.quests.take(minOf(quests, room)).forEach { line(Sprite.SCROLL, it, moon) }
    }

    private fun scoreColor(score: Int?) = Pixel.score(score).toArgb()

    private fun badge(score: Int?, x: Float, y: Float, bw: Float, bh: Float) {
        notched(x, y, bw, bh, scoreColor(score))
        // Dark text only on the bright colours.
        text(score?.toString() ?: "--", x + 2, y, bw - 4, bh, bh * 0.8f, 700, if (score != null && score >= 50) void else moon, center = true)
    }

    private fun bar(fraction: Float?, x: Float, y: Float, bw: Float, bh: Float, color: Int) {
        fill(x, y, bw, bh, Pixel.Elevated.toArgb())
        if (fraction != null && fraction > 0) fill(x, y, maxOf(2f, bw * fraction), bh, color)
    }

    private fun notched(x: Float, y: Float, bw: Float, bh: Float, color: Int) {
        fill(x + 2, y, bw - 4, 2f, color)
        fill(x, y + 2, bw, bh - 4, color)
        fill(x + 2, y + bh - 2, bw - 4, 2f, color)
    }

    private fun fill(x: Float, y: Float, fw: Float, fh: Float, color: Int) { ops += Op.Fill(x, y, fw, fh, color) }
    /** In the middle of a line of [line] height. */
    private fun icon(s: Sprite, x: Float, y: Float, line: Float) { ops += Op.Icon(x, y + (line - 16) / 2, s, 16f) }

    /** In the middle of a line of [line] height. Shrinks a little if too long, then cuts. */
    private fun text(s: String, x: Float, y: Float, max: Float, line: Float, size: Float, weight: Int, color: Int, gothic: Boolean = false, center: Boolean = false, right: Boolean = false) {
        var fit = size
        while (fit - 0.5f >= maxOf(10f, size * 0.75f) && measure(s, fit, weight, gothic) > max) fit -= 0.5f
        val shown = ellipsize(s, max) { measure(it, fit, weight, gothic) }
        val tw = measure(shown, fit, weight, gothic)
        val tx = if (center) x + (max - tw) / 2 else if (right) x + max - tw else x
        // Capitals are about 0.65 of the size.
        ops += Op.Text(tx, y + line / 2 + fit * 0.33f, shown, fit, weight, color, tw, gothic)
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
