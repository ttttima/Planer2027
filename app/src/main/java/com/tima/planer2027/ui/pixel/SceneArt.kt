package com.tima.planer2027.ui.pixel

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** One pixel that changes between frames. */
internal class Spark(val x: Int, val y: Int, val color: Int)

/**
 * The landscapes, painted pixel by pixel. Free of Android classes, so tests can look at them.
 * The same scene and size always give the same picture. Ground is anchored to the bottom, moon and motif to the
 * middle band, so any width from about 120 and any height from [MIN_HEIGHT] works; taller pictures get more sky.
 */
internal object SceneArt {
    const val WIDTH = 160
    const val MIN_HEIGHT = 64
    private const val TALL = 220

    /** How a view of [w] x [h] device pixels is covered: size of an art pixel, and the art size (may be taller than the view). */
    class Fit(val scale: Int, val w: Int, val h: Int) {
        /** Where the picture starts in the view, 0 or less. Motifs sit a little below the middle, so more sky than ground is cut. */
        fun left(viewW: Int) = (viewW - w * scale) / 2
        fun top(viewH: Int) = (viewH - h * scale) * 3 / 5
    }
    fun fit(w: Int, h: Int): Fit {
        // Whole device pixels per art pixel, so that every art pixel is equally big. Tall views get bigger ones, or the motif would drown in sky.
        val scale = maxOf((w + WIDTH / 2) / WIDTH, h / TALL, 1)
        return Fit(scale, max((w + scale - 1) / scale, 96), max((h + scale - 1) / scale, MIN_HEIGHT))
    }

    fun render(scene: Scene, w: Int, h: Int): IntArray = Painter(scene, w, h).paint()

    /** What moves on top of the picture [base]: twinkling stars, drifting snow, petals and fireflies. Frame 0 is the still picture. */
    class Motion(private val scene: Scene, base: IntArray, private val w: Int, private val h: Int) {
        private val stars = base.indices.filter { base[it] == STAR }

        fun frame(frame: Int): List<Spark> {
            val r = Random(scene.ordinal * 31 + 7)
            val out = ArrayList<Spark>()
            for (i in stars) if ((i * 7 + frame) % 11 == 0) out += Spark(i % w, i / w, STAR_DIM)
            fun fall(color: Int, dx: Int, sway: Int) = repeat(min(w * h / 300, 110)) { k ->
                val x = r.nextInt(w) + frame * dx + (sin((frame + k * 5) * 0.5) * sway).toInt()
                out += Spark(x.mod(w), (r.nextInt(h) + frame * (1 + k % 2)).mod(h), color)
            }
            when (scene) {
                Scene.JANUARY, Scene.DECEMBER -> fall(SNOW, 0, 2)
                Scene.MAY -> fall(PETAL, 1, 1)
                Scene.JUNE -> repeat(16) { k ->
                    val x = r.nextInt(w) + (sin(frame * 0.25 + k) * 3).toInt()
                    val y = h - 8 - r.nextInt(34) + (cos(frame * 0.2 + k * 2) * 2).toInt()
                    if ((frame + k * 3) % 9 < 6 && x in 0 until w && y in 0 until h) out += Spark(x, y, FIREFLY)
                }
                else -> Unit
            }
            return out
        }
    }

    val STAR = rgb(0xE9DCFF)
    private val STAR_DIM = rgb(0x7A5FC0)
    private val SNOW = rgb(0xF4EEFF)
    private val PETAL = rgb(0xFFA3C8)
    private val FIREFLY = rgb(0xE9FF8A)
}

internal fun rgb(c: Int): Int = c or (0xFF shl 24)

private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

private class Painter(private val scene: Scene, private val w: Int, private val h: Int) {
    private val px = IntArray(w * h)
    private val r = Random(2027 * 100 + scene.ordinal)
    private val cx = w / 2
    /** Extra height over the basic 64 that hills may use, so tall pictures are not all sky. */
    private val lift = min(h - 64, 40)

    private fun get(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) px[y * w + x] else 0
    private fun set(x: Int, y: Int, c: Int) { if (x in 0 until w && y in 0 until h) px[y * w + x] = c }
    private fun rect(x: Int, y: Int, rw: Int, rh: Int, c: Int) { for (j in y until y + rh) for (i in x until x + rw) set(i, j, c) }
    /** True for a [level] 0..1 share of the pixels, in an ordered pattern. */
    private fun dither(x: Int, y: Int, level: Float) = level * 16 > BAYER[(y and 3) * 4 + (x and 3)] + 0.5f
    private fun mix(x: Int, y: Int, c: Int, level: Float) { if (dither(x, y, level)) set(x, y, c) }

    private fun sky(vararg stops: Int) {
        val horizon = h - 14
        for (y in 0 until h) {
            val t = min(y.toFloat() / horizon, 0.999f) * (stops.size - 1)
            val i = t.toInt()
            // Flat bands with a dithered edge, not noise everywhere.
            val f = ((t - i) - 0.35f) / 0.5f
            for (x in 0 until w) set(x, y, stops[if (dither(x, y, f)) i + 1 else i])
        }
    }

    private fun stars(density: Int = 90, until: Float = 0.7f) {
        val n = w * h / density
        repeat(n) {
            val x = r.nextInt(w); val y = (r.nextFloat() * r.nextFloat() * h * until).toInt()
            set(x, y, if (r.nextInt(3) == 0) SceneArt.STAR else rgb(0x8C74CF))
            if (r.nextInt(12) == 0) { set(x, y, rgb(0xFFFFFF)); for ((a, b) in CROSS) set(x + a, y + b, rgb(0x9A83DA)) }
        }
    }

    private fun moon(mx: Int, my: Int, rad: Int, light: Int, mid: Int, dark: Int, halo: Int, phase: Int = 0) {
        val outer = rad * 1.9f
        for (y in my - outer.toInt()..my + outer.toInt()) for (x in mx - outer.toInt()..mx + outer.toInt()) {
            val d = sqrt(((x - mx) * (x - mx) + (y - my) * (y - my)).toFloat())
            if (d > rad + 0.3f) { if (d < outer) mix(x, y, halo, if (d < rad * 1.3f) 0.5f else 0.2f * (outer - d) / (outer - rad * 1.3f) + 0.06f); continue }
            if (phase > 0) { // Crescent: the shadow disc hides the right side.
                val e = sqrt(((x - mx - phase) * (x - mx - phase) + (y - my + phase / 3) * (y - my + phase / 3)).toFloat())
                if (e < rad * 0.92f) { mix(x, y, halo, 0.3f); continue }
            }
            val shade = (x - mx + (y - my) * 1.2f) / rad
            set(x, y, if (shade > 0.95f || (shade > 0.65f && dither(x, y, 0.5f))) mid else light)
        }
        if (phase == 0) for ((a, b, c) in CRATERS) {
            val rr = max(1f, c * rad / 10f); val ox = mx + a * rad / 10; val oy = my + b * rad / 10
            for (y in (oy - rr).toInt()..(oy + rr).toInt()) for (x in (ox - rr).toInt()..(ox + rr).toInt()) {
                if ((x - ox) * (x - ox) + (y - oy) * (y - oy) <= rr * rr + 0.3f) set(x, y, if (x - ox + y - oy > rr * 0.7f) light else if (x - ox + y - oy < -rr * 0.6f) dark else mid)
            }
        }
    }

    /** A ridge line: [base] above the bottom, [amp] high, jagged by [rough] 0..1. Returns y for each x. */
    private fun ridge(base: Int, amp: Int, period: Int, rough: Float): IntArray {
        val seed = r.nextInt(10000)
        fun n(i: Int) = Random(seed + i * 7919).nextFloat()
        fun noise(x: Float, smooth: Boolean): Float {
            val i = x.toInt(); var f = x - i
            if (smooth) f = f * f * (3 - 2 * f)
            return n(i) * (1 - f) + n(i + 1) * f
        }
        val sharp = rough > 0.3f
        return IntArray(w) { x ->
            val v = noise(x.toFloat() / period, !sharp) + rough * 0.5f * noise(x * 2.7f / period + 50, !sharp) + rough * 0.25f * noise(x * 7f / period + 90, false)
            h - base - (v / (1 + rough * 0.75f) * amp).toInt()
        }
    }

    /** Fills below [top]. Sides facing the light get [lit], dithered out downwards into [body]; [snow] is the depth of a white cap. */
    private fun land(top: IntArray, body: Int, lit: Int, snow: Int = 0, deep: Int = body) {
        for (x in 0 until w) for (y in max(top[x], 0) until h) {
            val d = y - top[x]
            val rising = top[min(x + 2, w - 1)] < top[max(x - 2, 0)] - 1
            var c = if (d < 1 || (rising && d < 7 && dither(x, y, 0.8f - d * 0.11f))) lit else if (dither(x, y, (d - 7) / 5f)) deep else body
            if (snow > 0 && top[x] < h - 24 - lift / 3) {
                val edge = snow + ((x * 5 + x / 3) % 4) - 1
                if (d < edge) c = if (d == 0 || top[min(x + 3, w - 1)] <= top[max(x - 3, 0)]) rgb(0xE4D8FF) else rgb(0x8F78CC)
            }
            set(x, y, c)
        }
    }

    private fun mist(y0: Int, rows: Int, c: Int, strength: Float) {
        for (y in y0 until y0 + rows) for (x in 0 until w) {
            val v = 1 - abs(y - y0 - rows / 2f) / (rows / 2f) + 0.25f * sin(x * 0.07f + y * 0.3f + scene.ordinal)
            mix(x, y, c, v * strength)
        }
    }

    private fun pine(x: Int, base: Int, tall: Int, body: Int, lit: Int, snow: Int = 0) {
        rect(x, base - 2, 1, 3, body)
        for (i in 0 until tall) {
            val y = base - 2 - tall + i
            val tier = 4.coerceAtMost(max(3, tall / 4))
            val half = (i * 0.26f).toInt() + (i % tier) * 2 / tier
            for (dx in -half..half) set(x + dx, y, if (dx < 0 && dx <= -half + half / 3) lit else body)
            if (snow != 0 && i % tier == tier - 1) for (dx in -half..half / 2) if ((dx + x) % 3 != 0) set(x + dx, y, snow)
            if (snow != 0 && i < 2) set(x, y, snow)
        }
    }
    private fun forest(top: IntArray, step: Int, tall: Int, body: Int, lit: Int, snow: Int = 0, skip: IntRange? = null) {
        var x = r.nextInt(step)
        while (x < w) {
            if (skip == null || x !in skip) pine(x, top[x] + 2, tall * 2 / 3 + r.nextInt(tall / 2 + 1), body, lit, snow)
            x += step / 2 + r.nextInt(step)
        }
    }

    private fun tower(x: Int, base: Int, tw: Int, th: Int, body: Int, lit: Int, dark: Int, roof: Int = 0, window: Int = GOLD) {
        rect(x, base - th, tw, th, body)
        rect(x, base - th, max(1, tw / 4), th, lit)
        rect(x + tw - max(1, tw / 4), base - th, max(1, tw / 4), th, dark)
        // Battlements or a pointed roof.
        rect(x - 1, base - th - 1, tw + 2, 2, body); set(x - 1, base - th - 1, lit); set(x + tw, base - th - 1, dark); set(x + tw, base - th, dark)
        if (roof == 0) for (i in -1..tw step 2) set(x + i, base - th - 2, if (i < tw / 2) lit else dark)
        else {
            val rh = tw + 3
            for (i in 0 until rh) {
                val half = (rh - i) * (tw / 2f + 1) / rh
                for (k in 0..(half * 2).toInt()) { val X = (x + tw / 2f - half + k).toInt(); set(X, base - th - 2 - i, if (k <= half * 0.7f) lighter(roof) else roof) }
            }
            rect(x + tw / 2, base - th - rh - 4, 1, 3, lit)
        }
        if (tw >= 4 && window != 0) {
            val wx = x + tw / 2 - if (tw >= 7) 1 else 0
            var wy = base - th + 4
            while (wy < base - 4) { if (r.nextInt(4) != 0) rect(wx, wy, if (tw >= 7) 2 else 1, 2, window); wy += 7 }
        }
        // A few bricks.
        repeat(tw * th / 22) { val bx = x + 1 + r.nextInt(max(1, tw - 2)); val by = base - th + 2 + r.nextInt(max(1, th - 3)); if (get(bx, by) == body) { set(bx, by, dark); if (get(bx + 1, by) == body) set(bx + 1, by, dark) } }
    }
    private fun lighter(c: Int): Int {
        fun f(s: Int): Int = min(255, (c shr s and 255) + 34)
        return rgb((f(16) shl 16) or (f(8) shl 8) or f(0))
    }

    private fun cloud(x: Int, y: Int, cw: Int, top: Int, body: Int, shade: Int) {
        val puffs = max(3, cw / 9)
        for (layer in 0..2) repeat(puffs) { k ->
            val px0 = x + k * cw / puffs + (k * 37 % 5); val rad = (5 + (k * 53 + cw) % 6) * if (k == 0 || k == puffs - 1) 0.6f else 1f
            val c = when (layer) { 0 -> top; 1 -> body; else -> shade }
            for (j in -rad.toInt()..3) for (i in -rad.toInt() - 2..rad.toInt() + 2) {
                val e = i * i / ((rad + 2) * (rad + 2)) + j * j / (rad * rad)
                if (e <= 1f) { if (layer == 0 || (layer == 1 && j > -rad * 0.55f + (if (i < 0) 0 else 1)) || (layer == 2 && (j > 1 || (j > -1 && dither(px0 + i, y + j, 0.5f))))) set(px0 + i, y + j, c) }
            }
        }
    }

    /** Water from [y0] down, with a broken reflection under [lx]. */
    private fun water(y0: Int, deep: Int, body: Int, glint: Int, lx: Int, lw: Int) {
        for (y in y0 until h) {
            for (x in 0 until w) set(x, y, if (dither(x, y, (y - y0) / 24f)) deep else body)
            val d = y - y0
            repeat(w / 26) { val x = r.nextInt(w); rect(x, y, 2 + r.nextInt(5), 1, lighter(body)) }
            if (d % 2 == 0 || r.nextInt(3) == 0) { val half = lw / 2 + d / 3 - r.nextInt(3); rect(lx - half + r.nextInt(3), y, half * 2 - r.nextInt(3), 1, glint) }
        }
    }

    private fun line(x0: Int, y0: Int, x1: Int, y1: Int, c: Int, thick: Int = 1) {
        val n = max(abs(x1 - x0), abs(y1 - y0)).coerceAtLeast(1)
        for (i in 0..n) rect(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, thick, 1, c)
    }

    private fun branch(x: Float, y: Float, angle: Double, len: Float, thick: Int, c: Int, lit: Int, tips: MutableList<Pair<Int, Int>>? = null) {
        if (len < 2.2f) { tips?.add(x.toInt() to y.toInt()); return }
        val x1 = x + (cos(angle) * len).toFloat(); val y1 = y - (sin(angle) * len).toFloat()
        line(x.toInt(), y.toInt(), x1.toInt(), y1.toInt(), c, thick)
        if (thick > 1) line(x.toInt(), y.toInt(), x1.toInt(), y1.toInt(), lit)
        val spread = 0.35 + r.nextDouble() * 0.35
        branch(x1, y1, angle + spread, len * (0.68f + r.nextFloat() * 0.12f), max(1, thick - 1), c, lit, tips)
        branch(x1, y1, angle - spread - 0.1, len * (0.66f + r.nextFloat() * 0.14f), max(1, thick - 1), c, lit, tips)
        if (thick > 2) tips?.add(x1.toInt() to y1.toInt())
    }

    private fun blob(x: Int, y: Int, rad: Int, a: Int, b: Int, c: Int) {
        for (j in -rad..rad) for (i in -rad..rad) if (i * i + j * j <= rad * rad + 1) {
            val s = (i + j * 1.4f) / rad
            set(x + i, y + j, if (s < -0.5f || (s < 0f && dither(x + i, y + j, 0.4f))) a else if (s > 0.7f) c else b)
        }
    }

    private fun flat(y: Int, amp: Int = 3, period: Int = 40) = ridge(y, amp, period, 0f)
    private fun bat(x: Int, y: Int, c: Int) { for ((a, b) in listOf(-3 to 0, -2 to -1, -1 to 0, 0 to 0, 1 to 0, 2 to -1, 3 to 0, 0 to 1)) set(x + a, y + b, c) }
    private fun raven(x: Int, y: Int, c: Int) { rect(x, y, 4, 2, c); rect(x + 3, y - 2, 2, 2, c); set(x + 5, y - 1, rgb(0xCF8A2E)); rect(x - 2, y + 1, 2, 1, c); set(x + 1, y + 2, c); set(x + 4, y - 2, rgb(0xF5C451)) }

    fun paint(): IntArray {
        when (scene) {
            Scene.JANUARY -> january(); Scene.FEBRUARY -> february(); Scene.MARCH -> march(); Scene.APRIL -> april()
            Scene.MAY -> may(); Scene.JUNE -> june(); Scene.JULY -> july(); Scene.AUGUST -> august()
            Scene.SEPTEMBER -> september(); Scene.OCTOBER -> october(); Scene.NOVEMBER -> november(); Scene.DECEMBER -> december()
            Scene.HORIZON -> castle(); Scene.MIDNIGHT -> midnight()
        }
        return px
    }

    /** Deep snow: white peaks, buried pines, one warm hut. */
    private fun january() {
        sky(rgb(0x0D0824), rgb(0x1B1147), rgb(0x33206F), rgb(0x56409E), rgb(0x8A76CF))
        stars(); moon(w / 4, h / 4 + 2, 8, rgb(0xFBF7FF), rgb(0xCFC2F2), rgb(0xA898DA), rgb(0x6A54B4))
        land(ridge(22, 30 + lift, 26, 0.7f), rgb(0x3A2A78), rgb(0x6F5BB8), snow = 9)
        land(ridge(18, 14 + lift / 2, 30, 0.5f), rgb(0x2C1F63), rgb(0x5A479F))
        val mid = flat(15); forest(mid, 7, 13, rgb(0x1F1750), rgb(0x3A2E7E), rgb(0xCFC2F2))
        land(mid, rgb(0xA898DA), rgb(0xE4D8FF), deep = rgb(0x8673C4))
        val front = flat(6, 5, 46)
        val hx = w * 2 / 3
        // The hut.
        rect(hx, h - 18, 15, 9, rgb(0x4A2C4E)); rect(hx, h - 18, 2, 9, rgb(0x75423F)); rect(hx + 3, h - 15, 3, 3, GOLD); rect(hx + 9, h - 15, 3, 6, rgb(0x20122E)); rect(hx + 10, h - 14, 1, 5, rgb(0xCF8A2E))
        for (i in 0..5) { rect(hx - 2 + i, h - 19 - i, 19 - i * 2, 1, if (i == 0) rgb(0xA898DA) else rgb(0xF0E8FF)) }
        rect(hx + 11, h - 26, 2, 5, rgb(0x4A2C4E)); rect(hx + 11, h - 27, 2, 1, rgb(0xF0E8FF))
        for (i in 0..11) blobSmoke(hx + 12 + (sin(i * 0.7) * 2).toInt() + i / 3, h - 29 - i * 2, i)
        pine(w / 6, h - 5, 24, rgb(0x191145), rgb(0x34297A), rgb(0xE4D8FF)); pine(w / 6 + 13, h - 4, 17, rgb(0x191145), rgb(0x34297A), rgb(0xE4D8FF)); pine(w - 12, h - 4, 21, rgb(0x191145), rgb(0x34297A), rgb(0xE4D8FF))
        land(front, rgb(0xCFC2F2), rgb(0xFBF7FF), deep = rgb(0xA898DA))
    }
    private fun blobSmoke(x: Int, y: Int, i: Int) { if (i < 10) { mix(x, y, rgb(0x9B88D6), 0.8f); mix(x + 1, y, rgb(0x7A66BE), 0.7f); mix(x, y + 1, rgb(0x7A66BE), 0.5f) } }

    /** Aurora over a frozen lake. */
    private fun february() {
        sky(rgb(0x090619), rgb(0x120B33), rgb(0x1E1450), rgb(0x2C2269))
        stars(70)
        val shore = h - 20
        for (band in 0..2) for (x in 0 until w) {
            val y0 = h / 2 - 12 + band * 7 - lift / 2 + (sin(x * 0.045 + band * 2.1) * 7 + sin(x * 0.11 + band) * 3).toInt()
            val len = 15 + lift / 3 + (sin(x * 0.19 + band * 1.3) * 4 + sin(x * 0.53) * 3).toInt()
            val (lo, hi) = listOf(rgb(0x5FE0B0) to rgb(0x2C8F86), rgb(0x8BF0C0) to rgb(0x3E6FC0), rgb(0xB890FF) to rgb(0x6A3FC0))[band]
            for (i in 0 until len) mix(x, y0 - i, if (i < 5) lo else hi, (1 - i.toFloat() / len) * (if (i < 1) 0.9f else 0.75f))
        }
        land(ridge(24, 20 + lift / 2, 24, 0.8f), rgb(0x1E1550), rgb(0x4C3C94), snow = 6)
        forest(IntArray(w) { shore - 1 }, 5, 9, rgb(0x0F0A2C), rgb(0x1E3550))
        // Ice mirrors the lights.
        for (y in shore until h) for (x in 0 until w) {
            val m = get(x, shore - 1 - (y - shore) * 2)
            set(x, y, if ((y + x / 9) % 3 == 0) rgb(0x3C3590) else if (dither(x, y, 0.62f)) rgb(0x2A2470) else m)
        }
        for (x in 0 until w) { set(x, shore, rgb(0x8FD8E8)); mix(x, h / 2 + 16 + (h / 2 - 20), rgb(0x5FE0B0), 0.2f) }
        for ((a, b) in listOf(w / 5 to 7, w / 2 to 12, w * 4 / 5 to 5)) { // Cracks.
            line(a, shore + b, a + 9, shore + b - 2, rgb(0xC2EEFF)); line(a + 9, shore + b - 2, a + 16, shore + b + 2, rgb(0x8FB8F0)); line(a + 5, shore + b - 1, a + 8, shore + b + 4, rgb(0x8FB8F0)) }
        for (i in 0 until w) { val d = ((sin(i * 0.09) + 1) * 2).toInt(); rect(i, h - d, 1, d, rgb(0xCFC2F2)) }
    }

    /** Thaw: a waterfall breaks out of the ice, first crocuses. */
    private fun march() {
        sky(rgb(0x140B33), rgb(0x2A1857), rgb(0x4B2F86), rgb(0x8054B0), rgb(0xC58AC8))
        stars(150); moon(w * 3 / 4, h / 4 + 2, 7, rgb(0xFFF6E0), rgb(0xE8CFE0), rgb(0xC0A0D0), rgb(0x7A58B8), 4)
        land(ridge(26, 24 + lift, 24, 0.6f), rgb(0x503A92), rgb(0x8F6FC4), snow = 7)
        val fx = w * 2 / 5
        val cliff = ridge(24, 10 + lift / 2, 40, 0.4f).also { t -> for (x in 0 until w) t[x] = min(t[x] + abs(x - fx) / 7, h - 15) }
        land(cliff, rgb(0x33215F), rgb(0x6C4FA8), deep = rgb(0x261748))
        for (x in 0 until w) if (x % 9 < 6) rect(x, cliff[x], 1, 1 + x * 7 % 3, rgb(0xE4D8FF))
        val lake = h - 14
        water(lake, rgb(0x1C2C74), rgb(0x2E55A8), rgb(0x8FD0F5), w * 3 / 4, 5)
        for (x in fx - 5..fx + 5) for (y in cliff[fx] until lake + 1) { val k = (x * 13 + y / 3 + x * y % 3) % 5; set(x, y, if (x == fx - 5 || x == fx + 5) rgb(0x3F7FD0) else if (k < 2) rgb(0xF4FBFF) else if (k < 4) rgb(0xA6DDF8) else rgb(0x5FA8E8)) }
        for (i in -10..10) { mix(fx + i, lake - 1, rgb(0xF4FBFF), 0.8f); mix(fx + i, lake, rgb(0xF4FBFF), 0.6f); mix(fx + i, lake - 2, rgb(0xC2EEFF), 0.35f) }
        for ((a, b, c) in listOf(Triple(w / 8, 4, 14), Triple(w * 5 / 8, 5, 17), Triple(w * 7 / 8, 3, 11), Triple(w / 2 - 2, 9, 10))) { rect(a - c / 2, lake + b, c, 2, rgb(0xE4F4FF)); rect(a - c / 2 + 2, lake + b - 1, c - 5, 1, rgb(0xFFFFFF)); rect(a - c / 2 + 1, lake + b + 2, c - 2, 1, rgb(0x7FB0E8)) }
        val bank = IntArray(w) { h + 4 - abs(it - w / 2) * 20 / w + (sin(it * 0.3) * 1).toInt() }
        land(bank, rgb(0x2A3A4C), rgb(0x4F7A5A))
        for (x in 3 until w step 6) if (bank[x] < h - 2) { val y = bank[x] - 1; rect(x, y - 1, 1, 3, rgb(0x5FC08A)); set(x - 1, y - 3, rgb(0xB57BFF)); set(x + 1, y - 3, rgb(0x8B4FE8)); rect(x - 1, y - 2, 3, 1, rgb(0x9A60F5)); set(x, y - 3, GOLD) }
    }

    /** Rain over a stone bridge. */
    private fun april() {
        sky(rgb(0x120C2C), rgb(0x1F1848), rgb(0x322A68), rgb(0x4C4486), rgb(0x6A62A0))
        land(ridge(22, 22 + lift, 34, 0.3f), rgb(0x2D275F), rgb(0x433B80)); mist(h - 34, 12, rgb(0x5A5294), 0.4f)
        val hill = ridge(17, 12, 36, 0.1f); forest(hill, 8, 10, rgb(0x17203F), rgb(0x2C4560)); land(hill, rgb(0x1E2D4C), rgb(0x35586A))
        val top = -8 + min(lift, 10)
        for ((a, b, c) in listOf(Triple(w / 4, 11, w / 2), Triple(w * 3 / 4, 13, w / 3), Triple(-8, 18, w / 3), Triple(w / 2 + 4, 21, w / 3))) cloud(a, top + b + 2, c, rgb(0x7F74B8), rgb(0x584E92), rgb(0x3A3270))
        rect(0, 0, w, max(0, top + 4), rgb(0x3A3270))
        water(h - 13, rgb(0x14204E), rgb(0x26407C), rgb(0x4F78B8), cx, 10)
        // Bridge of two arches.
        val bw = min(96, w - 10); val x0 = cx - bw / 2; val by = h - 24
        for (x in 0 until bw) {
            val rise = (sin(x * PI / (bw - 1)) * 5).toInt()
            for (y in by - rise until h - 6) {
                val a = (x % (bw / 2)) - bw / 4; val ry = y - (h - 7); val hole = a * a * 1f / ((bw / 6f) * (bw / 6f)) + ry * ry / 121f < 1f
                val ring = a * a * 1f / ((bw / 6f + 2) * (bw / 6f + 2)) + ry * ry / 169f < 1f
                if (hole) continue
                val d = y - by + rise
                set(x0 + x, y, if (d == 0) rgb(0xC4B8E8) else if (d < 3) rgb(0x8E82BE) else if (ring) rgb(0x9A8EC8) else if (d % 4 == 0 || (x + d / 4 * 4) % 8 == 0) rgb(0x473C78) else rgb(0x685C9C))
            }
        }
        for (k in listOf(6, bw / 2, bw - 7)) { val rise = (sin(k * PI / (bw - 1)) * 5).toInt(); rect(x0 + k, by - rise - 9, 1, 9, rgb(0xA89CD4)); rect(x0 + k - 1, by - rise - 12, 3, 3, GOLD); rect(x0 + k - 1, by - rise - 13, 3, 1, rgb(0x2A2148)); for (j in -5..5) for (i in -5..5) if (i * i + j * j < 26 && abs(i) + abs(j) > 2) mix(x0 + k + i, by - rise - 11 + j, rgb(0xCF8A2E), 0.25f) }
        repeat(w * h / 75) { val x = r.nextInt(w); val y = r.nextInt(h); val l = 2 + r.nextInt(3); for (i in 0 until l) set(x - i / 2, y + i, if (i == l - 1) rgb(0xBFD8FF) else rgb(0x7F9CE0)) }
        repeat(w / 9) { val x = r.nextInt(w); val y = h - 1 - r.nextInt(11); rect(x, y, 3, 1, rgb(0xA6C8F8)); set(x + 1, y - 1, rgb(0xDDEBFF)) }
    }

    /** A great cherry tree in blossom. */
    private fun may() {
        sky(rgb(0x160A35), rgb(0x2F1660), rgb(0x572A8C), rgb(0x8E48AE), rgb(0xD07CC4))
        stars(130); moon(w / 4, h / 3, 10, rgb(0xFFF3F8), rgb(0xF0CDE4), rgb(0xD6A4D0), rgb(0x8E58BC))
        land(ridge(20, 18 + lift, 40, 0.3f), rgb(0x4B2A80), rgb(0x7C4CAE)); land(ridge(14, 12, 44, 0.1f), rgb(0x36206A), rgb(0x68449E))
        pagoda(w / 4 + 16, h - 13)
        val hill = flat(8, 6, 60); val tx = w * 2 / 3
        land(hill, rgb(0x34245E), rgb(0x7A5AA8), deep = rgb(0x281A4C))
        repeat(w / 2) { val x = r.nextInt(w); set(x, hill[x] + r.nextInt(7), if (r.nextBoolean()) rgb(0xFF9FC4) else rgb(0xD86AA8)) }
        val tips = ArrayList<Pair<Int, Int>>()
        rect(tx - 3, h - 13, 8, 2, rgb(0x2A1238)); rect(tx - 2, h - 15, 6, 2, rgb(0x2A1238))
        for ((a, b, c) in listOf(Triple(-17, 30, 9), Triple(16, 31, 9), Triple(0, 35, 11), Triple(-9, 42, 9), Triple(10, 42, 9), Triple(-25, 24, 6), Triple(25, 24, 6))) blob(tx + a, h - b - lift / 6, c, rgb(0xC2609F), rgb(0x9C4690), rgb(0x6E2F7C))
        branch(tx.toFloat(), h - 11f, PI / 2 + 0.12, 14f + lift / 6, 4, rgb(0x2A1238), rgb(0x6E3A5E), tips)
        tips.sortBy { -it.second }
        for ((x, y) in tips) blob(x, y, 3 + r.nextInt(3), rgb(0xFFC9DE), rgb(0xF58ABF), rgb(0xB0529C))
        for ((x, y) in tips.takeLast(tips.size / 3)) blob(x - 1, y - 1, 2 + r.nextInt(2), rgb(0xFFEAF3), rgb(0xFFB0D2), rgb(0xF58ABF))
        repeat(tips.size / 2) { val (x, y) = tips[r.nextInt(tips.size)]; set(x + r.nextInt(5) - 2, y + r.nextInt(5), rgb(0x7E3484)) }
    }
    private fun pagoda(x: Int, base: Int) { for (i in 0..2) { val half = 7 - i * 2; val y = base - 4 - i * 6; rect(x - half + 2, y, half * 2 - 3, 4, rgb(0x2C1650)); rect(x - 1, y + 1, 2, 2, GOLD); rect(x - half, y - 1, half * 2 + 1, 1, rgb(0x1C0D38)); rect(x - half + 1, y - 2, half * 2 - 1, 1, rgb(0x5A2F80)); set(x - half - 1, y - 2, rgb(0x5A2F80)); set(x + half + 1, y - 2, rgb(0x1C0D38)) }; rect(x, base - 21, 1, 4, rgb(0x5A2F80)) }

    /** A deep wood full of fireflies and glowing mushrooms. */
    private fun june() {
        sky(rgb(0x0B0A26), rgb(0x141A40), rgb(0x1E2F58), rgb(0x2F5470), rgb(0x4A8078))
        stars(160, 0.4f); moon(cx, h / 3, 11, rgb(0xF2FFE0), rgb(0xC4E4C8), rgb(0x98C4B0), rgb(0x3C6C78))
        val back = flat(14, 4); var x = 2
        while (x < w) { if (abs(x - cx) > 12) { val t = 2 + r.nextInt(2); rect(x, 0, t, h, rgb(0x223A5C)); set(x, h / 2, rgb(0x2F5470)) }; x += 7 + r.nextInt(7) }
        for (i in 0 until w step 6) if (abs(i - cx) > 17) blob(i, r.nextInt(6) + 2, 6 + r.nextInt(3), rgb(0x2F5A6C), rgb(0x1E3F5A), rgb(0x18304E))
        land(back, rgb(0x1B3A50), rgb(0x3F7A70)); mist(h - 24, 12, rgb(0x5FA890), 0.35f)
        for ((tx, tw) in listOf(6 to 9, w / 4 to 6, w * 3 / 4 to 7, w - 10 to 11)) {
            for (y in 0 until h - 5) { val flare = max(0, y - (h - 14)) / 2; for (i in -flare until tw + flare) set(tx + i, y, if (i < -flare + 2) rgb(0x2C5060) else if (i > tw + flare - 3 || (i * 5 + y / 4) % 7 == 0) rgb(0x07081C) else rgb(0x10142F)) }
            line(tx + tw, h / 3, tx + tw + 9, h / 3 - 7, rgb(0x10142F), 2); line(tx, h / 4 + 3, tx - 8, h / 4 - 5, rgb(0x10142F), 2)
        }
        for (i in -4 until w + 4 step 7) if (abs(i - cx) > 22) blob(i, r.nextInt(5) - 1, 6 + r.nextInt(4), rgb(0x1C4450), rgb(0x12263F), rgb(0x0B1230))
        val front = flat(5, 4, 50); land(front, rgb(0x0E1C34), rgb(0x2C6A5C), deep = rgb(0x07081C))
        for (i in 0 until w step 3) { val t = 2 + r.nextInt(4); line(i, front[i], i + r.nextInt(3) - 1, front[i] - t, if (i % 2 == 0) rgb(0x2C6A5C) else rgb(0x173F48)) }
        for ((mx, s) in listOf(w / 3 + 4 to 4, w / 3 + 12 to 2, w * 3 / 5 to 3, w * 7 / 8 - 6 to 3)) { val y = front[mx.coerceIn(0, w - 1)]; rect(mx, y - s, 2, s + 1, rgb(0xD8F8E8)); for (j in 0..s / 2 + 1) rect(mx - s + j, y - s - j, s * 2 + 2 - j * 2, 1, if (j == 0) rgb(0x6A3FC0) else rgb(0xB890FF)); set(mx - s / 2, y - s - 1, rgb(0xF4EEFF)); set(mx + 2, y - s - 1, rgb(0xF4EEFF)) }
        repeat(w / 7) { val fx = r.nextInt(w); val y = h - 8 - r.nextInt(38); set(fx, y, rgb(0xF6FFB0)); for ((a, b) in CROSS) mix(fx + a, y + b, rgb(0xA8D850), 0.6f) }
    }

    /** Lightning strikes a lonely lighthouse. */
    private fun july() {
        sky(rgb(0x0C0720), rgb(0x1A0F3E), rgb(0x2E1A60), rgb(0x4A2A80), rgb(0x6C3F98))
        val lx = w * 2 / 3; val base = h - 16; val ty = base - 28
        for (y in 0 until h) for (x in 0 until w) { val d = abs(x - lx + 6) + abs(y - ty + 8) * 0.5f; if (d < 34) mix(x, y, rgb(0x6E4AB8), (34 - d) / 60f) }
        land(ridge(14, 12 + lift, 40, 0.5f), rgb(0x24154C), rgb(0x3C2670))
        val t = min(lift, 14)
        for ((a, b, c) in listOf(Triple(w / 5, 8, w / 2), Triple(w * 2 / 3, 9, w / 2), Triple(-8, 15, w / 2), Triple(w * 3 / 4 + 4, 16, w / 3))) cloud(a, t + b - 4, c, rgb(0x8E72CC), rgb(0x4C347E), rgb(0x2A1A54))
        rect(0, 0, w, t, rgb(0x2A1A54))
        water(h - 14, rgb(0x120C34), rgb(0x2A2468), rgb(0x6F62C0), lx - 8, 6)
        for (row in 0..3) for (x in 0 until w) { val y = h - 13 + row * 4 + (abs(sin(x * 0.16 + row * 1.9)) * -3).toInt(); set(x, y, if (row % 2 == 0) rgb(0xC4B8F0) else rgb(0x7F70CC)); set(x, y + 1, rgb(0x4A40A0)) }
        for (x in lx - 20..lx + 20) { val y = h - 10 - (sqrt(max(0f, 400f - (x - lx) * (x - lx))) * 0.42f).toInt() + (x * 7 % 3); for (j in y until h - 6) set(x, j, if (j < y + 2 && x < lx + 5) rgb(0x5C4690) else if ((x * 3 + j * 5) % 7 == 0) rgb(0x150B30) else rgb(0x281850)) }
        // Lighthouse with a banded tower.
        for (y in ty until base) { val half = 3 + (y - ty) / 9; val band = (y - ty) / 6 % 2 == 0; for (i in -half..half) set(lx + i, y, if (i <= -half + 1) (if (band) rgb(0xF0E8FF) else rgb(0xC05080)) else if (i >= half - 1) (if (band) rgb(0x6F5FA0) else rgb(0x4E1C48)) else (if (band) rgb(0xB0A0D8) else rgb(0x8A2C5C))) }
        rect(lx - 5, ty - 1, 11, 1, rgb(0x1C1038)); rect(lx - 2, ty - 6, 5, 5, rgb(0xFFF0AE)); rect(lx - 3, ty - 6, 1, 5, rgb(0x1C1038)); rect(lx + 3, ty - 6, 1, 5, rgb(0x1C1038)); for (i in 0..3) rect(lx - 3 + i, ty - 7 - i, 7 - i * 2, 1, rgb(0x5A2F80))
        for (i in 5..46) for (j in -i / 7..i / 7) { mix(lx - i, ty - 4 + j + i / 9, rgb(0xFFE9A0), 0.55f - i / 95f); }
        // The bolt.
        var bx = lx / 2 - 4; var y = t + 9
        while (y < h - 14) { val nx = bx + if (r.nextBoolean()) 3 + r.nextInt(3) else -2 - r.nextInt(4); val ny = min(y + 4 + r.nextInt(4), h - 13); line(bx - 1, y, nx - 1, ny, rgb(0x9A70F5), 4); line(bx, y, nx, ny, rgb(0xFFFFFF), 2); if (r.nextInt(2) == 0) { val s = if (nx > bx) -1 else 1; line(nx, ny, nx + s * 6, ny + 5, rgb(0xC4A7FF)); line(nx + s * 6, ny + 5, nx + s * 8, ny + 10, rgb(0x9A70F5)) }; bx = nx; y = ny }
        repeat(w * h / 210) { val rx = r.nextInt(w); val ry = r.nextInt(h); set(rx, ry, rgb(0x8F80D8)); set(rx - 1, ry + 1, rgb(0x8F80D8)); set(rx - 1, ry + 2, rgb(0x6A58B8)) }
    }

    /** Falling stars, the Milky Way, and a watcher by the fire. */
    private fun august() {
        sky(rgb(0x070417), rgb(0x100A2E), rgb(0x1F124C), rgb(0x3A2072), rgb(0x6C3A96))
        for (y in 0 until h) for (x in 0 until w) { val d = abs(y - (h * 0.75f - x * 0.42f)) + 3 * sin(x * 0.2f); if (d < 13) mix(x, y, if (d < 5) rgb(0x7A5AC4) else rgb(0x3F2A80), (13 - d) / 24f) }
        stars(42, 0.95f)
        for ((a, b, l) in listOf(Triple(w / 5, 9, 20), Triple(w / 2, 5, 26), Triple(w * 3 / 4, 17, 17), Triple(w * 9 / 10, 6, 14), Triple(w / 3, 24, 13))) for (i in 0..l) {
            val X = a + i; val Y = b + lift / 4 - i / 2 + l / 2
            if (i < 2) { set(X, Y, rgb(0xFFFFFF)); set(X, Y + 1, rgb(0xFFFFFF)) } else if (i < l / 3) set(X, Y, rgb(0xF0E8FF)) else if (i < l * 2 / 3) set(X, Y, rgb(0xB890FF)) else mix(X, Y, rgb(0x8B5CF6), 0.6f)
        }
        land(ridge(15, 16 + lift / 2, 30, 0.6f), rgb(0x2A1858), rgb(0x56348C))
        val hill = IntArray(w) { h - 7 - (sin((it.toFloat() / w) * PI) * 9).toInt() + (sin(it * 0.13) * 1).toInt() }
        forest(IntArray(w) { h - 9 }, 7, 11, rgb(0x150C34), rgb(0x2C1A5A), skip = w / 5..w * 4 / 5); land(hill, rgb(0x1A1040), rgb(0x3F2A74), deep = rgb(0x0E0826))
        val gy = hill[cx] + 1
        // Tent, fire and watcher.
        for (i in 0..10) for (k in -i..i) { val X = cx + 18 + k * 9 / 10; set(X, gy - 10 + i, if (k < -i / 2) rgb(0xB890FF) else if (abs(k) < i / 3) rgb(0x150A2C) else if (k > i / 2) rgb(0x4B2A80) else rgb(0x7549CC)) }
        rect(cx + 18, gy - 12, 1, 2, rgb(0xDFA76C))
        for (j in -12..5) for (i in -16..16) { val q = sqrt((i * i + j * j * 1.6f)) / 16; mix(cx + i, gy - 3 + j, rgb(0xB0503C), (1 - q) * 0.6f) }
        rect(cx - 3, gy - 1, 7, 2, rgb(0x75423F)); rect(cx - 2, gy - 4, 5, 3, rgb(0xFF8A4C)); rect(cx - 1, gy - 6, 3, 4, rgb(0xFF8A4C)); rect(cx, gy - 8, 1, 3, rgb(0xFF8A4C)); rect(cx - 1, gy - 3, 3, 2, GOLD); set(cx, gy - 4, rgb(0xFFF0AE))
        // Hooded cloak, lit by the fire, with a staff.
        for ((j, row) in listOf("..xx..", ".xxxf.", ".xx.f.", ".xxxf.", "xxxxxf", "xxxxxf", "xxxxxf", "xxxxxf", "xxxxxxf", "xxxxxxf", "xxxxxxf").withIndex()) for ((i, c) in row.withIndex()) if (c != '.') set(cx - 17 + i, gy - 9 + j, if (c == 'x') rgb(0x0A0516) else rgb(0xCF7A4C)) else if (j == 2 && i == 3) set(cx - 17 + i, gy - 9 + j, rgb(0xF5C451))
        rect(cx - 10, gy - 12, 1, 14, rgb(0xA86A42)); rect(cx - 11, gy - 13, 3, 2, rgb(0x4FB7FF)); set(cx - 10, gy - 13, rgb(0xC2EEFF))
    }

    /** Harvest moon, a windmill and sheaves. */
    private fun september() {
        sky(rgb(0x150A30), rgb(0x2E1452), rgb(0x572368), rgb(0x8E3F70), rgb(0xCF7462))
        stars(130); moon(w * 2 / 5, h / 2 - 2 - lift / 4, 18, rgb(0xFFD98A), rgb(0xF5AC5A), rgb(0xD8803F), rgb(0xA0506C))
        land(ridge(15, 13 + lift / 2, 44, 0.2f), rgb(0x3F1C58), rgb(0x7A3A70))
        val hill = IntArray(w) { h - 12 - (sin((it.toFloat() / w) * PI * 1.1 + 5.0) * 4).toInt() }; land(hill, rgb(0x6A3A4C), rgb(0xCF8A4E))
        val mx = w * 3 / 4; val by = hill[mx] + 2
        for (y in 0 until 25) { val half = 4 + y / 7; for (i in -half..half) set(mx + i, by - 25 + y, if (i < -half / 2) rgb(0xA07AB0) else if (i > half / 2) rgb(0x3A2150) else if ((y + i) % 6 == 0) rgb(0x4E3068) else rgb(0x6C4684)) }
        for (i in 0..5) rect(mx - 5 + i, by - 26 - i, 11 - i * 2, 1, if (i % 2 == 0) rgb(0x3A1A3C) else rgb(0x8A2C5C)); rect(mx - 1, by - 7, 3, 7, rgb(0x1C0D28)); rect(mx - 1, by - 17, 2, 3, GOLD)
        for (q in 0..3) { val a = PI / 4 + 0.25 + q * PI / 2; for (i in 2..17) { val X = mx + cos(a) * i; val Y = by - 25 + sin(a) * i; set(X.toInt(), Y.toInt(), rgb(0xF0D0A0)); if (i > 4) for (k in 1..3) { val sx = (X - sin(a) * k).toInt(); val sy = (Y + cos(a) * k).toInt(); set(sx, sy, if (i % 3 == 0 || k == 3) rgb(0xC08A70) else rgb(0x5A3058)) } } }
        rect(mx - 1, by - 26, 2, 2, rgb(0xFFF0AE))
        for (row in 0..2) for (x in 0 until w) { val y = h - 7 + row * 3; val t = 2 + (x * 7 + row * 5) % 4; if ((x + row) % 2 == 0) { rect(x, y - t, 1, t + 4, if (x % 3 == 0) rgb(0xB0682E) else rgb(0x8C4A32)); set(x, y - t, rgb(0xF5C451)); set(x, y - t - 1, rgb(0xFFE09A)) } else rect(x, y, 1, 4, rgb(0x5A2A3C)) }
        for (sx in listOf(w / 8, w / 4 + 6, w / 2 + 6)) { val y = h - 12; for (j in 0..8) { val half = if (j < 4) 3 - j / 2 - 0 else 1 + (j - 3) / 2; for (i in -half..half) set(sx + i, y - 8 + j + 2, if (j == 4) rgb(0x8C4A22) else if (i < 0) rgb(0xFFE09A) else if (i == half) rgb(0xB0682E) else rgb(0xE8A848)) } }
        for ((a, b) in listOf(w / 5 to 14, w / 5 + 9 to 11, w / 5 + 16 to 16)) { line(a, b, a + 2, b + 1, rgb(0x150A30)); line(a + 2, b + 1, a + 4, b, rgb(0x150A30)) }
    }

    /** Pumpkins, ravens, a dead tree and graves. */
    private fun october() {
        sky(rgb(0x0E0624), rgb(0x22104A), rgb(0x442068), rgb(0x763470), rgb(0xB85860))
        stars(150); moon(w * 2 / 3, h / 3 + 2, 13, rgb(0xFFE6B0), rgb(0xF0B878), rgb(0xCF8A60), rgb(0x7A3C74))
        land(ridge(14, 16 + lift, 34, 0.4f), rgb(0x2E1652), rgb(0x57306E)); val manor = w * 7 / 8 - 4
        tower(manor, h - 12, 7, 18, rgb(0x20103C), rgb(0x4A2A68), rgb(0x140828), rgb(0x2E1652)); tower(manor - 8, h - 12, 6, 10, rgb(0x20103C), rgb(0x4A2A68), rgb(0x140828))
        val g = flat(8, 5, 50); mist(h - 18, 9, rgb(0x8A4A78), 0.35f)
        val tx = w / 5; branch(tx.toFloat(), h - 7f, PI / 2 - 0.1, 15f + lift / 8, 4, rgb(0x0E0620), rgb(0x3A1E50)); line(tx, h - 20, tx + 20, h - 30, rgb(0x0E0620), 2)
        raven(tx + 15, h - 33, rgb(0x0A0516))
        land(g, rgb(0x1C0E34), rgb(0x5C3050), deep = rgb(0x0E0620))
        for ((a, t) in listOf(w * 2 / 5 to 9, w / 2 + 2 to 7, w * 3 / 5 + 8 to 10)) { val y = g[a]; rect(a, y - t, 7, t + 1, rgb(0x6A5890)); rect(a + 1, y - t - 1, 5, 1, rgb(0x8E7CB4)); rect(a, y - t, 1, t, rgb(0xA898C8)); rect(a + 6, y - t, 1, t + 1, rgb(0x40305C)); rect(a + 3, y - t + 2, 1, 4, rgb(0x2A1C44)); rect(a + 2, y - t + 3, 3, 1, rgb(0x2A1C44)) }
        raven(w / 2 + 3, g[w / 2 + 2] - 11, rgb(0x0A0516))
        pumpkin(w / 3 + 2, h - 6, 6, true); pumpkin(w / 3 + 15, h - 4, 4, false); pumpkin(w * 3 / 4, h - 6, 7, true); pumpkin(w / 10, h - 4, 5, true)
        repeat(3) { bat(w / 2 + it * 14 - 8, 12 + it * 7 % 10, rgb(0x0A0516)) }
        for (x in 0 until w step 4) line(x, h - 1, x + r.nextInt(3) - 1, h - 3 - r.nextInt(3), rgb(0x5C3050))
    }
    private fun pumpkin(x: Int, y: Int, s: Int, face: Boolean) {
        val half = s * 1.25f
        if (face) for (j in -s * 2..s) for (i in -s * 2..s * 2) if (i * i + j * j < s * s * 4) mix(x + i, y + j, rgb(0xCF5A3C), 0.2f)
        for (j in -s..s - 1) for (i in -half.toInt()..half.toInt()) {
            val e = i * i / (half * half) + j * j / (s * s * 0.72f); if (e > 1f) continue
            val rib = abs(i) % 4 == 3
            set(x + i, y + j, if (e > 0.72f && (i > 0 || j > 0)) rgb(0x8A3420) else if (rib) rgb(0xC85A28) else if (i < 0 && j < 0) rgb(0xFFB060) else rgb(0xF08038))
        }
        rect(x, y - s - 1, 2, 3, rgb(0x3E7050)); set(x + 2, y - s - 1, rgb(0x5FA870))
        if (face) { val e = max(1, s / 3); for (k in listOf(-1, 1)) { rect(x + k * s / 2 - e / 2, y - e, e, e, rgb(0xFFF0AE)); set(x + k * s / 2 - e / 2 + (if (k < 0) 0 else e - 1), y - e - 1, rgb(0xFFF0AE)) }; for (i in -s / 2..s / 2) { set(x + i, y + 2, if (abs(i) % 2 == 0) rgb(0xFFF0AE) else rgb(0xF5C451)); if (abs(i) < s / 2 && i % 2 != 0) set(x + i, y + 3, rgb(0xF5C451)) } }
    }

    /** Fog around the ruins of an abbey. */
    private fun november() {
        sky(rgb(0x120D2A), rgb(0x241C48), rgb(0x3C3168), rgb(0x5C4E8A), rgb(0x8274AC))
        stars(260, 0.4f); moon(w * 3 / 4, h / 4 + 3, 9, rgb(0xDDD2F4), rgb(0xB8AADC), rgb(0x9688C0), rgb(0x5E5090))
        forest(flat(22, 6), 7, 15, rgb(0x4E4280), rgb(0x5E5090)); mist(h - 36, 18, rgb(0x7E70AA), 0.75f)
        forest(flat(15, 5), 9, 18, rgb(0x342A60), rgb(0x463A78)); mist(h - 26, 14, rgb(0x8E80B8), 0.55f)
        // Gothic arches: pointed openings in a broken wall.
        val aw = 22; val n = 3; val x0 = cx - n * aw / 2 - 8; val base = h - 6; val wall = 38
        for (x in 0 until n * aw + 5) {
            val u = abs((x % aw) - aw / 2 - 2); val crumble = (if (x > aw * 2) (x - aw * 2) else 0) + (x / 3 * 7 % 4) + if (x < 5) 5 else 0
            val arch = if (x % aw < 5 || x >= n * aw) 0 else 27 - u * u * 27 / 130 // Height of the opening here.
            for (up in 0 until wall - crumble) {
                if (up < arch) { if (up > arch - 3) set(x0 + x, base - up, rgb(0x9A8CC4)); continue }
                val edge = x % aw == 0 || (arch == 0 && up < 20 && x % aw == 1)
                set(x0 + x, base - up, when {
                    up >= wall - crumble - 1 || edge -> rgb(0x8A7CB8)
                    arch == 0 && x % aw == 4 && up < 20 -> rgb(0x1E1540)
                    up % 5 == 0 || (x + up / 5 * 4) % 8 == 0 -> rgb(0x2C2252)
                    else -> rgb(0x463A74)
                })
            }
            if (arch == 0 && x % aw < 5) { set(x0 + x, base - 20, rgb(0xA89CD0)); set(x0 + x, base - 19, rgb(0x2C2252)); set(x0 + x, base - 2, rgb(0x8A7CB8)) }
        }
        // A round window above the middle arch.
        for (j in -3..3) for (i in -3..3) { val q = i * i + j * j; if (q < 13) set(x0 + aw + aw / 2 + 2 + i, base - 33 + j, if (q > 7) rgb(0x9A8CC4) else if (i == 0 || j == 0) rgb(0x463A74) else rgb(0xC4B8E8)) }
        for (i in 0..5) blob(x0 + 1 + i % 3 * 2, base - 32 + i * 4, 1 + i % 2, rgb(0x4F6A78), rgb(0x2C4058), rgb(0x1E2C48))
        branch(w / 12f + 3, h - 5f, PI / 2 - 0.15, 13f, 3, rgb(0x1A1238), rgb(0x3A2F68)); branch(w * 11f / 12, h - 4f, PI / 2 + 0.2, 15f, 3, rgb(0x1A1238), rgb(0x3A2F68))
        land(flat(4, 3), rgb(0x1E1540), rgb(0x463A78)); mist(h - 18, 14, rgb(0x9C8EC6), 0.5f); mist(h - 7, 7, rgb(0xB8AADC), 0.45f)
        raven(x0 + aw + 2, base - 38, rgb(0x0A0516))
    }

    /** Solstice: a candle-lit great fir, a snowy village, the long night. */
    private fun december() {
        sky(rgb(0x080418), rgb(0x130A36), rgb(0x25145A), rgb(0x452A86), rgb(0x7A58B8))
        stars(65); moon(w / 6, h / 4, 7, rgb(0xFBF7FF), rgb(0xCFC2F2), rgb(0xA898DA), rgb(0x3F2A80), 4)
        land(ridge(18, 20 + lift, 28, 0.6f), rgb(0x2C1C64), rgb(0x5A46A0), snow = 6)
        val g = flat(9, 5, 50)
        for ((a, s) in listOf(w / 12 to 11, w / 4 to 13, w * 3 / 4 - 5 to 14, w * 7 / 8 + 2 to 11)) {
            val y = h - 9; rect(a, y - 8, s, 9, rgb(0x3A2150)); rect(a, y - 8, 2, 9, rgb(0x6C4684)); rect(a + 3, y - 5, 2, 3, GOLD); rect(a + s - 5, y - 5, 2, 3, rgb(0xFFB060))
            for (i in 0..s / 2 - 1) rect(a - 1 + i, y - 9 - i, s + 2 - i * 2, 1, if (i == 0) rgb(0x8F78CC) else if (i < s / 2 - 1) rgb(0xE4D8FF) else rgb(0xFFFFFF)); rect(a + s - 4, y - 9 - s / 2, 2, 4, rgb(0x3A2150)) }
        land(g, rgb(0xA898DA), rgb(0xFBF7FF), deep = rgb(0x7E6ABC))
        val tx = cx; val top = h - 50 - min(lift, 10); val tall = h - 10 - top
        for (j in -12..12) for (i in -12..12) if (i * i + j * j < 150) mix(tx + i, top + j, rgb(0x8A6AC0), 0.3f)
        for (i in 0 until tall) { val tier = 8; val half = 1 + i * 3 / 10 + (i % tier) * 5 / tier; for (k in -half..half) set(tx + k, top + i, if (k < -half / 3 && dither(k and 255, i, 0.7f)) rgb(0x2C7A68) else if (k > half / 2) rgb(0x0E2A40) else rgb(0x184C54)); if (i % tier == tier - 1) for (k in -half..half) { if ((k + i) % 3 != 0) set(tx + k, top + i, rgb(0xE4D8FF)); if (k % 4 == 0) set(tx + k, top + i - 1, rgb(0xFFFFFF)) } }
        for (i in 6 until tall step 3) { val half = i * 3 / 10 + (i % 8) * 5 / 8; val k = ((i * 11) % (half * 2 + 1)) - half; val c = listOf(GOLD, rgb(0xFF8A4C), rgb(0xF0476B), rgb(0x8FD8FF))[i / 3 % 4]; set(tx + k, top + i, c); set(tx + k, top + i - 1, rgb(0xFFF0AE)); val k2 = -k / 2 + 2; set(tx + k2, top + i + 1, GOLD) }
        rect(tx - 1, h - 10, 4, 4, rgb(0x482740))
        rect(tx, top - 6, 1, 9, rgb(0xFFF0AE)); rect(tx - 4, top - 2, 9, 1, rgb(0xFFF0AE)); rect(tx - 2, top - 3, 5, 3, GOLD); rect(tx - 1, top - 4, 3, 5, rgb(0xFFF0AE))
        land(flat(3, 4, 30), rgb(0xCFC2F2), rgb(0xFFFFFF), deep = rgb(0xA898DA))
    }

    /** The castle of the year on its cliff under a huge moon. */
    private fun castle() {
        sky(rgb(0x080418), rgb(0x150B3A), rgb(0x2A1763), rgb(0x4C2C92), rgb(0x7E52C0))
        stars(70); val rad = 23 + lift / 6
        moon(cx + 4, h - 38 - lift / 3, rad, rgb(0xF6EEFF), rgb(0xD0BCF6), rgb(0xA88EE0), rgb(0x7450BE))
        cloud(4, h / 2 - 6, w / 4, rgb(0x6C4CAE), rgb(0x4A3088), rgb(0x362070)); cloud(w * 3 / 4, h / 2 - 12, w / 4, rgb(0x6C4CAE), rgb(0x4A3088), rgb(0x362070))
        land(ridge(16, 16 + lift / 2, 26, 0.7f), rgb(0x2E1B66), rgb(0x5A3CA0)); mist(h - 24, 10, rgb(0x6C4CAE), 0.35f)
        val b = rgb(0x2A1A54); val l = rgb(0x6A4CB0); val d = rgb(0x140A2E); val roof = rgb(0x3E1E70); val y = h - 12
        for (x in cx - 50..cx + 50) { val t = h - 16 + (abs(x - cx) / 11f * abs(x - cx) / 22f).toInt() + (x * 7 % 3); for (j in t until h) set(x, j, if (j == t) l else if ((x * 5 + j * 3) % 11 == 0) rgb(0x3A2670) else if (x < cx - 20) rgb(0x24154C) else d) }
        tower(cx - 31, y, 7, 16, b, l, d); tower(cx + 26, y, 7, 18, b, l, d, roof); tower(cx - 21, y, 8, 25, b, l, d, roof); tower(cx + 13, y, 8, 22, b, l, d)
        rect(cx - 26, y - 11, 56, 11, b); for (i in cx - 26..cx + 29 step 4) { rect(i, y - 13, 2, 2, l) }; rect(cx - 26, y - 11, 56, 1, l)
        tower(cx - 6, y, 13, 30, b, l, d, 0, GOLD); tower(cx - 3, y - 30, 7, 9, b, l, d, roof)
        rect(cx - 2, y - 8, 5, 8, rgb(0x0A0516)); rect(cx - 1, y - 9, 3, 1, rgb(0x0A0516)); rect(cx - 1, y - 6, 3, 6, rgb(0xCF8A2E)); rect(cx, y - 5, 1, 5, rgb(0xFFF0AE))
        rect(cx + 1, y - 55, 5, 3, rgb(0xF0476B)); set(cx + 6, y - 54, rgb(0xF0476B))
        for (i in 0..7) rect(cx - 1 + (sin(i * 0.9) * 3).toInt(), y + i, 3 + i / 2, 1, rgb(0x5A46A0))
        bat(cx - 34, h - 50, rgb(0x0A0516)); bat(cx + 33, h - 44, rgb(0x0A0516)); bat(cx + 43, h - 52, rgb(0x0A0516)); bat(cx - 14, h - 56 - lift / 3, rgb(0x0A0516))
        val f = flat(3, 5, 40); forest(f, 6, 9, rgb(0x0E0724), rgb(0x24154C), skip = cx - 22..cx + 22); land(f, rgb(0x0E0724), rgb(0x24154C))
    }

    /** A clock tower at eleven over sleeping roofs. */
    private fun midnight() {
        sky(rgb(0x04020D), rgb(0x0A0520), rgb(0x160B3C), rgb(0x2A165E), rgb(0x4A2A88))
        stars(48, 0.9f); moon(w / 5, h / 4 + 1, 9, rgb(0xFFF0AE), rgb(0xF5C451), rgb(0xCF8A2E), rgb(0x35207A), 5)
        fun roofs(y0: Int, body: Int, lit: Int, roof: Int, odds: Int) { var x = -3; while (x < w) { val rw = 9 + r.nextInt(8); val t = y0 - r.nextInt(8); rect(x, t, rw, h - t, body); rect(x, t, 1, h - t, lit); for (i in 0..rw / 2) rect(x - 1 + i, t - 1 - i, rw + 2 - i * 2, 1, if (i % 3 == 2) lit else roof); if (r.nextInt(3) == 0) rect(x + rw - 4, t - rw / 2 - 2, 2, 5, body); var wy = t + 3; while (wy < h) { for (k in 2 until rw - 2 step 4) if (r.nextInt(odds) == 0) rect(x + k, wy, 2, 2, if (r.nextBoolean()) GOLD else rgb(0xCF8A2E)); wy += 5 }; x += rw + 1 } }
        roofs(h - 20, rgb(0x1C1046), rgb(0x3A2670), rgb(0x2A1858), 4); mist(h - 26, 10, rgb(0x4A2A88), 0.3f)
        val tx = cx + w / 9; val top = h - 46 - min(lift, 16); val b = rgb(0x2A1A54); val l = rgb(0x7552B8); val d = rgb(0x140A2E)
        rect(tx - 10, top, 21, h - top, b); rect(tx - 10, top, 3, h - top, l); rect(tx + 7, top, 4, h - top, d)
        repeat(40) { val x = tx - 6 + r.nextInt(12); val y = top + 24 + r.nextInt(max(1, h - top - 24)); rect(x, y, 2, 1, rgb(0x3E2878)) }
        rect(tx - 12, top - 2, 25, 2, l); rect(tx - 12, top, 25, 1, d); rect(tx - 12, top + 22, 25, 2, l); rect(tx - 12, top + 24, 25, 1, d)
        for (i in 0..15) { val half = 11 - i * 11 / 16; rect(tx - half, top - 3 - i, half * 2 + 1, 1, if (i % 4 == 3) rgb(0x24124C) else rgb(0x4B2A80)); rect(tx - half, top - 3 - i, half / 2 + 1, 1, rgb(0x7E52C0)) }; rect(tx, top - 23, 1, 5, GOLD)
        for (j in -16..16) for (i in -16..16) { val q = i * i + j * j; val X = tx + i; val Y = top + 11 + j; if (q > 82 && q < 250) mix(X, Y, rgb(0x9A5A48), 0.45f * (1 - (q - 82) / 180f)); if (q <= 82) set(X, Y, if (q > 62) rgb(0xCF8A2E) else if (q > 46 && (abs(i) < 1 || abs(j) < 1)) rgb(0x8C4A22) else if (i + j > 7) rgb(0xF5D88A) else rgb(0xFFF6D0)) }
        rect(tx, top + 5, 1, 7, rgb(0x1C0D28)); for ((a, b) in listOf(-1 to -1, -2 to -2, -2 to -3, -3 to -4)) set(tx + a, top + 11 + b, rgb(0x1C0D28))
        rect(tx - 2, top + 30, 5, 7, rgb(0x0A0516)); rect(tx - 1, top + 29, 3, 8, rgb(0xCF8A2E)); rect(tx, top + 29, 1, 8, rgb(0xFFF0AE))
        roofs(h - 8, rgb(0x0D0726), rgb(0x24154C), rgb(0x180D38), 4)
        // A cat on the roof.
        val c = rgb(0x04020D); val kx = w / 4; val ky = h - 20; rect(kx, ky, 5, 5, c); rect(kx + 1, ky - 4, 4, 4, c); set(kx + 1, ky - 5, c); set(kx + 4, ky - 5, c); set(kx + 2, ky - 3, GOLD); set(kx + 4, ky - 3, GOLD); rect(kx - 3, ky + 4, 3, 1, c); rect(kx - 4, ky + 1, 1, 3, c); rect(kx - 6, ky + 5, 16, h, rgb(0x0D0726)); rect(kx - 7, ky + 5, 18, 1, rgb(0x3A2670))
    }

    companion object {
        private val GOLD = rgb(0xF5C451)
        private val CROSS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        private val CRATERS = listOf(Triple(-4, -3, 2.2f), Triple(3, 1, 2.8f), Triple(-2, 5, 1.6f), Triple(4, -5, 1.4f), Triple(-6, 2, 1.1f))
    }
}
