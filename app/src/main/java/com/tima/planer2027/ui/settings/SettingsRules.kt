package com.tima.planer2027.ui.settings

import com.tima.planer2027.Words
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Settings
import com.tima.planer2027.tr
import com.tima.planer2027.ui.litresText
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.numberText
import com.tima.planer2027.ui.pixel.Sprite

/** One stepper in "Goals", in onboarding and in settings. */
enum class GoalStep(
    private val en: String, private val pl: String, private val hintEn: String, private val hintPl: String, val icon: Sprite, val step: Int, val range: IntRange,
    val text: (Int) -> String, val get: (Settings) -> Int, val set: (Settings, Int) -> Settings,
) {
    SCREEN("Screen time", "Czas ekranu", "At most, per day", "Najwyżej, na dzień", Sprite.EYE, 15, 15..960, ::minutesText, { it.goals.screenMin }, { s, v -> s.copy(goals = s.goals.copy(screenMin = v)) }),
    OUTDOOR("Outdoors", "Na dworze", "At least, per day", "Co najmniej, na dzień", Sprite.TREE, 10, 10..720, ::minutesText, { it.goals.outdoorMin }, { s, v -> s.copy(goals = s.goals.copy(outdoorMin = v)) }),
    WATER("Water", "Woda", "Per day", "Na dzień", Sprite.POTION, 250, 250..8000, ::litresText, { it.goals.waterMl }, { s, v -> s.copy(goals = s.goals.copy(waterMl = v)) }),
    CUP("Your cup", "Twój kubek", "Added by one tap", "Na jedno dotknięcie", Sprite.POTION, 50, 50..1000, { "$it ml" }, { it.cupMl }, { s, v -> s.copy(cupMl = v) }),
    WORKOUT("Workout", "Trening", "Per day", "Na dzień", Sprite.SWORD, 5, 5..300, ::minutesText, { it.goals.workoutMin }, { s, v -> s.copy(goals = s.goals.copy(workoutMin = v)) }),
    STEPS("Steps", "Kroki", "Per day", "Na dzień", Sprite.BOOT, 500, 500..50_000, ::numberText, { it.goals.steps }, { s, v -> s.copy(goals = s.goals.copy(steps = v)) }),
    SLEEP("Sleep", "Sen", "Per night", "Na noc", Sprite.BED, 15, 180..840, ::minutesText, { it.goals.sleepMin }, { s, v -> s.copy(goals = s.goals.copy(sleepMin = v)) });

    val label get() = tr(en, pl)
    val hint get() = tr(hintEn, hintPl)

    fun move(s: Settings, up: Boolean): Settings = set(s, stepped(get(s), up, step, range))
}

/** The next multiple of [step] up or down, so a value off the grid snaps back onto it. */
fun stepped(value: Int, up: Boolean, step: Int, range: IntRange): Int {
    val next = if (up) (Math.floorDiv(value, step) + 1) * step else -(Math.floorDiv(-value, step) + 1) * step
    return next.coerceIn(range)
}

/** For clock steppers: 23 up is 0, and 0 down is the last step. */
fun steppedClock(value: Int, up: Boolean, step: Int, size: Int): Int {
    val last = (size - 1) / step * step
    val next = stepped(value, up, step, -step..size)
    return if (next >= size) 0 else if (next < 0) last else next
}

/** Whole percents that add up to exactly 100, or all 0 if nothing counts. */
fun shares(weights: Map<ScorePart, Int>): Map<ScorePart, Int> {
    val w = ScorePart.entries.associateWith { (weights[it] ?: it.defaultWeight).coerceAtLeast(0) }
    val sum = w.values.sum()
    if (sum == 0) return w
    val floors = w.mapValues { it.value * 100 / sum }
    val extra = ScorePart.entries.sortedByDescending { w.getValue(it) * 100 % sum }.take(100 - floors.values.sum())
    return floors.mapValues { (p, v) -> if (p in extra) v + 1 else v }
}

val DAY_NAMES get() = if (Words.polish) listOf("Pn", "Wt", "Śr", "Cz", "Pt", "Sb", "Nd") else listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** [mask] as in Habit.daysMask. */
fun daysText(mask: Int): String = when (mask and 127) {
    0 -> tr("No days", "Brak")
    127 -> tr("Every day", "Codziennie")
    31 -> tr("Weekdays", "Pn-Pt")
    96 -> tr("Weekends", "Weekendy")
    else -> DAY_NAMES.filterIndexed { i, _ -> mask shr i and 1 == 1 }.joinToString(", ")
}

fun clockText(hour: Int, minute: Int): String = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

/** What a habit icon shows, for screen readers. The stored names are older than the pictures. */
fun iconName(s: Sprite): String = when (s) {
    Sprite.SWORD -> tr("dumbbell", "hantle")
    Sprite.BOOK -> tr("notebook", "zeszyt")
    Sprite.POTION -> tr("water drop", "kropla wody")
    Sprite.BOOT -> tr("running shoe", "but do biegania")
    Sprite.QUILL -> tr("pencil", "ołówek")
    Sprite.SHIELD -> tr("badge", "odznaka")
    Sprite.CROWN -> tr("trophy", "puchar")
    Sprite.KEY -> tr("download", "pobieranie")
    Sprite.CANDLE -> tr("light bulb", "żarówka")
    Sprite.RAVEN -> tr("bird", "ptak")
    Sprite.GEM -> tr("sparkle", "iskierka")
    Sprite.SKULL -> tr("flag", "flaga")
    Sprite.FLAME -> tr("flame", "płomień")
    Sprite.TREE -> tr("tree", "drzewo")
    Sprite.BED -> tr("bed", "łóżko")
    Sprite.HEART -> tr("heart", "serce")
    Sprite.STAR -> tr("star", "gwiazda")
    Sprite.CAT -> tr("cat", "kot")
    else -> s.name.lowercase()
}

/** [name] and [icon] of habits offered at the start. */
data class StarterHabit(val name: String, val icon: Sprite)
val STARTER_HABITS get() = listOf(
    StarterHabit(tr("Read 10 pages", "10 stron książki"), Sprite.BOOK),
    StarterHabit(tr("Stretch", "Rozciąganie"), Sprite.SHIELD),
    StarterHabit(tr("Take a walk", "Spacer"), Sprite.BOOT),
    StarterHabit(tr("No phone in bed", "Bez telefonu w łóżku"), Sprite.BED),
    StarterHabit(tr("Meditate", "Medytacja"), Sprite.CANDLE),
    StarterHabit(tr("Write a few lines", "Kilka zdań na papierze"), Sprite.QUILL),
    StarterHabit(tr("Tidy one thing", "Jedna rzecz posprzątana"), Sprite.STAR),
    StarterHabit(tr("Eat something green", "Coś zielonego do jedzenia"), Sprite.TREE),
)
