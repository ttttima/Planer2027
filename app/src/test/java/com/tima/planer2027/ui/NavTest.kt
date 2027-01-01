package com.tima.planer2027.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class NavTest {
    @Test fun tabsAreNeverNull() {
        val first: Dest = Dest.Today // Initialises Today before the companion, as the app does.
        assertEquals(listOf(first, Dest.Year, Dest.Journal, Dest.Stats, Dest.Settings), Dest.TABS)
    }
    @Test fun destinationsSurviveEncoding() =
        (Dest.TABS + Dest.Month(3) + Dest.Day(LocalDate.of(2027, 2, 3)) + Dest.Results(LocalDate.of(2027, 12, 31))).forEach { assertEquals(it, Dest.decode(it.encode())) }
}
