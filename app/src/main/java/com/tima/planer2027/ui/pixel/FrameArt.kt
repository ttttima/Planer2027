package com.tima.planer2027.ui.pixel

import kotlin.math.sqrt

/** How many of [count] segments are lit: none only at 0, all only at 1, so a bar never lies at its ends. */
internal fun litSegments(count: Int, fraction: Float?): Int = when {
    fraction == null || fraction.isNaN() || fraction <= 0f || count <= 0 -> 0
    fraction >= 1f -> count
    else -> (fraction * count).toInt().coerceIn(1, (count - 1).coerceAtLeast(1))
}

/** The dissolving end of a progress bar, which is [ROWS] art pixels high. */
internal object BarArt {
    const val ROWS = 4
    /** The last lit columns, outermost first, one bit per row. */
    private val END = intArrayOf(0b0010, 0b1000, 0b0101, 0b1010, 0b1101, 0b0111)
    private const val FULL = 0b1111

    /** Columns from the left that are solid. The rest up to [lit] comes from [column]. */
    fun solid(lit: Int, count: Int): Int = if (lit >= count) lit else (lit - END.size).coerceAtLeast(minOf(lit, 2))
    /** The rows drawn in column [i] of a bar with [lit] of [count] columns. */
    fun column(i: Int, lit: Int, count: Int): Int = if (i >= lit) 0 else if (i < solid(lit, count)) FULL else END[lit - 1 - i]
}

/** The score gauge: a ring of small squares, one column for each point. */
internal object EmblemArt {
    const val COLUMNS = 100
    const val ROWS = 3
    /** The last lit columns, outermost first, one bit per row. */
    private val END = intArrayOf(0b010, 0b101, 0b011)

    /** The lit rows of column [i], clockwise from the top; 0 is bare track. [score] null: no data. */
    fun column(i: Int, score: Int?): Int {
        val lit = (score ?: 0).coerceIn(0, COLUMNS)
        val left = lit - 1 - i
        return if (left < 0) 0 else if (lit < COLUMNS && lit > END.size && left < END.size) END[left] else 0b111
    }
}

/** The backdrop of the app, one value per art pixel. Free of Android classes. */
internal object BackdropArt {
    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    /** Steps of the glow. So few that the dither shows from close up, so dark that it does not from afar. */
    private const val STEPS = 5

    /** Opaque ARGB, row by row. [glow] is the brightest violet at the top, [whisper] the magenta of the lower corner. */
    fun render(w: Int, h: Int, base: Int, glow: Int, whisper: Int, star: Int): IntArray {
        val violet = IntArray(STEPS + 1) { mix(base, glow, it / STEPS.toFloat()) }
        val magenta = IntArray(STEPS + 1) { mix(base, whisper, it / STEPS.toFloat()) }
        val dust = mix(base, star, 0.05f)
        // Wide windows get a wide glow, not a bigger one.
        val reach = minOf(h * 0.55f, 240f); val corner = minOf(h * 0.32f, 150f)
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            // Clusters of two by two inside a finer pattern keep it from looking like a printed screen.
            val t = (BAYER[(y / 2 and 3) * 4 + (x / 2 and 3)] * 3 + BAYER[(y and 3) * 4 + (x and 3)] + 0.5f) / 64f
            val top = falloff((x - w * 0.62f) / (w * 0.75f), (y + reach * 0.15f) / reach)
            val low = falloff((x - w * 0.02f) / minOf(w * 0.7f, 190f), (h - y) / corner)
            val a = (top * STEPS + t).toInt().coerceAtMost(STEPS); val b = (low * STEPS + t).toInt().coerceAtMost(STEPS)
            val n = noise(x, y)
            out[y * w + x] = when {
                a > 0 -> violet[a]
                b > 0 -> magenta[b]
                n % 97 == 0 -> dust
                else -> base
            }
            // A few stars, fewer further down.
            if (n % 2600 == 7 && y < h * 0.6f) out[y * w + x] = mix(out[y * w + x], star, if (n % 3 == 0) 0.42f else 0.24f)
        }
        return out
    }

    private fun falloff(dx: Float, dy: Float): Float { val d = (1 - sqrt(dx * dx + dy * dy)).coerceAtLeast(0f); return d * d * (3 - 2 * d) }

    /** The same for the same pixel, always. */
    private fun noise(x: Int, y: Int): Int { var n = x * 374761393 + y * 668265263; n = (n xor (n ushr 13)) * 1274126177; return (n xor (n ushr 16)) and 0x7FFFFFFF }

    fun mix(a: Int, b: Int, t: Float): Int {
        fun f(s: Int): Int = ((a shr s and 255) * (1 - t) + (b shr s and 255) * t + 0.5f).toInt() shl s
        return (0xFF shl 24) or f(16) or f(8) or f(0)
    }
}
