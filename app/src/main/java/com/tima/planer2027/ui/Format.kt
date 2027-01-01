package com.tima.planer2027.ui

import com.tima.planer2027.Words
import com.tima.planer2027.tr
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** 95 -> "1h 35m", 40 -> "40m". */
fun minutesText(min: Int): String = if (min < 60) "${min}m" else if (min % 60 == 0) "${min / 60}h" else "${min / 60}h ${min % 60}m"
/** 1750 -> "1.75 L". */
fun litresText(ml: Int): String = String.format(Locale.US, "%.2f", ml / 1000f).trimEnd('0').trimEnd('.').comma() + tr(" L", " l")
/** "8,000", Polish "8 000" that never breaks. */
fun numberText(n: Int): String = String.format(Locale.US, "%,d", n).let { if (Words.polish) it.replace(',', '\u00A0') else it }
/** A decimal point becomes a comma in Polish. */
fun String.comma(): String = if (Words.polish) replace('.', ',') else this
fun monthName(month: Int): String = Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, Words.locale).capital()
fun dateText(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Words.locale)).capital()
/** Polish writes days and months small; at the start of a line they are big. */
fun String.capital(): String = replaceFirstChar { it.uppercase(Words.locale) }
fun shortDate(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEE d MMM", Words.locale)).plain()
/** Some phones write Polish short names with a dot: "pt. 1 sty". */
fun String.plain(): String = replace(".", "")

/** "850 m", "4.2 km". */
fun kmText(metres: Int): String = if (metres < 1000) "$metres m" else String.format(java.util.Locale.US, "%.1f", metres / 1000f).removeSuffix(".0").comma() + " km"

/** The time of day, in the way the phone shows it. */
fun clockText(context: android.content.Context, millis: Long): String = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(millis))
