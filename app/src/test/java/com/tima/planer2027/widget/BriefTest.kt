package com.tima.planer2027.widget

import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Habit
import com.tima.planer2027.data.HabitStatus
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.MetricValue
import com.tima.planer2027.data.Settings
import com.tima.planer2027.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BriefTest {
    private val date = LocalDate.of(2027, 9, 29)
    private val full = DayData(
        date,
        mapOf(Metric.WATER_ML to 12750, Metric.SCREEN_MIN to 1355, Metric.OUTDOOR_MIN to 95, Metric.STEPS to 123456, Metric.SLEEP_MIN to 455, Metric.WORKOUT_MIN to 45)
            .mapValues { MetricValue(it.value) },
        (1L..12).map { Task(it, date, "Write the very long letter to the order of the silver raven $it", false) },
        listOf(HabitStatus(Habit(1, "Read", "BOOK"), true), HabitStatus(Habit(2, "Run", "BOOT"), false)),
    )
    private val measure: Measure = { s, size, _, _ -> s.length * size * 0.55f }

    /** Nothing may leave the picture or be written over other text, at any size a launcher can give. */
    @Test fun everythingFitsAtEverySize() {
        val briefs = listOf(full to 100, DayData(date) to null).flatMap { (d, score) ->
            listOf(null, date).map { briefOf(d, score, Settings(), false, it) }
        } + briefOf(DayData(LocalDate.of(2028, 1, 1)), null, Settings(), false, null)
        for (b in briefs) for (w in 110..700 step 15) for (h in 110..700 step 15) for (fs in listOf(0.85f, 1f, 1.3f, 2f)) {
            val (pw, ph) = pictureSize(w.toFloat(), h.toFloat(), b.inYear)
            val ops = layoutBrief(b, formOf(w.toFloat(), h.toFloat()), pw, ph, fs, measure)
            val at = "${w}x$h font $fs ask ${b.askLearned != null} score ${b.score}"
            val texts = ops.filterIsInstance<Op.Text>()
            assertTrue(at, texts.isNotEmpty())
            texts.forEach {
                assertTrue("$at: $it", it.x >= -0.5f && it.x + it.width <= pw + 0.5f && it.baseline - it.size * 0.66f >= -0.5f && it.baseline <= ph + 0.5f)
                assertTrue("$at: $it", it.size >= 8.9f)
            }
            ops.filterIsInstance<Op.Fill>().forEach { assertTrue("$at: $it", it.x >= 0 && it.x + it.w <= pw + 0.5f && it.y >= -0.5f && it.y + it.h <= ph + 0.5f) }
            ops.filterIsInstance<Op.Icon>().forEach { assertTrue("$at: $it", it.x + it.size <= pw + 0.5f && it.y >= -2f && it.y + it.size <= ph + 2f) }
            for (i in texts.indices) for (j in 0 until i) {
                val a = texts[i]; val c = texts[j]
                val apart = a.x + a.width <= c.x + 0.5f || c.x + c.width <= a.x + 0.5f || a.baseline <= c.baseline - c.size * 0.6f || c.baseline <= a.baseline - a.size * 0.6f
                assertTrue("$at: $a over $c", apart)
            }
        }
    }

    @Test fun unknownIsNotZero() {
        val b = briefOf(DayData(date), null, Settings(), false, null)
        assertTrue(b.stats.all { it.value == "--" && it.fraction == null })
        assertEquals("No quests today", b.questText)
        assertTrue("Water unknown" in b.spoken())
        val ops = layoutBrief(b, Form.LARGE, 320f, 300f, 1f, measure)
        assertFalse(ops.any { it is Op.Text && it.text == "0" })
    }

    @Test fun ellipsisFits() {
        assertEquals("abcdef", ellipsize("abcdef", 6f) { it.length.toFloat() })
        assertEquals("ab...", ellipsize("abcdef", 5f) { it.length.toFloat() })
    }

    @Test fun picturesStayUnderTheLimit() {
        val sizes = listOf(380f to 700f, 800f to 300f)
        val s = pictureScale(sizes, 3.5f, 8_000_000)
        assertTrue(s < 1)
        assertTrue(sizes.sumOf { (w, h) -> (w * 3.5 * s) * (h * 3.5 * s) * 4 } <= 8_001_000)
        assertEquals(1f, pictureScale(listOf(300f to 100f), 2.75f, 8_000_000))
    }
}
