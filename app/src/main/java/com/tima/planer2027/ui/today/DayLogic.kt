package com.tima.planer2027.ui.today

import com.tima.planer2027.Words
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.DayScore
import com.tima.planer2027.data.Goals
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.PLAN_YEAR
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Settings
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.tr
import com.tima.planer2027.track.Access
import com.tima.planer2027.ui.comma
import com.tima.planer2027.ui.litresText
import com.tima.planer2027.ui.minutesText
import com.tima.planer2027.ui.numberText
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

// Everything here is plain Kotlin, so it can be unit tested.

// ---- dates ----
fun clampToYear(d: LocalDate): LocalDate = d.coerceIn(YEAR_START, YEAR_END)

/** "Day 1 of 365" and how much of the year is behind, 0..1. */
fun yearProgress(today: LocalDate): Pair<String, Float> = when {
    today < YEAR_START -> when (val n = ChronoUnit.DAYS.between(today, YEAR_START)) {
        1L -> tr("$PLAN_YEAR begins tomorrow", "Rok $PLAN_YEAR zaczyna się jutro")
        else -> tr("$PLAN_YEAR begins in $n days", "Rok $PLAN_YEAR zaczyna się za $n dni")
    } to 0f
    today > YEAR_END -> tr("$PLAN_YEAR is complete", "Rok $PLAN_YEAR dobiegł końca") to 1f
    else -> tr("Day ${today.dayOfYear} of ${YEAR_END.dayOfYear}", "Dzień ${today.dayOfYear} z ${YEAR_END.dayOfYear}") to today.dayOfYear.toFloat() / YEAR_END.dayOfYear
}

fun relativeDay(date: LocalDate, today: LocalDate): String = when (val n = ChronoUnit.DAYS.between(today, date)) {
    0L -> tr("Today", "Dziś")
    1L -> tr("Tomorrow", "Jutro")
    -1L -> tr("Yesterday", "Wczoraj")
    else -> if (n > 0) tr("In $n days", "Za $n dni") else tr("${-n} days ago", "${-n} dni temu")
}

/** The day after [date] if the planner can show it: inside the year, or as "today" when tomorrow comes. */
fun nextPlanDay(date: LocalDate, today: LocalDate): LocalDate? =
    date.plusDays(1).takeIf { it in YEAR_START..YEAR_END || it <= today.plusDays(1) }

// ---- trackers ----
enum class TrackerState { ON, OFF, UNSUPPORTED }

/** Whether anything fills in [metric] by itself right now. */
fun trackerState(metric: Metric, settings: Settings, has: (Access) -> Boolean, supported: (Access) -> Boolean): TrackerState {
    // Each source, and whether it is switched on in settings.
    val health = Access.HEALTH_CONNECT to settings.useHealthConnect
    val sources = when (metric) {
        Metric.SCREEN_MIN, Metric.UNLOCKS -> listOf(Access.USAGE to true)
        Metric.OUTDOOR_MIN -> listOf(Access.LOCATION to settings.trackOutdoors)
        Metric.STEPS -> listOf(Access.STEPS to true, health)
        Metric.SLEEP_MIN -> listOf(Access.USAGE to true, health)
        Metric.DISTANCE_M, Metric.CALORIES -> listOf(health)
        Metric.WATER_ML, Metric.WORKOUT_MIN, Metric.MOOD -> return TrackerState.ON
    }.filter { supported(it.first) }
    return when {
        sources.isEmpty() -> TrackerState.UNSUPPORTED
        sources.any { (access, on) -> on && has(access) } -> TrackerState.ON
        else -> TrackerState.OFF
    }
}

// ---- values ----
val Metric.label: String get() = when (this) {
    Metric.SCREEN_MIN -> tr("Screen time", "Czas ekranu")
    Metric.UNLOCKS -> tr("Unlocks", "Odblokowania")
    Metric.STEPS -> tr("Steps", "Kroki")
    Metric.OUTDOOR_MIN -> tr("Outdoors", "Na dworze")
    Metric.WATER_ML -> tr("Water", "Woda")
    Metric.SLEEP_MIN -> tr("Sleep", "Sen")
    Metric.WORKOUT_MIN -> tr("Workout", "Trening")
    Metric.DISTANCE_M -> tr("Distance", "Dystans")
    Metric.CALORIES -> tr("Calories", "Kalorie")
    Metric.MOOD -> tr("Mood", "Nastrój")
}

val Metric.isDuration: Boolean get() = this == Metric.SCREEN_MIN || this == Metric.OUTDOOR_MIN || this == Metric.SLEEP_MIN || this == Metric.WORKOUT_MIN

/** The largest value a day can plausibly hold; more is a typo. */
val Metric.maxValue: Int get() = when (this) {
    Metric.SCREEN_MIN, Metric.OUTDOOR_MIN, Metric.SLEEP_MIN, Metric.WORKOUT_MIN -> 24 * 60
    Metric.UNLOCKS -> 5_000
    Metric.STEPS -> 200_000
    Metric.WATER_ML -> 20_000
    Metric.DISTANCE_M -> 1_000_000
    Metric.CALORIES -> 20_000
    Metric.MOOD -> 5
}

fun metricText(m: Metric, value: Int?): String = when {
    value == null -> "--"
    m.isDuration -> minutesText(value)
    m == Metric.WATER_ML -> litresText(value)
    m == Metric.DISTANCE_M -> if (value < 1000) "$value m" else String.format(Locale.US, "%.1f", value / 1000f).removeSuffix(".0").comma() + " km"
    m == Metric.CALORIES -> "${numberText(value)} kcal"
    else -> numberText(value)
}

/** Two fields, hours and minutes; an empty one is 0. null if both are empty or it is more than a day. */
fun parseDuration(hours: String, minutes: String): Int? {
    if (hours.isBlank() && minutes.isBlank()) return null
    val h = if (hours.isBlank()) 0 else hours.trim().toIntOrNull() ?: return null
    val m = if (minutes.isBlank()) 0 else minutes.trim().toIntOrNull() ?: return null
    return (h * 60L + m).takeIf { h >= 0 && m >= 0 && it <= 24 * 60 }?.toInt()
}

/** What was typed for a metric that is not a duration. Distance is typed in km, with a comma or a dot. */
fun parseAmount(m: Metric, text: String): Int? {
    val n = if (m == Metric.DISTANCE_M) text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it <= m.maxValue }?.let { (it * 1000).roundToInt() }
    else text.trim().toIntOrNull()
    return n?.takeIf { it in 0..m.maxValue }
}

/** The text [parseAmount] reads back as [value]. */
fun amountInput(m: Metric, value: Int?): String = when {
    value == null -> ""
    m == Metric.DISTANCE_M -> value.toBigDecimal().movePointLeft(3).stripTrailingZeros().toPlainString().comma()
    else -> value.toString()
}

// ---- score ----
/** "1h 35m / max 3h": what the part is measured from. */
fun partText(part: ScorePart, day: DayData, g: Goals): String {
    fun of(m: Metric, goal: Int, none: String = tr("No data", "Brak danych")) = "${day[m]?.let { metricText(m, it) } ?: none} / ${metricText(m, goal)}"
    return when (part) {
        ScorePart.SCREEN -> "${day[Metric.SCREEN_MIN]?.let(::minutesText) ?: tr("No data", "Brak danych")} / ${tr("max", "maks.")} ${minutesText(g.screenMin)}"
        ScorePart.OUTDOOR -> of(Metric.OUTDOOR_MIN, g.outdoorMin)
        ScorePart.WATER -> of(Metric.WATER_ML, g.waterMl, tr("Nothing entered", "Nic nie wpisano"))
        ScorePart.WORKOUT -> of(Metric.WORKOUT_MIN, g.workoutMin, tr("Nothing entered", "Nic nie wpisano"))
        ScorePart.STEPS -> of(Metric.STEPS, g.steps)
        ScorePart.SLEEP -> of(Metric.SLEEP_MIN, g.sleepMin)
        ScorePart.TASKS -> if (day.tasks.isEmpty()) tr("No tasks", "Brak zadań")
            else tr("${day.tasks.count { it.done }} / ${day.tasks.size} done", "Gotowe: ${day.tasks.count { it.done }} / ${day.tasks.size}")
        ScorePart.HABITS -> if (day.habits.isEmpty()) tr("None due", "Brak na ten dzień")
            else tr("${day.habits.count { it.done }} / ${day.habits.size} done", "Gotowe: ${day.habits.count { it.done }} / ${day.habits.size}")
        ScorePart.LEARNED -> if (day.learned.isBlank()) tr("Nothing written", "Nic nie zapisano") else tr("Written down", "Zapisane")
    }
}

fun pointsText(points: Float): String = String.format(Locale.US, "%.1f", points).removeSuffix(".0").comma()

/** How the points become the total: parts without data leave both sides of the sum. */
fun scoreSum(score: DayScore): String? {
    val total = score.total ?: return null
    val counted = score.parts.filter { it.fraction != null && it.weight > 0 }
    val got = pointsText(counted.sumOf { it.points.toDouble() }.toFloat()); val most = counted.sumOf { it.weight }
    return tr("$got of $most points = $total", "$got z $most ${if (most == 1) "punktu" else "punktów"} = $total")
}

/** Average of the 7 days before [date]; days without a score are left out. */
fun averageBefore(date: LocalDate, scores: Map<LocalDate, Int>): Int? =
    (1L..7L).mapNotNull { scores[date.minusDays(it)] }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()

fun differenceText(score: Int?, other: Int?): String? {
    if (score == null || other == null) return null
    val d = score - other
    return if (d > 0) "+$d" else if (d < 0) "$d" else tr("Even", "Równo")
}

private val LINES get() = mapOf(
    "S" to listOf(tr("One of your best days. Enjoy it.", "Jeden z Twoich najlepszych dni. Ciesz się nim."), tr("Almost everything went right today.", "Prawie wszystko się dziś udało.")),
    "A" to listOf(tr("A great day, and you earned it.", "Świetny dzień, w pełni zasłużony."), tr("You took good care of today.", "To był dobrze zadbany dzień.")),
    "B" to listOf(tr("A good, steady day.", "Dobry, spokojny dzień."), tr("More went right than wrong today.", "Więcej się dziś udało niż nie.")),
    "C" to listOf(tr("A fair day. A little more tomorrow.", "Niezły dzień. Jutro trochę więcej."), tr("Halfway there, and that counts.", "Połowa drogi, a to się liczy.")),
    "D" to listOf(tr("A slow day. Rest, then try again.", "Wolniejszy dzień. Odpocznij i spróbuj znowu."), tr("Not every day is easy. Tomorrow is new.", "Nie każdy dzień jest łatwy. Jutro będzie nowy.")),
    "F" to listOf(tr("A rough day. Be kind to yourself.", "Ciężki dzień. Daj sobie trochę luzu."), tr("Let this one go and rest well.", "Odpuść ten dzień i dobrze odpocznij.")),
)

/** A short line for the day. The same day always gets the same one. */
fun rankLine(rank: String, date: LocalDate): String = LINES.getValue(rank).let { it[date.dayOfYear % it.size] }

/** "Great day". The Polish rank names are adverbs and do not fit in front of "dzień". */
fun rankDay(rank: String, name: String): String = tr(
    "$name day",
    when (rank) { "S" -> "Wybitny"; "A" -> "Świetny"; "B" -> "Dobry"; "C" -> "Niezły"; "D" -> "Słaby"; else -> "Ciężki" } + " dzień",
)

// ---- habits ----
val WEEKDAYS get() = if (Words.polish) listOf("Pn", "Wt", "Śr", "Cz", "Pt", "Sb", "Nd") else listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
fun daysText(mask: Int): String = when (mask and 127) {
    127 -> tr("Every day", "Codziennie")
    31 -> tr("Weekdays", "Pn-Pt")
    96 -> tr("Weekends", "Weekendy")
    0 -> tr("Never", "Nigdy")
    else -> WEEKDAYS.filterIndexed { i, _ -> mask shr i and 1 == 1 }.joinToString(" ")
}

// ---- text that saves itself ----
/**
 * A text field's content between typing and the database. What the user typed is never replaced by an
 * older value coming back from storage, while a change from elsewhere (the notification reply) still shows.
 */
data class Draft(val text: String, val dirty: Boolean = false, private val sent: List<String> = emptyList()) {
    fun typed(t: String) = if (t == text) this else copy(text = t, dirty = true)
    /** [text] is on its way to the database. */
    fun saving() = copy(dirty = false, sent = sent + text)
    fun stored(s: String): Draft {
        val own = sent.lastIndexOf(s)
        return when {
            own >= 0 -> copy(sent = sent.drop(own + 1))
            dirty -> this
            else -> Draft(s)
        }
    }
}
