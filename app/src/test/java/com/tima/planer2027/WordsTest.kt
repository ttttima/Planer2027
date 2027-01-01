package com.tima.planer2027

import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.litresText
import com.tima.planer2027.ui.monthName
import com.tima.planer2027.ui.numberText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class WordsTest {
    @After fun english() { Words.lang = Lang.ENGLISH }

    @Test fun `a stored language wins`() {
        assertEquals(Lang.POLISH, Lang.of("POLISH"))
        assertEquals(Lang.ENGLISH, Lang.of("ENGLISH"))
    }

    @Test fun `polish counts`() {
        fun f(n: Int) = forms(n, "zadanie", "zadania", "zadań")
        assertEquals(
            listOf("zadań", "zadanie", "zadania", "zadania", "zadań", "zadań", "zadań", "zadań", "zadania", "zadań"),
            listOf(0, 1, 2, 4, 5, 12, 14, 21, 22, 112).map(::f),
        )
    }

    @Test fun `polish dates and numbers`() {
        Words.lang = Lang.POLISH
        assertEquals("Piątek, 1 stycznia", dateText(LocalDate.of(2027, 1, 1)))
        assertEquals("Styczeń", monthName(1))
        assertEquals("1,75 l", litresText(1750))
        assertEquals("8\u00A0000", numberText(8000))
    }
}
