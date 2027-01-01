package com.tima.planer2027.ui

import androidx.compose.runtime.mutableStateListOf
import java.time.LocalDate

sealed interface Dest {
    data object Today : Dest
    data object Year : Dest
    data object Journal : Dest
    data object Stats : Dest
    data object Settings : Dest
    data class Month(val month: Int) : Dest
    data class Day(val date: LocalDate) : Dest
    /** The 23:00 screen: the day's score and "what did you learn today?". */
    data class Results(val date: LocalDate) : Dest

    fun encode(): String = when (this) {
        Today -> "today"; Year -> "year"; Journal -> "journal"; Stats -> "stats"; Settings -> "settings"
        is Month -> "month:$month"; is Day -> "day:$date"; is Results -> "results:$date"
    }

    companion object {
        /** Not a stored value: it would be built while [Today] is still null. */
        val TABS get() = listOf(Today, Year, Journal, Stats, Settings)
        fun decode(s: String): Dest? = runCatching {
            val arg = s.substringAfter(':', "")
            when (s.substringBefore(':')) {
                "today" -> Today; "year" -> Year; "journal" -> Journal; "stats" -> Stats; "settings" -> Settings
                "month" -> Month(arg.toInt().coerceIn(1, 12)); "day" -> Day(LocalDate.parse(arg)); "results" -> Results(LocalDate.parse(arg))
                else -> null
            }
        }.getOrNull()
    }
}

/** The back stack. The first entry is always a tab. */
class Nav(start: List<Dest> = listOf(Dest.Today)) {
    val stack = mutableStateListOf<Dest>().apply { addAll(start) }
    val current: Dest get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1 || current != Dest.Today

    fun open(dest: Dest) {
        if (dest == current) return
        if (dest in Dest.TABS) stack.clear()
        stack.add(dest)
    }
    /** Swaps the current screen, e.g. previous/next day, so back does not walk through every day. */
    fun replace(dest: Dest) { stack[stack.lastIndex] = dest }
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else { stack.clear(); stack.add(Dest.Today) }
    }
}
