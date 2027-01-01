package com.tima.planer2027.track

import android.content.Context
import androidx.core.content.edit
import com.tima.planer2027.planer
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.hypot

internal data class TrailPoint(val time: Long, val lat: Double, val lon: Double, val accuracy: Float)

/** All that is left of a day's trail. [homeMin] is null without a home, [places]: where you stayed a while, home included. */
data class TrailStats(val metres: Int, val homeMin: Int?, val places: Int)

/** Metres between two points. Flat enough for one day's ways. */
internal fun metresBetween(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Float {
    val north = (bLat - aLat) * 111_320
    val east = (((bLon - aLon + 540) % 360) - 180) * 111_320 * cos(Math.toRadians((aLat + bLat) / 2))
    return hypot(north, east).toFloat()
}

/** Longer silence says nothing about where the time was spent. */
private const val TRAIL_GAP_MS = 30 * MINUTE_MS
private const val STAY_MS = 15 * MINUTE_MS
private const val PLACE_M = 150f

/** [points] of one day, oldest first. */
internal fun trailStats(points: List<TrailPoint>, home: Home?): TrailStats {
    var metres = 0f
    var from = points.firstOrNull() ?: return TrailStats(0, home?.let { 0 }, 0)
    // A lying phone jumps around by its accuracy: only a clear move counts, and then from the last clear place.
    for (p in points) {
        val d = metresBetween(from.lat, from.lon, p.lat, p.lon)
        if (d > maxOf(50f, from.accuracy + p.accuracy)) { metres += d; from = p }
    }

    val homeMs = home?.let { h ->
        fun TrailPoint.isHome() = atHome(metresBetween(h.lat, h.lon, lat, lon), accuracy)
        points.zipWithNext().sumOf { (a, b) ->
            val gap = (b.time - a.time).coerceIn(0, TRAIL_GAP_MS)
            if (a.isHome() && b.isHome()) gap else if (a.isHome() || b.isHome()) gap / 2 else 0L
        }
    }

    val places = ArrayList<TrailPoint>()
    var start = points.first(); var last = start
    fun TrailPoint.near(o: TrailPoint) = metresBetween(lat, lon, o.lat, o.lon) <= PLACE_M + minOf(accuracy, 100f)
    fun close() { if (last.time - start.time >= STAY_MS && places.none { start.near(it) }) places += start }
    for (p in points) if (p.near(start)) last = p else { close(); start = p; last = p }
    close()
    return TrailStats(metres.toInt(), homeMs?.let { (it / MINUTE_MS).toInt() }, places.size)
}

/**
 * Where the phone was today, kept until the day results are out. Then the points are deleted, and only [TrailStats] stay.
 * The file is in a folder that no backup and no move to a new phone includes.
 */
internal object Trail {
    private const val CLOSED = "closed"

    private fun file(context: Context) = File(context.noBackupFilesDir, "trail")
    private fun prefs(context: Context) = context.getSharedPreferences("trail", Context.MODE_PRIVATE)
    private fun home(context: Context) = context.planer.settings.settings.value.home

    @Synchronized
    fun last(context: Context): TrailPoint? = read(context).lastOrNull()

    @Synchronized
    fun add(context: Context, p: TrailPoint) {
        val day = dayOf(p.time, ZoneId.systemDefault())
        finish(context, day.minusDays(1))
        // The results of today are out: nothing more is recorded until midnight.
        if (day.toEpochDay() <= prefs(context).getLong(CLOSED, Long.MIN_VALUE)) return
        file(context).appendText("${p.time},${p.lat},${p.lon},${p.accuracy}\n")
    }

    /** The results of [day] are out, or it is over: keeps its numbers and deletes every point up to its end. */
    @Synchronized
    fun finish(context: Context, day: LocalDate) {
        val zone = ZoneId.systemDefault()
        val (old, rest) = read(context).partition { dayOf(it.time, zone) <= day }
        if (day.toEpochDay() > prefs(context).getLong(CLOSED, Long.MIN_VALUE)) prefs(context).edit(commit = true) { putLong(CLOSED, day.toEpochDay()) }
        if (old.isEmpty()) return
        prefs(context).edit(commit = true) {
            old.groupBy { dayOf(it.time, zone) }.forEach { (d, points) ->
                val s = trailStats(points, home(context))
                putString(d.toString(), "${s.metres},${s.homeMin ?: ""},${s.places}")
            }
        }
        erase(context)
        if (rest.isNotEmpty()) file(context).writeText(rest.joinToString("") { "${it.time},${it.lat},${it.lon},${it.accuracy}\n" })
    }

    /** Deletes all points without keeping anything of them. */
    @Synchronized
    fun erase(context: Context) { file(context).delete() }

    /** The kept numbers of [day], or those so far; null if nothing was recorded. */
    @Synchronized
    fun stats(context: Context, day: LocalDate): TrailStats? {
        prefs(context).getString(day.toString(), null)?.split(',')?.let { (m, h, p) -> return TrailStats(m.toInt(), h.toIntOrNull(), p.toInt()) }
        val zone = ZoneId.systemDefault()
        return read(context).filter { dayOf(it.time, zone) == day }.takeIf { it.isNotEmpty() }?.let { trailStats(it, home(context)) }
    }

    /** A line cut off by an empty battery is left out. */
    private fun read(context: Context): List<TrailPoint> = file(context).takeIf { it.exists() }?.readLines().orEmpty().mapNotNull { line ->
        val f = line.split(',')
        if (f.size != 4) null else TrailPoint(f[0].toLongOrNull() ?: return@mapNotNull null, f[1].toDoubleOrNull() ?: return@mapNotNull null, f[2].toDoubleOrNull() ?: return@mapNotNull null, f[3].toFloatOrNull() ?: return@mapNotNull null)
    }
}
