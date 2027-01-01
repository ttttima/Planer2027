package com.tima.planer2027.ui.settings

import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Settings
import com.tima.planer2027.ui.pixel.Sprite
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class SettingsRulesTest {
    @Test fun steppersSnapAndStop() {
        assertEquals(195, stepped(180, true, 15, 15..960))
        assertEquals(180, stepped(187, false, 15, 15..960))
        assertEquals(195, stepped(187, true, 15, 15..960))
        assertEquals(15, stepped(15, false, 15, 15..960))
        assertEquals(960, stepped(960, true, 15, 15..960))
    }

    @Test fun clockWraps() {
        assertEquals(0, steppedClock(23, true, 1, 24))
        assertEquals(23, steppedClock(0, false, 1, 24))
        assertEquals(0, steppedClock(55, true, 5, 60))
        assertEquals(55, steppedClock(0, false, 5, 60))
        assertEquals(0, steppedClock(3, false, 5, 60))
        assertEquals(0, steppedClock(58, true, 5, 60))
    }

    @Test fun sharesAddUpTo100() {
        assertEquals(ScorePart.entries.associateWith { it.defaultWeight }, shares(Settings().weights))
        val thirds = shares(ScorePart.entries.associateWith { if (it.ordinal < 3) 5 else 0 })
        assertEquals(100, thirds.values.sum())
        assertEquals(listOf(34, 33, 33, 0), thirds.values.take(4))
        assertEquals(0, shares(ScorePart.entries.associateWith { 0 }).values.sum())
    }

    @Test fun everyGoalWritesWhatItReads() = GoalStep.entries.forEach { g ->
        val up = g.move(Settings(), true)
        assertEquals(g.get(Settings()) + g.step, g.get(up))
        assertEquals(Settings(), g.move(up, false))
    }

    @Test fun daysInWords() {
        assertEquals("Every day", daysText(127))
        assertEquals("Mon, Wed, Sun", daysText(0b1000101))
        assertEquals("Weekends", daysText(0b1100000))
    }

    @Test fun iconsAreNamedAfterTheirPicture() {
        val names = Sprite.HABIT_ICONS.map(::iconName)
        assertEquals(names.size, names.toSet().size)
        assertEquals(emptyList<String>(), names.filter { it in setOf("sword", "potion", "quill", "shield", "crown", "candle", "raven", "skull", "gem") })
    }

    @Test fun licenceIsTheOneOfTheFont() {
        fun words(s: String) = s.split(Regex("\\s+")).filter { w -> w.any { it != '-' } }
        assertEquals(words(File("../licenses/Inter-OFL.txt").readText()), words(FONT_LICENCE))
    }
}
