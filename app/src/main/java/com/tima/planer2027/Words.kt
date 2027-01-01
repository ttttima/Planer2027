package com.tima.planer2027

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Languages to choose from. Names are stored: never rename one. */
enum class Lang(val label: String, val locale: Locale) {
    ENGLISH("English", Locale.ENGLISH),
    POLISH("Polski", Locale.forLanguageTag("pl-PL"));

    companion object {
        /** The language for a stored [name]; without one, Polish on a Polish phone and else English. */
        fun of(name: String?): Lang = entries.firstOrNull { it.name == name } ?: if (Locale.getDefault().language == "pl") POLISH else ENGLISH
    }
}

/** The language of everything the app says. Texts are written in both, next to each other: `tr("Water", "Woda")`. */
object Words {
    /** Set from the settings by PlanerApp. Never keep a text in a top-level val: it would stay in the old language. */
    var lang by mutableStateOf(Lang.ENGLISH)
    val polish get() = lang == Lang.POLISH
    val locale get() = lang.locale
}

fun tr(english: String, polish: String): String = if (Words.polish) polish else english

/** The Polish form for [n]: 1 zadanie, 2 zadania, 5 zadań. Without the number itself. */
fun forms(n: Int, one: String, few: String, many: String): String {
    val k = kotlin.math.abs(n)
    return if (k == 1) one else if (k % 10 in 2..4 && k % 100 !in 12..14) few else many
}
