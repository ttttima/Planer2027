package com.tima.planer2027.ui

import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** 95 -> "1h 35m", 40 -> "40m". */
fun minutesText(min: Int): String = if (min < 60) "${min}m" else if (min % 60 == 0) "${min / 60}h" else "${min / 60}h ${min % 60}m"
/** 1750 -> "1.75 L". */
fun litresText(ml: Int): String = String.format(Locale.US, "%.2f", ml / 1000f).trimEnd('0').trimEnd('.') + " L"
fun numberText(n: Int): String = String.format(Locale.US, "%,d", n)
fun monthName(month: Int): String = Month.of(month).getDisplayName(TextStyle.FULL, Locale.ENGLISH)
fun dateText(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))
fun shortDate(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))

/** "850 m", "4.2 km". */
fun kmText(metres: Int): String = if (metres < 1000) "$metres m" else String.format(java.util.Locale.US, "%.1f", metres / 1000f).removeSuffix(".0") + " km"

/** The time of day, in the way the phone shows it. */
fun clockText(context: android.content.Context, millis: Long): String = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(millis))
