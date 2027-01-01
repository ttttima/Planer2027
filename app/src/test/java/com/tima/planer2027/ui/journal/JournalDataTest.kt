package com.tima.planer2027.ui.journal

import com.tima.planer2027.data.JournalEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class JournalDataTest {
    private val today = LocalDate.of(2027, 3, 31)
    private fun e(d: LocalDate, learned: String = "x", note: String = "") = JournalEntry(d, learned, note, null)
    private fun ago(vararg n: Long) = n.map { e(today.minusDays(it)) }

    @Test fun streakSurvivesUntilTodayIsOver() {
        assertEquals(3, learningStreak(ago(0, 1, 2, 4), today))
        assertEquals(2, learningStreak(ago(1, 2, 4), today))
        assertEquals(0, learningStreak(ago(2, 3), today))
        assertEquals(0, learningStreak(listOf(e(today, "", "only a note")), today))
    }

    @Test fun memoryPrefersAMonthAgoAlsoFromTheLongMonths() {
        // A month before 31 March is 28 February.
        val m = memoryOf(ago(0, 1, 2, 20) + e(LocalDate.of(2027, 2, 26)) + e(LocalDate.of(2027, 2, 28)), today)!!
        assertEquals(LocalDate.of(2027, 2, 28), m.entry.date)
        assertEquals(true, m.monthAgo)
    }

    @Test fun memoryPickNeedsEnoughOldEntriesAndChangesDaily() {
        assertNull(memoryOf(ago(0, 1, 8, 9, 10, 11), today))
        val many = ago(8, 9, 10, 11, 12)
        assertEquals(memoryOf(many, today), memoryOf(many + e(today, "new"), today))
        assertNotEquals(memoryOf(many, today), memoryOf(many, today.plusDays(1)))
    }

    @Test fun groupsByMonthNewestFirstAndNamesOtherYears() {
        val s = sections(listOf(e(LocalDate.of(2026, 3, 1)), e(LocalDate.of(2027, 3, 1)), e(LocalDate.of(2027, 3, 9))))
        assertEquals(listOf("March", "March 2026"), s.map { it.title })
        assertEquals(9, s[0].entries[0].date.dayOfMonth)
    }

    @Test fun searchesTextsAndDates() {
        val all = listOf(e(today, "Kotlin flows"), e(today.minusMonths(1), "", "Rust"))
        assertEquals(1, search(all, " FLOW ").size)
        assertEquals(1, search(all, "february").size)
        assertEquals(2, search(all, " ").size)
        assertEquals(listOf(0..1, 2..3), matches("aaaaa", "AA"))
        assertEquals(emptyList<IntRange>(), matches("abc", ""))
    }

    @Test fun savingNeverOverwritesAnEarlierText() {
        assertEquals("new", mergeLearned("", " new "))
        assertEquals("old\nnew", mergeLearned("old", "new"))
        assertEquals("same", mergeLearned("same", "same "))
    }
}
