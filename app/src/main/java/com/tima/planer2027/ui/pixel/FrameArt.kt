package com.tima.planer2027.ui.pixel

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sqrt

/** How many of [count] segments are lit: none only at 0, all only at 1, so a bar never lies at its ends. */
internal fun litSegments(count: Int, fraction: Float?): Int = when {
    fraction == null || fraction.isNaN() || fraction <= 0f || count <= 0 -> 0
    fraction >= 1f -> count
    else -> (fraction * count).toInt().coerceIn(1, (count - 1).coerceAtLeast(1))
}

/** The stepped, bevelled frame behind every component, as plain rectangles. Free of Android classes. */
internal object FrameArt {
    /** [u] is an art pixel. [cut] 1 or 2 steps off each corner. [light] is the top left bevel, [shade] the bottom right one. */
    fun draw(w: Int, h: Int, u: Int, cut: Int, fill: Int, edge: Int, light: Int, shade: Int, rect: (x: Int, y: Int, w: Int, h: Int, color: Int) -> Unit) {
        fun r(x: Int, y: Int, rw: Int, rh: Int, c: Int) { if (rw > 0 && rh > 0) rect(x, y, rw, rh, c) }
        for (i in 0..cut) r(i * u, (cut - i) * u, w - 2 * i * u, h - 2 * (cut - i) * u, edge)
        for (i in 1..cut) r(i * u, (cut + 1 - i) * u, w - 2 * i * u, h - 2 * (cut + 1 - i) * u, fill)
        r(cut * u, h - 2 * u, w - 2 * cut * u, u, shade)
        r(w - 2 * u, cut * u, u, h - 2 * cut * u, shade)
        r(cut * u, u, w - 2 * cut * u, u, light)
        r(u, cut * u, u, h - 2 * cut * u, light)
    }
}

/** The score emblem: a shield in a ring of runes with a plate for the rank, [SIZE] x [SIZE] art pixels. */
internal object EmblemArt {
    const val SIZE = 64
    private const val SEGMENTS = 20
    /** The ring is open at the bottom, where the rank plate sits. */
    private const val SWEEP = 284f

    /** [score] null: no data, the ring stays dark and the plate is missing. [color] lights the ring and the plate. */
    fun render(score: Int?, color: Int): IntArray {
        val out = IntArray(SIZE * SIZE)
        fun set(x: Int, y: Int, c: Int) { if (x in 0 until SIZE && y in 0 until SIZE) out[y * SIZE + x] = c }
        val lit = litSegments(SEGMENTS, score?.div(100f))
        val bright = mix(color, WHITE, 0.45f); val dark = mix(color, DUSK, 0.5f)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val dx = x - 31.5f; val dy = y - 31.5f; val d = sqrt(dx * dx + dy * dy)
            if (d > 31.6f) continue
            if (d > 30.6f || d in 24.4f..25.4f) { set(x, y, if (d > 30.6f) INK else EDGE); continue }
            if (d <= 24.4f) { set(x, y, if ((x + y) % 2 == 0 && d > 21) NIGHT_LIT else NIGHT); continue }
            // Clockwise from the lower left end of the opening.
            val deg = ((atan2(dx, -dy) * 180f / PI.toFloat()) + SWEEP / 2 + 360f) % 360f
            if (deg > SWEEP) { set(x, y, INK); continue }
            val pos = deg / SWEEP * SEGMENTS
            val inSeg = (pos - pos.toInt()) * SWEEP / SEGMENTS * PI.toFloat() / 180f * d
            set(x, y, when {
                inSeg < 1.1f -> INK
                pos.toInt() < lit -> if (d > 29.2f) bright else if (d < 26.9f) dark else color
                else -> if (d > 29.2f) SLOT_LIT else SLOT
            })
        }
        // The shield, as half widths from its top row.
        for ((i, half) in SHIELD.withIndex()) for (x in 32 - half until 32 + half) {
            val y = 13 + i
            val rim = i == 0 || x == 32 - half || x == 31 + half || half - 1 >= (SHIELD.getOrElse(i + 1) { 0 }) && (x < 32 - SHIELD.getOrElse(i + 1) { 0 } || x >= 32 + SHIELD.getOrElse(i + 1) { 0 })
            val inner = !rim && (i == 1 || x == 33 - half || x == 30 + half)
            set(x, y, if (rim) (if (score == null) EDGE else if (x < 32) color else dark) else if (inner) (if (x < 32) STEEL else INK) else if (x < 32) PLATE_LIT else PLATE)
        }
        if (score == null) return out
        // Crown points above the shield and the rank plate with ribbon tails below.
        for ((x, y) in listOf(31 to 9, 32 to 9, 30 to 10, 31 to 10, 32 to 10, 33 to 10, 31 to 11, 32 to 11)) set(x, y, if (x < 32) bright else color)
        for (y in 46..58) for (x in 15..48) {
            val body = x in 21..42 && y in 46..57; val tail = (x < 21 || x > 42) && y in 50..58 && !(y == 54 && (x == 15 || x == 48))
            if (!body && !tail) continue
            val corner = (x == 21 || x == 42) && (y == 46 || y == 57)
            if (corner) continue
            set(x, y, when {
                tail -> if (y == 50 || y == 58 || x == 15 || x == 48 || x == 20 || x == 43) INK else dark
                x == 21 || x == 42 || y == 46 || y == 57 -> INK
                y == 47 || x == 22 -> bright
                y == 56 || x == 41 -> dark
                else -> color
            })
        }
        return out
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        fun f(s: Int): Int = ((a shr s and 255) * (1 - t) + (b shr s and 255) * t).toInt() shl s
        return (0xFF shl 24) or f(16) or f(8) or f(0)
    }

    private val SHIELD = intArrayOf(19, 20, 20, 20, 20, 20, 20, 20, 20, 20, 20, 20, 20, 20, 20, 20, 20, 19, 19, 19, 18, 18, 17, 17, 16, 15, 14, 13, 12, 11, 9, 7, 5, 3, 1)
    private const val INK = SpriteArt.INK
    private val DUSK = rgb(0x2E0F3C)
    private val WHITE = rgb(0xFFFFFF)
    private val EDGE = rgb(0x4B3285)
    private val NIGHT = rgb(0x120A26)
    private val NIGHT_LIT = rgb(0x1F1340)
    private val SLOT = rgb(0x2A1B4D)
    private val SLOT_LIT = rgb(0x3A2768)
    private val STEEL = rgb(0x4B3285)
    private val PLATE = rgb(0x1A1033)
    private val PLATE_LIT = rgb(0x21153F)
}
