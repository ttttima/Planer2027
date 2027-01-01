package com.tima.planer2027.ui.pixel

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** One pixel that changes between frames. */
internal class Spark(val x: Int, val y: Int, val color: Int)

/**
 * The night landscapes, painted pixel by pixel. Free of Android classes, so tests can look at them.
 * The same scene and size always give the same picture. Ground is anchored to the bottom and the motif sits in the
 * middle band, so any width from about 100 and any height from [MIN_HEIGHT] works; taller pictures get more sky.
 */
internal object SceneArt {
    const val WIDTH = 180
    const val MIN_HEIGHT = 64
    private const val TALL = 240
    private const val FLAT = 42

    /** How a view of [w] x [h] device pixels is covered: size of an art pixel, and the art size (may be taller than the view). */
    class Fit(val scale: Int, val w: Int, val h: Int) {
        /** Where the picture starts in the view, 0 or less. Motifs sit a little below the middle, so more sky than ground is cut. */
        fun left(viewW: Int) = (viewW - w * scale) / 2
        fun top(viewH: Int) = (viewH - h * scale) * 3 / 5
    }
    fun fit(w: Int, h: Int): Fit {
        // Whole device pixels per art pixel, so that every art pixel is equally big. Tall views get bigger ones, or the motif would drown in sky.
        // Flat wide views get smaller ones, so that the motif still fits in.
        val scale = maxOf(min((w + WIDTH / 2) / WIDTH, h / FLAT), h / TALL, 1)
        return Fit(scale, max((w + scale - 1) / scale, 96), max((h + scale - 1) / scale, MIN_HEIGHT))
    }

    fun render(scene: Scene, w: Int, h: Int, look: Look = Look.MIDNIGHT): IntArray {
        val px = Painter(scene, w, h, look).paint()
        if (look.mono) { val star = Dye(look).star; for (i in px.indices) px[i] = grey(px[i], look, star) }
        return px
    }

    /** The monochrome looks are the purple picture in greys, for WHITE turned over like a negative. [star] stays one of a kind, to twinkle. */
    private fun grey(c: Int, look: Look, star: Int): Int {
        val light = ((c shr 16 and 255) * 30 + (c shr 8 and 255) * 59 + (c and 255) * 11) / 100
        val g = (if (look == Look.WHITE) 250 - light * 11 / 20 else light) and 0xFE
        return rgb(g shl 16 or (g shl 8) or if (c == star) g + 1 else g)
    }

    /** What moves on top of the picture [base]: twinkling stars, drifting snow, petals and fireflies. Frame 0 is the still picture. */
    class Motion(private val scene: Scene, base: IntArray, private val w: Int, private val h: Int, private val look: Look = Look.MIDNIGHT) {
        private val dye = Dye(look)
        private val stars = (if (look.mono) grey(dye.star, look, dye.star) else dye.star).let { star -> base.indices.filter { base[it] == star } }

        fun frame(frame: Int): List<Spark> {
            val r = Random(scene.ordinal * 31 + 7)
            val out = ArrayList<Spark>()
            for (i in stars) if ((i * 7 + frame) % 11 == 0) out += Spark(i % w, i / w, dye.starDim)
            fun fall(near: Int, far: Int, share: Int, dx: Int, sway: Int) = repeat(min(w * h / share, 90)) { k ->
                val x = r.nextInt(w) + frame * dx + (sin((frame + k * 5) * 0.5) * sway).toInt()
                out += Spark(x.mod(w), (r.nextInt(h) + frame * (1 + k % 2)).mod(h), if (k % 2 == 1) near else far)
            }
            when (scene) {
                Scene.JANUARY, Scene.DECEMBER -> fall(dye.snow, dye.snowFar, 300, 0, 2)
                Scene.MAY -> fall(dye.petal, dye.petalFar, 520, 1, 1)
                Scene.JUNE, Scene.MIDNIGHT -> if (scene == Scene.JUNE || look == Look.FOREST) repeat(18) { k ->
                    val x = r.nextInt(w) + (sin(frame * 0.25 + k) * 3).toInt()
                    val y = h - 10 - r.nextInt(30) + (cos(frame * 0.2 + k * 2) * 2).toInt()
                    if ((frame + k * 3) % 9 < 6 && x in 0 until w && y in 0 until h) out += Spark(x, y, FIREFLY)
                }
                else -> Unit
            }
            return if (look.mono) out.map { Spark(it.x, it.y, grey(it.color, look, 0)) } else out
        }
    }

    val FIREFLY = rgb(0xFFD08A)
}

internal fun rgb(c: Int): Int = c or (0xFF shl 24)

private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

private fun ramp(vararg c: Int) = IntArray(c.size) { rgb(c[it]) }

/** What one [look] is painted with. */
private class Dye(look: Look) {
    private val forest = look == Look.FOREST
    /** WHITE is a negative: a dark moon comes out bright. */
    private val dark = if (look == Look.WHITE) ramp(0x3A3A3A, 0x282828, 0x181818, 0x0A0A0A, 0x000000) else null
    private fun pick(midnight: IntArray, woods: IntArray) = if (forest) woods else midnight
    private fun pick(midnight: Int, woods: Int) = rgb(if (forest) woods else midnight)

    /** Night from near black over the main colour to the faint light of the horizon. Everything but small details is a step of this. */
    val night = pick(
        ramp(0x0E0619, 0x140922, 0x1B0E2E, 0x24133D, 0x2F194E, 0x3C2061, 0x4C2976, 0x5F348A, 0x75419B, 0x8F50A6, 0xAB62AC, 0xC67BB4),
        ramp(0x07110B, 0x0A1810, 0x0F2216, 0x142D1D, 0x1B3A25, 0x24492E, 0x2F5B39, 0x3E7047, 0x548655, 0x719C62, 0x95B071, 0xBCC488),
    )
    /** Snow and moonlit mist at night. */
    val frost = pick(
        ramp(0x24163F, 0x32204F, 0x432D66, 0x573D7E, 0x6E5197, 0x8768AE, 0xA284C4, 0xBDA3D8, 0xD6C2E9, 0xEBDFF6),
        ramp(0x1A3024, 0x274233, 0x385644, 0x4C6C58, 0x63836E, 0x7D9B86, 0x9AB4A0, 0xB7CCBA, 0xD3E2D2, 0xECF4E8),
    )
    val star = pick(0xE6D6F5, 0xEAF2DC)
    val starDim = pick(0x6E4C90, 0x54795C)
    val snow = pick(0xDCCBEE, 0xDDEADB)
    val snowFar = pick(0x8C6CAE, 0x7B9B84)
    val petal = pick(0xE59CC8, 0xF0CDBB)
    val petalFar = pick(0x9A4F92, 0x9C7464)
    val moon = dark ?: pick(ramp(0x8D64AC, 0xB18FCB, 0xCFB6E2, 0xE6D6F2, 0xF6EEFB), ramp(0x8C9A74, 0xB2BD94, 0xD2D8B4, 0xE9EBD0, 0xF9F9E8))
    val roseMoon = dark ?: pick(ramp(0x9A5FA4, 0xC48BC2, 0xDFB2D6, 0xF0D2E6, 0xFBEDF5), moon)
    val harvest = dark ?: pick(ramp(0x9C5A80, 0xC57F80, 0xDFA287, 0xF0C39A, 0xFADDB8), ramp(0x9A7844, 0xC49B5C, 0xDFBC7E, 0xF0D69E, 0xFBECC6))
    val fogMoon = dark ?: pick(ramp(0x7A5A98, 0x9478AE, 0xAA90C0, 0xBFA8D2, 0xD0BEDF), ramp(0x6A8270, 0x859B88, 0x9EB19F, 0xB5C5B4, 0xCBD7C9))
    /** From the foot of the curtain to its top. */
    val aurora = pick(ramp(0xBBA8F4, 0x9C80E6, 0x8C58CE, 0x9844B4, 0x8C3490), ramp(0xB6F7C4, 0x74E39B, 0x45C184, 0x2D9A80, 0x276F72))
    val trail = pick(ramp(0x3C2061, 0x5F348A, 0x8C5EB0, 0xBC96D6, 0xE6D6F5), ramp(0x24492E, 0x3E7047, 0x6F9A70, 0xAFCBA4, 0xEAF2DC))
    val blossom = pick(ramp(0x6A2C72, 0x944390, 0xBC62A8, 0xDB8CC2, 0xF2C4E0), ramp(0x6E4A42, 0x9C6E62, 0xC8988A, 0xE6C0B0, 0xF8E4D8))
    val field = pick(ramp(0x1C0E2E, 0x2B163C, 0x40204C, 0x5C2E58, 0x824A62), ramp(0x1A1C0E, 0x2E2C15, 0x4A411D, 0x6C5C29, 0x937C3C))
    val leaves = pick(ramp(0x2E1436, 0x4C1F48, 0x722F54, 0x9E4C58, 0xCB7E62), ramp(0x382212, 0x5A3719, 0x845120, 0xB0722C, 0xDB9D48))
    val plum = pick(ramp(0x2A143A, 0x421E50, 0x602A64, 0x863C74, 0xB05C90), ramp(0x22331A, 0x364B22, 0x52692C, 0x75883A, 0xA2AC55))
    val leaf = pick(ramp(0xD08058, 0xB05060, 0x7C3858), ramp(0xDB9D48, 0xB0722C, 0x74481F))
    /** Trunks and branches; null where trees are only silhouettes. */
    val bark: IntArray? = if (forest) ramp(0x2B1C10, 0x3D2917, 0x523820, 0x6A4A2C, 0x84603B, 0x9E784E) else null

    /** A small detail given in purple, as light in the colours of this look. */
    fun of(c: Int): Int {
        if (!forest) return rgb(c)
        val light = ((c shr 16 and 255) * 30 + (c shr 8 and 255) * 59 + (c and 255) * 11) / 25500f
        val i = LIGHTS.indexOfLast { it.first <= light }.coerceIn(0, LIGHTS.size - 2)
        val (a, from) = LIGHTS[i]; val (b, to) = LIGHTS[i + 1]; val t = ((light - a) / (b - a)).coerceIn(0f, 1f)
        fun f(s: Int) = ((from shr s and 255) * (1 - t) + (to shr s and 255) * t).toInt() shl s
        return rgb(f(16) or f(8) or f(0))
    }
    private companion object {
        val LIGHTS = listOf(0f to 0x07110B, 0.15f to 0x1B3A25, 0.38f to 0x54795C, 0.6f to 0x93AF96, 0.85f to 0xD6E5D0, 1f to 0xFBFDF6)
    }
}

private class Painter(private val scene: Scene, private val w: Int, private val h: Int, private val look: Look) {
    private val dye = Dye(look)
    private val px = IntArray(w * h)
    private val r = Random(2027 * 100 + scene.ordinal)
    private val cx = w / 2
    /** Extra height over the basic 64 that hills may use, so tall pictures are not all sky. */
    private val lift = min(h - 64, 48)
    /** Where the light comes from: slopes that face it are brighter. */
    private var lightX = w / 3
    /** Light in the sky, in steps of [night]. */
    private val sky = FloatArray(w * h)
    /** Winter leans to blue and autumn to red, all within the one main colour. */
    private val night = when (scene) {
        Scene.JANUARY, Scene.FEBRUARY, Scene.DECEMBER -> tint(dye.night, 0.88f, 1.02f, 1.08f)
        Scene.MARCH, Scene.APRIL, Scene.NOVEMBER -> tint(dye.night, 0.93f, 1.03f, 1.02f)
        Scene.SEPTEMBER, Scene.OCTOBER -> tint(dye.night, 1.1f, 1f, 0.92f)
        Scene.MAY -> tint(dye.night, 1.06f, 0.98f, 1f)
        else -> dye.night
    }
    private val frost = dye.frost

    private fun tint(c: IntArray, kr: Float, kg: Float, kb: Float) = IntArray(c.size) { i ->
        fun f(s: Int, k: Float) = min(255, ((c[i] shr s and 255) * k).toInt()) shl s
        rgb(f(16, kr) or f(8, kg) or f(0, kb))
    }
    private fun get(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) px[y * w + x] else 0
    private fun set(x: Int, y: Int, c: Int) { if (x in 0 until w && y in 0 until h) px[y * w + x] = c }
    private fun rect(x: Int, y: Int, rw: Int, rh: Int, c: Int) { for (j in y until y + rh) for (i in x until x + rw) set(i, j, c) }
    private fun bayer(x: Int, y: Int) = (BAYER[(y and 3) * 4 + (x and 3)] + 0.5f) / 16
    /** Draws for a [level] 0..1 share of the pixels, in an ordered pattern. */
    private fun mix(x: Int, y: Int, c: Int, level: Float) { if (level > bayer(x, y)) set(x, y, c) }
    /** Step [v] of a colour [ramp]: flat bands with a dithered edge, not noise everywhere. */
    private fun tone(x: Int, y: Int, ramp: IntArray, v: Float): Int = ramp[(v + 0.5f + (bayer(x, y) - 0.5f) * 0.5f).toInt().coerceIn(0, ramp.size - 1)]
    private fun put(x: Int, y: Int, ramp: IntArray, v: Float) = set(x, y, tone(x, y, ramp, v))

    private fun hash(i: Int, j: Int, seed: Int): Float {
        var n = i * 374761393 + j * 668265263 + seed * 1274126177
        n = (n xor (n ushr 13)) * 1274126177
        return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
    }
    private fun noise(x: Float, y: Float, seed: Int): Float {
        val i = kotlin.math.floor(x).toInt(); val j = kotlin.math.floor(y).toInt()
        var f = x - i; var g = y - j
        f = f * f * (3 - 2 * f); g = g * g * (3 - 2 * g)
        return (hash(i, j, seed) * (1 - f) + hash(i + 1, j, seed) * f) * (1 - g) + (hash(i, j + 1, seed) * (1 - f) + hash(i + 1, j + 1, seed) * f) * g
    }
    private fun fbm(x: Float, y: Float, seed: Int) = noise(x, y, seed) * 0.55f + noise(x * 2.1f, y * 2.1f, seed + 1) * 0.3f + noise(x * 4.3f, y * 4.3f, seed + 2) * 0.15f

    // The sky is light first and colour last, so glow, clouds and mist blend like one painting.

    /** From [top] at the upper edge to [low] at the [horizon]; the glow gathers close to it. */
    private fun dusk(horizon: Int, top: Float, low: Float, curve: Float = 2.2f) {
        for (y in 0 until h) { val t = min(y.toFloat() / horizon, 1f).pow(curve); for (x in 0 until w) sky[y * w + x] = top + (low - top) * t }
    }
    private fun glow(gx: Int, gy: Int, rad: Int, strength: Float, flat: Float = 1f) {
        for (y in 0 until h) for (x in 0 until w) {
            val d = sqrt(((x - gx) * (x - gx)).toFloat() + (y - gy) * (y - gy) * flat * flat) / rad
            if (d < 1) sky[y * w + x] += strength * (1 - d) * (1 - d)
        }
    }
    /** Long soft clouds around [y]; [gain] below 0 makes them darker than the sky. */
    private fun clouds(y: Int, rows: Int, cover: Float, gain: Float, wide: Float = 30f, seed: Int = 0) {
        for (j in max(0, y - rows) until min(h, y + rows)) for (i in 0 until w) {
            val env = 1 - abs(j - y).toFloat() / rows
            fun density(yy: Int) = fbm(i / wide, yy / (wide / 5f), scene.ordinal * 50 + seed) * (0.55f + 0.45f * env) - (1 - cover)
            val d = density(j)
            // The upper edge catches the light.
            if (d > 0) sky[j * w + i] += gain * min(1f, d * 7) + if (density(j - 2) <= 0) abs(gain) * 0.55f else 0f
        }
    }
    private fun paintSky() { for (y in 0 until h) for (x in 0 until w) put(x, y, night, min(sky[y * w + x], 11f)) }

    private fun stars(density: Int, until: Int) {
        repeat(w * max(until, 1) / density) {
            val x = r.nextInt(w); val y = (r.nextFloat().pow(1.3f) * until).toInt()
            if (sky[y.coerceIn(0, h - 1) * w + x] > 6.2f) return@repeat
            val k = r.nextInt(10)
            set(x, y, if (k < 2) dye.star else if (k < 6) dye.of(0x9A78BC) else dye.of(0x5E4080))
            if (k == 0 && r.nextInt(3) == 0) for ((a, b) in CROSS) set(x + a, y + b, dye.of(0x6E4C90))
        }
    }

    /** In a tall picture, which lies behind the day score, a moon moves to the edge: the middle belongs to the text. */
    private fun aside(x: Int) = if (h * 10 < w * 11) x else if (x < w / 2) w / 9 else w - w / 9

    /** A large soft moon. [shade] 0 is full; more moves the shadow in from the right. */
    private fun moon(mx: Int, my: Int, rad: Int, ramp: IntArray = dye.moon, shade: Float = 0f) {
        lightX = mx
        for (y in my - rad..my + rad) for (x in mx - rad..mx + rad) {
            val dx = (x - mx).toFloat(); val dy = (y - my).toFloat()
            if (dx * dx + dy * dy > rad * rad + rad * 0.4f) continue
            if (shade > 0) { val ex = dx - rad * shade; val ey = dy + rad * shade * 0.35f; if (ex * ex + ey * ey < rad * rad * 0.9f) continue }
            val seas = ((fbm(x * 3.4f / rad + 9, y * 3.4f / rad + 3, 77) - 0.5f) * 6).coerceIn(0f, 1.3f)
            put(x, y, ramp, 3.3f - (dx + dy * 1.1f) / rad * 0.95f - seas - max(0f, (dx * dx + dy * dy) / (rad * rad) - 0.72f) * 2.2f)
        }
    }

    /** A soft skyline: [base] above the bottom, rising up to [amp], about [period] wide. Returns y for each x. */
    private fun hills(base: Int, amp: Int, period: Int, rough: Float = 0.12f): IntArray {
        val s = r.nextInt(10000)
        return IntArray(w) { x ->
            val u = (x - cx).toFloat() / period + 100
            val v = noise(u, 0f, s) * (1 - rough) + noise(u * 2.7f, 5f, s) * rough * 0.7f + noise(u * 6.5f, 9f, s) * rough * 0.3f
            h - base - (v * amp).toInt()
        }
    }

    /** Fills below [top] with step [v]: a faint rim of light, and mist of step [foot] gathering [deep] pixels further down. */
    private fun land(top: IntArray, v: Float, rim: Float = 1f, foot: Float = v, deep: Int = 14, ramp: IntArray = night) {
        for (x in 0 until w) {
            val slope = (top[max(0, x - 4)] - top[min(w - 1, x + 4)]) / 4f * ((x - lightX) / 24f).coerceIn(-1f, 1f)
            for (y in max(top[x], 0) until h) {
                val d = y - top[x]
                val edge = if (d == 0) rim else if (d < 4) rim * 0.4f * (1 - d / 4f) else 0f
                val side = slope.coerceIn(-1f, 1f) * rim * max(0f, 1 - d / 13f)
                put(x, y, ramp, v + edge + side + (foot - v) * min(1f, d.toFloat() / deep))
            }
        }
    }

    /** Still water from [y0] down: the picture above, upside down, darker and slightly stirred. */
    private fun water(y0: Int, dim: Float = 1.6f, stretch: Float = 1.15f, stir: Float = 1f) {
        val above = px.copyOf()
        for (y in y0 until h) for (x in 0 until w) {
            val d = y - y0
            val from = (y0 - 1 - d * stretch).toInt().coerceAtLeast(0)
            val sway = (sin(d * 1.9f + sin(x * 0.05f) * 2) * (0.4f + d * 0.09f) * stir).toInt()
            val c = above[from * w + (x + sway).coerceIn(0, w - 1)]
            set(x, y, if (d == 0) tone(x, y, night, 5.2f) else darker(c, x, y, dim + if ((y * 5 + x / 11) % 7 == 0) 0.7f else 0f))
        }
        // Thin lines of light on the surface.
        repeat(w * (h - y0) / 130) { val y = y0 + 2 + r.nextInt(max(1, h - y0 - 2)); val x = r.nextInt(w); for (i in 0..3 + r.nextInt(8)) mix(x + i, y, night[6], 0.7f) }
    }
    /** [c] some steps down its ramp; other colours are simply dimmed. */
    private fun darker(c: Int, x: Int, y: Int, steps: Float): Int {
        val i = night.indexOf(c); if (i >= 0) return tone(x, y, night, max(0.6f, i - steps * (0.5f + i / 11f)))
        fun f(s: Int, k: Float) = ((c shr s and 255) * k).toInt() shl s
        return if (look == Look.FOREST) rgb(f(16, 0.5f) or f(8, 0.6f) or f(0, 0.52f)) else rgb(f(16, 0.58f) or f(8, 0.46f) or f(0, 0.62f))
    }
    /** The broken path of light below a moon at [mx]. */
    private fun path(mx: Int, y0: Int, wide: Int, ramp: IntArray = dye.moon) {
        for (y in y0 + 1 until h) {
            val d = (y - y0).toFloat() / max(8, h - y0)
            val half = wide * (0.55f + 0.5f * d) * (0.45f + 0.55f * hash(y, 3, 5))
            if (hash(y, 8, 1) < 0.2f) continue
            val shift = (hash(y, 1, 9) - 0.5f) * wide * 0.5f
            for (x in (mx + shift - half).toInt()..(mx + shift + half).toInt()) {
                val e = 1 - abs(x - mx - shift) / (half + 0.5f)
                if (e * 1.25f > bayer(x, y)) set(x, y, tone(x, y, ramp, 0.3f + e * 2.1f - d * 0.8f))
            }
        }
    }

    private fun pine(x: Int, base: Int, tall: Int, v: Float, snow: Float = -1f) {
        val dark = { X: Int, Y: Int -> tone(X, Y, night, v) }
        // Where bark has a colour the crown sits higher, so that the trunk shows. Far trunks are paler.
        val bark = dye.bark; val stem = if (bark == null) 0 else max(1, tall / 6)
        if (bark == null) rect(x, base - 1, 1, 3, dark(x, base))
        else for (k in 0..stem + 4) for (i in 0..tall / 18) put(x + i, base - stem - 3 + k, bark, 1.3f + v * 0.7f - i * 0.8f)
        for (i in 0 until tall) {
            val y = base - stem - tall + i; val tier = max(3, (tall + 2) / 5)
            val half = i * 0.2f + (i % tier) * (0.8f + tall / 14f) / (tier - 1) - 0.2f
            for (dx in -half.toInt()..half.toInt()) {
                val lit = snow >= 0 && (i < 2 || tall > 10 && dx <= half * 0.4f && i % tier >= tier - 2 && hash(x + dx, y, 2) < (if (i % tier == tier - 1) 0.8f else 0.35f))
                set(x + dx, y, if (lit) tone(x + dx, y, frost, snow - max(0, dx) * 0.5f) else dark(x + dx, y))
            }
        }
    }
    private fun forest(top: IntArray, step: Int, tall: Int, v: Float, snow: Float = -1f, keep: (Int) -> Boolean = { true }) {
        var x = r.nextInt(step)
        while (x < w) {
            val t = (tall * (0.55f + 0.6f * r.nextFloat())).toInt()
            if (keep(x)) pine(x, top[x] + 2, t, v, snow)
            x += step / 2 + 1 + r.nextInt(step)
        }
    }
    /** Round trees far away, as one soft line of crowns. */
    private fun grove(top: IntArray, tall: Int, v: Float, rim: Float = 0.8f) {
        val s = r.nextInt(999)
        land(IntArray(w) { x -> top[x] - ((noise(x / 5f, 0f, s) * 0.6f + noise(x / 17f, 3f, s) * 0.7f + noise(x / 2f, 7f, s) * 0.15f) * tall).toInt() }, v, rim)
        dye.bark?.let { b -> var x = r.nextInt(5); while (x < w) { for (k in 1..1 + tall / 4) put(x, top[x] - k, b, 1.2f + v * 0.5f); x += 4 + r.nextInt(6) } }
    }

    private fun line(x0: Float, y0: Float, x1: Float, y1: Float, c: Int, thick: Int = 1) {
        val n = max(abs(x1 - x0), abs(y1 - y0)).toInt().coerceAtLeast(1)
        for (i in 0..n) rect((x0 + (x1 - x0) * i / n).toInt(), (y0 + (y1 - y0) * i / n).toInt(), thick, if (thick > 2) 2 else 1, c)
    }
    private fun branch(x: Float, y: Float, angle: Double, len: Float, thick: Int, c: Int, tips: MutableList<Pair<Int, Int>>? = null) {
        if (len < 2.5f) { tips?.add(x.toInt() to y.toInt()); return }
        val x1 = x + (cos(angle) * len).toFloat(); val y1 = y - (sin(angle) * len).toFloat()
        line(x, y, x1, y1, c, thick)
        val spread = 0.3 + r.nextDouble() * 0.3
        branch(x1, y1, angle + spread, len * (0.68f + r.nextFloat() * 0.12f), max(1, thick - 1), c, tips)
        branch(x1, y1, angle - spread, len * (0.66f + r.nextFloat() * 0.14f), max(1, thick - 1), c, tips)
    }
    private fun spot(x: Int, y: Int, c: Int, rad: Int, level: Float) {
        for (j in -rad..rad) for (i in -rad..rad) { val d = sqrt((i * i + j * j).toFloat()) / (rad + 0.5f); if (d < 1) blend(x + i, y + j, c, level * (1 - d)) }
    }
    /** Lays [c] over a pixel in eighths, so that glows stay soft without many colours. */
    private fun blend(x: Int, y: Int, c: Int, level: Float) {
        val k = (level * 8 + bayer(x, y)).toInt().coerceIn(0, 8); val old = get(x, y)
        fun f(s: Int) = ((old shr s and 255) * (8 - k) + (c shr s and 255) * k) / 8 shl s
        set(x, y, rgb(f(16) or f(8) or f(0)))
    }
    private fun crown(x: Int, y: Int, rad: Int, ramp: IntArray, bright: Float) {
        for (j in -rad..rad) for (i in -rad - 1..rad + 1) {
            val d = sqrt((i * i * 0.85f + j * j)) / rad + (hash(x + i, y + j, 6) - 0.5f) * 0.35f
            if (d < 1) put(x + i, y + j, ramp, bright - (i * 0.7f + j) / rad * 1.3f + (hash(x + i, y + j, 8) - 0.5f) * 1.4f)
        }
    }

    fun paint(): IntArray {
        when (scene) {
            Scene.JANUARY -> january(); Scene.FEBRUARY -> february(); Scene.MARCH -> march(); Scene.APRIL -> april()
            Scene.MAY -> may(); Scene.JUNE -> june(); Scene.JULY -> july(); Scene.AUGUST -> august()
            Scene.SEPTEMBER -> september(); Scene.OCTOBER -> october(); Scene.NOVEMBER -> november(); Scene.DECEMBER -> december()
            Scene.HORIZON -> horizon(); Scene.MIDNIGHT -> if (look == Look.FOREST) clearing() else midnight()
        }
        return px
    }

    /** Quiet hills under deep snow. */
    private fun january() {
        val mx = aside(w * 3 / 10); val my = h - 42 - lift / 2
        dusk(h - 24, 1f, 7.2f); glow(mx, my, 46, 3f); clouds(my + 8, 9, 0.52f, 1f)
        paintSky(); stars(70, h - 40); moon(mx, my, 9)
        land(hills(21, 26 + lift / 2, 34, 0.3f), 2f, 1.3f, 3.8f, 18, frost)
        val mid = hills(14, 16, 42); forest(mid, 5, 9, 2f, keep = { noise(it / 13f, 0f, 3) > 0.42f }); land(mid, 2.2f, 1.6f, 3.6f, 14, frost)
        val near = hills(5, 15, 54)
        for ((a, t) in listOf(w * 3 / 4 to 22, w * 3 / 4 + 9 to 15, w * 3 / 4 - 8 to 12, w / 8 to 17, w / 8 - 8 to 11)) pine(a, near[a] + 2, t, 0.8f, 4.6f)
        land(near, 3.9f, 2.2f, 1.4f, 15, frost)
    }

    /** Northern lights over a frozen lake. */
    private fun february() {
        val shore = h - 20
        dusk(shore, 0.6f, 4.6f); paintSky(); stars(55, shore - 8)
        for (band in 1 downTo 0) for (x in 0 until w) {
            val u = x * 180f / w
            val foot = shore - 17 - band * 13 - lift / 3 + (sin(u * 0.04 + band * 2.6 + 0.6) * 6 + sin(u * 0.1 + band * 2) * 2).toInt()
            // Rays of different length, and places where the curtain thins out.
            val len = 17 + lift / 2 + (noise(x / 2.2f, 0f, band) * 9 + noise(x / 9f, 4f, band) * 12).toInt()
            val power = ((noise(x / 24f, 9f, band + 4) * 1.5f - 0.12f) * (0.72f + 0.45f * noise(x / 1.7f, 2f, band))).coerceIn(0f, 1f) * (1f - band * 0.3f)
            for (i in -2 until len) {
                val q = i.toFloat() / len; val k = (1 - max(0f, q)).pow(1.3f) * power * if (i < 0) 0.35f else 1f
                blend(x, foot - i, dye.aurora[min(4, (q * 5.5f + bayer(x, foot - i) - 0.4f).toInt().coerceAtLeast(0))], k * 0.95f)
            }
        }
        land(hills(23, 15 + lift / 2, 38, 0.35f), 2.6f, 1.2f, 3.4f)
        forest(IntArray(w) { shore - 1 }, 4, 8, 0.8f)
        water(shore, 0.9f, 2f, 0.5f)
        for ((a, b, l) in listOf(Triple(w / 6, 6, 26), Triple(w / 2, 12, 34), Triple(w * 4 / 5, 8, 22))) { // Cracks in the ice.
            line(a.toFloat(), shore + b.toFloat(), a + l * 0.6f, shore + b - 2f, frost[4]); line(a + l * 0.6f, shore + b - 2f, a + l.toFloat(), shore + b + 1f, frost[3]); line(a + l * 0.35f, shore + b - 1f, a + l * 0.6f, shore + b + 4f, frost[3]) }
    }

    /** The thaw: a stream between the last snow, and the first crocuses. */
    private fun march() {
        val mx = aside(w * 7 / 10); val my = h - 44 - lift / 2
        dusk(h - 24, 1.2f, 8.6f); glow(mx, my, 40, 2.4f); clouds(my + 12, 8, 0.55f, 1.1f)
        paintSky(); stars(110, h - 42); moon(mx, my, 8, shade = 0.55f)
        val far = hills(21, 20 + lift / 2, 42, 0.25f); land(far, 3.6f, 1f, 5.4f, 16)
        for (x in 0 until w) for (d in 0..9) if (noise(x / 7f, d / 2f, 5) + (1 - d / 9f) * 0.35f > 0.78f) put(x, far[x] + d, frost, 3.4f - d * 0.12f)
        val mid = hills(14, 9, 50); grove(mid, 5, 2.6f); land(mid, 2.9f, 0.8f, 3.6f)
        for (x in 0 until w) for (y in mid[x] until h) if (noise(x / 15f, y / 3.2f, 21) > 0.66f) put(x, y, frost, 3f + (noise(x / 4f, y / 2f, 3) - 0.5f) * 1.6f)
        // The stream widens towards us, snow along its banks.
        for (y in h - 17 until h) {
            val d = (y - (h - 17)) / 17f; val m = cx + sin(d * 4.4f + 0.4f) * 15 * (1 - d * 0.6f) - 4; val half = 1.2f + d * d * 20
            val snow = 2 + d * 5 + noise(y / 2f, 1f, 3) * 5
            for (x in (m - half - snow).toInt()..(m + half + snow).toInt()) put(x, y, frost, 4.6f - abs(x - m) / (half + snow) * 1.6f)
            for (x in (m - half).toInt()..(m + half).toInt()) put(x, y, night, if (hash(x / 6, y, 2) < 0.16f) 9f else 6f + 0.8f * d - abs(x - m) / half * 1.5f)
        }
        val bank = IntArray(w) { x -> h + 2 - (abs(x - cx + 4).toFloat() / (w / 2f)).pow(1.3f).times(11).toInt() }
        land(bank, 0.8f, 1.6f, 0.2f, 6)
        for (k in 0 until w / 5) { val x = k * 5 + 1 + r.nextInt(3); if (x < w && abs(x - cx) > w / 6 && hash(k / 4, 0, 8) < 0.75f) crocus(x, bank[x] + r.nextInt(2), 4 + r.nextInt(4), k % 4 == 1) }
    }
    private fun crocus(x: Int, y: Int, tall: Int, pale: Boolean) {
        // A closed cup on a thin stem, two leaves.
        rect(x, y - tall, 1, tall + 1, night[6]); set(x - 1, y - 1, night[5]); set(x - 2, y - 2, night[5]); set(x + 1, y, night[5]); set(x + 2, y - 1, night[5])
        val a = if (pale) rgb(0xDCC8EE) else rgb(0xB57BDC); val b = if (pale) rgb(0xA284C4) else rgb(0x7A3FB0)
        rect(x - 1, y - tall - 2, 2, 3, a); rect(x + 1, y - tall - 2, 1, 3, b); set(x, y - tall - 3, if (pale) a else b); set(x, y - tall - 2, rgb(0xE8A878)); set(x + 1, y - tall, b); set(x - 1, y - tall, b)
    }

    /** Rain on open water. */
    private fun april() {
        val shore = h - 23
        dusk(shore, 2f, 9f, 2.2f); glow(w * 3 / 5, shore, 80, 1.8f, 2.4f); clouds(h / 2 - 22, h / 2 - 4, 0.72f, -1.3f, 44f); clouds(h / 2 - 12, 14, 0.56f, 1.2f, 38f, 9)
        paintSky()
        land(hills(23, 16 + lift / 2, 40), 5.4f, 0.5f, 7f, 10); val near = hills(20, 15 + lift / 4, 34); grove(near, 3, 3f); land(near, 3f, 0.5f, 5f, 12)
        water(shore, 1.4f, 1.1f, 1.4f)
        repeat(w * h / 80) { val x = r.nextInt(w + 20); val y = r.nextInt(h) - 2; val l = 3 + r.nextInt(4); val far = r.nextInt(3) > 0; for (i in 0 until l) set(x - i / 3, y + i, if (far) night[6] else if (i == l - 1) dye.of(0xA284C4) else dye.of(0x75549A)) }
        // Rings where the drops land.
        repeat(w / 18) { k -> val x = (k * 18 + r.nextInt(11)); val y = shore + 4 + r.nextInt(h - shore - 4); val rx = 3 + (y - shore) / 4 + k % 3
            for (a in 0 until 48) { val t = a * PI / 24; val X = x + (cos(t) * rx).toInt(); val Y = y + (sin(t) * rx * 0.36).toInt(); set(X, Y, if (sin(t) > 0.2) dye.of(0x8C6CAE) else night[6]) }
            set(x, y - 2, dye.of(0xCDB6E0)) }
        for (s in 0..10) { // Reeds.
            val x = w / 14 + s * 2 + s % 3; val tall = 7 + (hash(s, 1, 1) * 11).toInt(); val tip = x + (s - 4) * 0.5f
            line(x.toFloat(), h.toFloat(), tip, h - tall.toFloat(), night[0]); if (s % 2 == 0) rect(tip.toInt(), h - tall - 4, 1, 4, night[1])
        }
    }

    /** A blossoming branch in front of the moon. */
    private fun may() {
        val mx = aside(w * 3 / 10); val my = h - 40 - lift / 2
        dusk(h - 20, 1.4f, 8.8f); glow(mx, my, 50, 2.6f); clouds(my + 12, 9, 0.52f, 1f)
        paintSky(); stars(120, h - 44); moon(mx, my, 11, dye.roseMoon)
        land(hills(17, 14 + lift / 2, 50), 4f, 0.7f, 6f, 12); val mid = hills(12, 9, 46); grove(mid, 4, 2.6f); land(mid, 2.4f, 0.6f, 3.6f); land(hills(4, 8, 60), 1f, 0.8f, 0.3f)
        // The branch comes in from the right and hangs over the valley.
        val bark = dye.bark?.get(2) ?: rgb(0x140A20); val tips = ArrayList<Pair<Int, Int>>()
        val y0 = h - 50f - lift * 0.45f; var x = w + 2f; var y = y0; var a = PI + 0.12; var t = 4
        for (k in 0..8) {
            val len = w / 17f; val x1 = x + (cos(a) * len).toFloat(); val y1 = y - (sin(a) * len).toFloat()
            line(x, y, x1, y1, bark, t); x = x1; y = y1; a += if (k % 2 == 0) 0.2 else -0.16
            if (k % 3 == 2) t = max(1, t - 1)
            tips.add(x.toInt() to y.toInt()); branch(x, y, a + (if (k % 2 == 0) -0.75 else 0.7), 7f - k * 0.35f, max(1, t - 1), bark, tips)
        }
        for ((tx, ty) in tips) if (r.nextInt(3) > 0) crown(tx, ty, 2 + r.nextInt(2), dye.blossom, 1.6f)
        for ((k, p) in tips.withIndex()) if (k % 7 == 0) flower(p.first + r.nextInt(3) - 1, p.second + r.nextInt(3) - 1)
    }
    private fun flower(x: Int, y: Int) { for ((a, b) in CROSS) set(x + a, y + b, rgb(0xF2C4E0)); set(x, y, rgb(0xC23891)) }

    /** Fireflies over tall grass. */
    private fun june() {
        val mx = aside(w * 2 / 3); val my = h - 36 - lift / 2
        dusk(h - 20, 0.8f, 7.4f); glow(mx, my, 52, 2.8f); clouds(my - 6, 9, 0.5f, 0.9f)
        paintSky(); stars(75, h - 38); moon(mx, my, 10)
        land(hills(20, 13 + lift / 2, 48), 4.2f, 0.5f, 5.6f, 12); val mid = hills(14, 8, 44); grove(mid, 9, 2.8f); land(mid, 3f, 0.6f, 4.4f, 10); for (x in 0 until w) for (y in h - 7 until h) mix(x, y, night[1], (y - h + 8) / 7f)
        for ((layer, v) in listOf(0 to 2.2f, 1 to 0.2f)) for (i in 0 until w * (if (layer == 0) 2 else 3) / 3) {
            val x = r.nextInt(w); val tall = (if (layer == 0) 10 else 7) + (noise(x / 16f, 0f, 30 + layer) * 13).toInt() - r.nextInt(5); val lean = (r.nextFloat() - 0.4f) * 5
            for (k in 0..tall) { val q = k.toFloat() / tall; set((x + lean * q * q).toInt(), h - k, tone(x, k, night, v + if (q > 0.8f) 1.3f else 0f)) }
            if (i % 11 == 0) rect((x + lean).toInt(), h - tall - 3, 1, 4, night[if (layer == 0) 5 else 3])
        }
        repeat(w / 12) { k -> val x = r.nextInt(w); val y = h - 9 - r.nextInt(25); spot(x, y, rgb(0xD08A70), if (k % 3 == 0) 3 else 2, 0.55f); set(x, y, SceneArt.FIREFLY) }
    }

    /** Lightning far out at sea. */
    private fun july() {
        val sea = h - 21; val bx = w * 2 / 3; val top = sea - 27 - lift / 3
        dusk(sea, 0.8f, 6f); paintSky(); stars(80, top - 2)
        // A tall cloud bank, lit from inside by the flash.
        val s = 71
        for (x in 0 until w) {
            val edge = top + 7 + (abs(x - bx).toFloat() / w * 24).toInt() - ((noise(x / 15f, 0f, s) * 0.65f + noise(x / 6f, 2f, s) * 0.35f) * 15).toInt()
            for (y in max(0, edge) until sea - 5) {
                val d = sqrt(((x - bx) * (x - bx)).toFloat() + (y - sea + 15) * (y - sea + 15) * 2.4f) / (w * 0.3f)
                val lump = (fbm(x / 11f, y / 6f, 40) - 0.5f) * 3.4f
                put(x, y, night, 2.9f + lump + max(0f, 1 - d).pow(1.5f) * 6.5f + if (y - edge < 2) 1.4f else 0f - (if (y > sea - 9) 0.8f else 0f))
            }
        }
        for (y in sea - 5 until sea) for (x in 0 until w) put(x, y, night, 5f + max(0f, 1 - abs(x - bx) / (w * 0.35f)) * 3.2f)
        water(sea, 1.5f, 1.3f, 2f)
        var x = bx.toFloat(); var y = sea - 13f
        for (k in 0..3) { val nx = x + listOf(-3f, 2f, -2f, 1f)[k]; val ny = y + 3.3f; line(x - 1, y, nx - 1, ny, dye.of(0xC67BB4)); line(x + 1, y, nx + 1, ny, dye.of(0xC67BB4)); line(x, y, nx, ny, dye.of(0xF9EEFF)); if (k == 1) { line(nx, ny, nx + 4, ny + 3, dye.of(0xC9A6DC)); line(nx + 4, ny + 3, nx + 5, ny + 6, dye.of(0xA26BB4)) }; x = nx; y = ny }
        path(bx - 2, sea, 7)
        for (row in 0..2) for (i in 0 until w) { val yy = sea + 7 + row * 5 + (sin(i * 0.09 + row * 2.1) * 1.6).toInt(); mix(i, yy, night[5 - row], 0.6f + 0.4f * sin(i * 0.05f + row).toFloat()) }
        // One small sailing boat.
        val sx = w / 4; val sy = sea + 2
        for (i in 0..8) { rect(sx + 1, sy - 10 + i, 1 + i * 5 / 9, 1, frost[6]); if (i > 1) rect(sx - 1 - i * 3 / 9, sy - 10 + i, 1 + i * 3 / 9, 1, frost[4]) }
        rect(sx - 4, sy, 10, 1, night[1]); rect(sx - 3, sy + 1, 8, 1, night[0]); rect(sx - 2, sy + 3, 6, 1, frost[2]); rect(sx, sy + 5, 3, 1, frost[1])
    }

    /** The Perseids over a dark valley. */
    private fun august() {
        dusk(h - 16, 0.5f, 7f, 2.8f)
        for (y in 0 until h) for (x in 0 until w) { // The Milky Way.
            val d = abs(y - (h * 0.86f - x * 0.46f * 180 / w)) / 15f + (fbm(x / 12f, y / 8f, 4) - 0.5f) * 1.3f
            if (d < 1) sky[y * w + x] += (1 - d) * 2.3f
        }
        paintSky(); stars(26, h - 20)
        for ((a, b, l) in listOf(Triple(0.16f, 0.42f, 22), Triple(0.38f, 0.2f, 30), Triple(0.6f, 0.47f, 17), Triple(0.8f, 0.28f, 26), Triple(0.9f, 0.6f, 13), Triple(0.5f, 0.66f, 11))) for (i in 0..l) {
            val x = (a * w).toInt() + i; val y = (b * (h - 22)).toInt() - i / 2; val k = 1 - i.toFloat() / l
            if (k > 0.9f) { set(x, y, dye.of(0xFBF4FF)); set(x, y + 1, dye.of(0xC9A6DC)) } else if (k > 0.25f || i % 2 == 0) set(x, y, tone(x, y, dye.trail, k * 4))
        }
        land(hills(15, 15 + lift / 2, 44, 0.25f), 3f, 0.9f, 4.6f, 14); val mid = hills(10, 9, 50); forest(mid, 5, 8, 1.4f); land(mid, 1.4f, 0.5f, 2.2f); land(hills(3, 6, 60), 0.5f, 0.7f, 0f)
        // A tent with a light in it.
        val tx = w / 3; val ty = h - 8; spot(tx, ty - 1, rgb(0xB0606C), 13, 0.4f); for (i in 0..6) for (k in -i..i) set(tx + k, ty - 6 + i, if (abs(k) * 3 < i) rgb(0xFFCE8C) else if (k < 0) rgb(0xC97C66) else rgb(0x8A4A66))
    }

    /** The harvest moon over fields. */
    private fun september() {
        val mx = w * 2 / 5; val my = h - 33 - lift / 3
        dusk(h - 20, 1.2f, 8.4f); glow(mx, my, 60, 2.6f); clouds(my + 9, 6, 0.55f, 1.2f); clouds(my - 14, 8, 0.5f, 0.9f, 34f, 5)
        paintSky(); stars(130, h - 46); moon(mx, my, 15, dye.harvest)
        for (x in mx - 17..mx + 17) for (y in listOf(my + 5, my + 6, my + 10)) if (fbm(x / 13f, y / 2f, 8) > 0.47f) put(x, y, night, 8.3f)
        land(hills(20, 9 + lift / 3, 46), 4f, 0.7f, 5.4f, 10); val edge = hills(17, 4, 60); grove(edge, 5, 2.2f, 0.5f)
        // Rows of stubble run to one point below the moon.
        val y0 = h - 18
        for (y in y0 until h) for (x in 0 until w) {
            val d = y - y0 + 3f; val u = (x - mx) / d * 1.1f; val f = u - kotlin.math.floor(u)
            val near = d / 20f
            put(x, y, dye.field, 1.6f + (if (f < 0.5f) 0.9f else -0.8f) * ((d - 3) / 9f).coerceIn(0f, 1f) + (1 - near) * 0.9f - abs(x - mx) / w.toFloat() * 1.5f + (hash(x, y, 3) - 0.5f) * 0.3f)
        }
        for ((a, b, s) in listOf(Triple(w * 7 / 10, 9, 5), Triple(w * 5 / 6, 13, 3), Triple(w / 7, 11, 4), Triple(w * 11 / 20, 14, 2))) bale(a, h - b, s)
    }
    private fun bale(x: Int, y: Int, s: Int) {
        rect(x - s, y + s, s * 3 + 1, 1, rgb(0x150A1E))
        for (k in s downTo 0) for (j in -s..s) for (i in -s..s) if (i * i + j * j <= s * s + 1) { // A short roll, its round end towards us.
            val d = sqrt((i * i + j * j).toFloat())
            set(x + i + k, y + j, if (k > 0) dye.leaves[(1.6f - j * 1.2f / s).toInt().coerceIn(0, 2)] else if (d > s - 0.7f && i + j < s / 2) dye.leaves[4] else if (d > 1 && (d + 0.5f).toInt() % 2 == 0) dye.leaves[2] else dye.leaves[3])
        }
    }

    /** A path under turning leaves. */
    private fun october() {
        val mx = cx + 4; val my = h - 36 - lift / 3
        dusk(h - 18, 1.2f, 8.8f); glow(mx, my, 50, 2.4f); clouds(my - 4, 9, 0.52f, 1f)
        paintSky(); stars(130, h - 46); moon(mx, my, 9, dye.harvest)
        land(hills(17, 12 + lift / 3, 44), 4.4f, 0.5f, 6f, 10); val g = IntArray(w) { h - 15 }; grove(g, 7, 3f); land(g, 2f, 0.5f, 1f)
        for (y in h - 15 until h) { // The path.
            val d = (y - (h - 15)) / 15f; val m = cx + 4 + sin(d * 3f) * 7 * (1 - d); val half = 1.5f + d * d * 30
            for (x in (m - half).toInt()..(m + half).toInt()) put(x, y, night, 7.4f - d * 2.4f - abs(x - m) / half * 1.2f + (hash(x / 2, y, 5) - 0.5f) * 0.8f)
        }
        for ((k, t) in listOf(0.34f to 0.45f, 0.69f to 0.45f, 0.22f to 0.72f, 0.81f to 0.72f, 0.04f to 1.1f, 0.97f to 1.1f).withIndex()) {
            val (a, s) = t; val x = (a * w).toInt(); val base = h - 14 + (s * 9).toInt(); val tall = (26 + lift / 3) * s; val ramp = if (k % 3 == 1) dye.plum else dye.leaves
            val wood = dye.bark?.get(if (s < 0.6f) 3 else 2) ?: night[0]
            line(x.toFloat(), base.toFloat(), x.toFloat(), base - tall, wood, max(1, (s * 3).toInt()))
            line(x.toFloat(), base - tall * 0.5f, x + tall * 0.3f, base - tall * 0.85f, wood); line(x.toFloat(), base - tall * 0.6f, x - tall * 0.28f, base - tall * 0.9f, wood)
            for ((i, j, q) in listOf(Triple(-0.45f, 0.95f, 0.3f), Triple(0.45f, 0.98f, 0.3f), Triple(0f, 1.2f, 0.4f), Triple(-0.25f, 0.8f, 0.22f), Triple(0.3f, 0.76f, 0.22f))) crown((x + i * tall).toInt(), (base - j * tall).toInt(), max(2, (q * tall).toInt()), ramp, 1.5f + s * 0.4f)
        }
        repeat(w / 3) { val x = r.nextInt(w); val y = h - 12 + r.nextInt(12); set(x, y, dye.leaf[r.nextInt(3)]); if (y > h - 6) set(x + 1, y, dye.leaf[2]) }
        repeat(w * h / 900) { val x = r.nextInt(w); val y = h / 3 + r.nextInt(h * 2 / 3); set(x, y, dye.leaf[r.nextInt(3)]); set(x + 1, y + r.nextInt(2), dye.leaf[1]) }
    }

    /** Birches in fog. */
    private fun november() {
        val mx = w * 3 / 5; val my = h - 42 - lift / 2
        dusk(h - 14, 2.2f, 7.6f, 1.4f); glow(mx, my, 54, 2.2f); clouds(h - 30, 20, 0.58f, 0.9f, 46f); paintSky(); moon(mx, my, 8, dye.fogMoon)
        for ((layer, n) in listOf(0 to 15, 1 to 10, 2 to 5)) {
            val ground = hills(listOf(13, 8, 3)[layer], 4, 50)
            repeat(w * n / 180 + 1) { k ->
                val x = ((k + 0.15f + r.nextFloat() * 0.7f) * 180 / n).toInt(); if (x >= w || layer == 2 && abs(x - mx) < 16) return@repeat
                birch(x, ground[x] + 2, layer)
            }
            land(ground, listOf(4.6f, 2.8f, 0.9f)[layer], 0.6f, listOf(5.4f, 3.4f, 0.4f)[layer], 8)
            if (layer < 2) fog(h - 17 + layer * 5, 13 - layer * 2, 6.3f - layer, 0.8f)
        }
        fog(h - 12, 9, 5.4f, 0.75f)
        for (x in 0 until w) if (hash(x, 0, 4) < 0.5f) rect(x, h - 1 - (hash(x, 1, 4) * 4).toInt(), 1, 5, night[1])
    }
    private fun birch(x: Int, base: Int, layer: Int) {
        val thick = 1 + layer + if (layer == 2) 1 else 0; val lean = (r.nextFloat() - 0.5f) * 5
        for (y in 0 until base) {
            val X = (x + lean * (base - y) / h).toInt()
            for (i in 0 until thick) put(X + i, y, frost, listOf(3.4f, 4.6f, 6.6f)[layer] - i * (if (layer == 2) 1.3f else 0.9f) - (if (y > base - 6) 1f else 0f))
            if (hash(x, y / 2, 3) < (if (layer == 0) 0.1f else 0.17f)) rect(X + (hash(x, y, 4) * thick * 0.6f).toInt(), y, max(1, thick - 1), 1, dye.bark?.get(3 - layer) ?: night[3 - layer])
        }
        repeat(2 + layer) { k ->
            val y = base * (0.08f + 0.19f * k); val dir = if ((k + x) % 2 == 0) 1 else -1; val X = x + lean * (base - y) / h; val l = 4f + layer * 2; val c = dye.bark?.get(4 - layer) ?: night[4 - layer]
            line(X + if (dir > 0) thick else -1, y, X + dir * l, y - l * 1.3f, c)
            if (layer == 2) line(X + dir * l * 0.6f, y - l * 0.7f, X + dir * l * 1.3f, y - l * 1.1f, c)
        }
    }
    private fun fog(y0: Int, half: Int, v: Float, strength: Float) {
        for (y in max(0, y0 - half)..min(h - 1, y0 + half)) for (x in 0 until w) {
            val k = (1 - abs(y - y0) / (half + 1f)) * (0.45f + 0.9f * fbm(x / 34f, y / 7f, 60)) * strength
            if (k * 1.3f > bayer(x, y)) put(x, y, night, v)
        }
    }

    /** A deep pine forest in snow. */
    private fun december() {
        dusk(h - 20, 0.5f, 6f, 1.9f); glow(w / 4, h - 46 - lift / 2, 34, 2f); clouds(h - 34 - lift / 3, 8, 0.5f, 0.9f); paintSky(); stars(38, h - 30); moon(w / 4, h - 46 - lift / 2, 7, shade = 0.55f)
        land(hills(20, 18 + lift / 2, 40, 0.3f), 1.9f, 1.2f, 3.4f, 16, frost)
        val a = hills(17, 7, 44); forest(a, 4, 13, 3.3f); land(a, 2.3f, 0.8f, 3f, 8, frost)
        val b = hills(11, 7, 50); forest(b, 8, 21, 1.8f, 4.2f, keep = { abs(it - cx - w / 12) > w / 10 }); land(b, 2.9f, 1.2f, 2f, 10, frost)
        val c = hills(3, 8, 56)
        for ((p, t) in listOf(0.03f to 34, 0.14f to 27, 0.25f to 19, 0.8f to 23, 0.89f to 36, 0.99f to 28)) { val x = (p * w).toInt().coerceAtMost(w - 1); pine(x, c[x] + 3, t + lift / 5, 0.5f, 5.6f) }
        land(c, 3.9f, 2f, 1.8f, 11, frost)
    }

    /** Wide hills and still water under a large moon. */
    private fun horizon() {
        val shore = h - 20; val mx = cx + w / 10; val my = h - 40 - lift * 3 / 5; val rad = 13 + lift / 6
        dusk(shore, 0.9f, 8.6f); glow(mx, my, 70, 3f); clouds(my + 4, 7, 0.54f, 1.1f, 38f); clouds(my - 15, 9, 0.5f, 0.8f, 34f, 7)
        paintSky(); stars(80, h - 40); moon(mx, my, rad)
        fun valley(base: Int, amp: Int, dip: Int, seed: Int) = hills(base, amp, seed, 0.16f).let { t -> IntArray(w) { min(shore, t[it] + (dip * max(0f, 1 - abs(it - mx) / (w * 0.42f))).toInt()) } }
        land(valley(23, 15 + lift / 2, 6, 40), 5.2f, 0.8f, 7f, 12); land(valley(21, 16 + lift / 3, 12, 34), 3.5f, 0.8f, 5.2f, 12)
        val near = valley(20, 13, 19, 30); forest(near, 4, 6, 1.6f, keep = { near[it] < shore - 1 }); land(near, 1.6f, 0.6f, 2.4f)
        water(shore, 1.4f, 1.1f); path(mx, shore, rad - 3)
        val bank = IntArray(w) { x -> h + 2 - ((1 - x / (w * 0.34f)).coerceIn(0f, 1f).pow(0.7f) * 9).toInt() - ((x - w * 0.8f) / (w * 0.2f)).coerceIn(0f, 1f).times(6).toInt() }
        for (x in 0 until w) if (bank[x] < h) { val t = (hash(x, 2, 2) * 5).toInt(); rect(x, bank[x] - t, 1, t, night[0]) }
        land(bank, 0.3f, 0.9f, 0f)
    }

    /** A lake in the woods, for a look without a city. */
    private fun clearing() {
        val shore = h - 21; val mx = w * 2 / 5; val my = h - 44 - lift / 2
        dusk(shore, 0.6f, 7.8f); glow(mx, my, 54, 2.8f); clouds(my + 9, 8, 0.53f, 1f, 36f)
        paintSky(); stars(70, h - 40); moon(mx, my, 10)
        land(hills(24, 15 + lift / 2, 42, 0.2f), 4.6f, 0.7f, 6.2f, 12)
        val far = hills(21, 7, 38); forest(far, 4, 10, 3.2f); land(far, 3.2f, 0.5f, 4.4f, 6)
        water(shore, 1.3f, 1.1f); path(mx, shore, 9)
        val bank = IntArray(w) { x -> h + 1 - (abs(x - mx - w / 12).toFloat() / (w * 0.55f)).pow(1.5f).times(20).toInt() }
        for ((a, t) in listOf(0.02f to 46, 0.1f to 38, 0.17f to 27, 0.74f to 24, 0.81f to 34, 0.89f to 44, 0.97f to 52)) { val x = (a * w).toInt().coerceAtMost(w - 1); pine(x, bank[x] + 2, t + lift / 4, 1.7f) }
        land(bank, 0.9f, 1.3f, 0.2f, 6)
        for (x in 0 until w) if (hash(x, 0, 4) < 0.55f) { val t = 1 + (hash(x, 1, 4) * 4).toInt(); rect(x, bank[x] - t, 1, t + 1, night[2]) }
        repeat(w / 22) { val x = r.nextInt(w); val y = h - 7 - r.nextInt(16); spot(x, y, rgb(0xD08A70), 2, 0.5f); set(x, y, SceneArt.FIREFLY) }
    }

    /** A city asleep across the water, a few windows still lit. */
    private fun midnight() {
        val shore = h - 19; val mx = w / 4; val my = h - 46 - lift / 2
        dusk(shore, 0.5f, 7.6f, 1.7f); glow(mx, my, 36, 1.4f); glow(w * 3 / 5, shore, w * 2 / 5, 4.6f, 1.1f); clouds(h - 36 - lift / 3, 8, 0.52f, 0.9f, 38f)
        paintSky(); stars(48, h - 32); moon(mx, my, 8, shade = 0.5f)
        skyline(shore, 4f, 1f, 7, 0, 31); skyline(shore, 2f, 0.85f, 8, 20, 64); skyline(shore, 0f, 0.45f, 9, 10, 90)
        rect(0, shore - 1, w, 1, night[1])
        water(shore, 1f, 0.95f, 1.5f)
        for (x in 0 until w) for (y in shore - 24 until shore) if (get(x, y) == WINDOW && hash(x, 5, 5) < 0.6f) { val l = 3 + (hash(x, 6, 6) * 9).toInt(); for (i in 2..l) if (i % 3 != 2) mix(x, shore + i, rgb(0x9A5A70), 1 - i / (l + 3f)) } // Long reflections.
    }
    /** Houses of step [v], up to [size] of the full height, tallest right of the middle; [odds] of 100 windows glow. */
    private fun skyline(base: Int, v: Float, size: Float, wide: Int, odds: Int, seed: Int) {
        var x = -2; var n = 0
        while (x < w) {
            n++
            val bw = wide * 2 / 3 + (hash(n, 1, seed) * wide * 0.8f).toInt(); val u = (x + bw / 2f) / w
            val rise = 0.25f + 0.75f * max(0f, 1 - abs(u - 0.62f) * 2.3f)
            val bh = (4 + (29 + lift / 3) * size * rise * (0.35f + 0.65f * hash(n, 2, seed))).toInt(); val t = base - bh
            for (y in t until base) for (i in 0 until bw) set(x + i, y, night[v.toInt() + if (i == 0) 1 else 0])
            when ((hash(n, 3, seed) * 5).toInt()) { 0 -> rect(x + bw / 2, t - 4, 1, 4, night[v.toInt()]); 1 -> rect(x + 1, t - 2, bw - 3, 2, night[v.toInt()]); 2 -> rect(x + bw - 3, t - 1, 2, 1, night[v.toInt()]) }
            if (odds > 0) for (y in t + 2 until base - 2 step 3) for (i in 2 until bw - 1 step 2) { val k = hash(x + i, y, seed) * 100; if (k < odds) set(x + i, y, WINDOW) else if (k < odds + 22) set(x + i, y, night[v.toInt() + 1]) }
            x += bw + if (hash(n, 4, seed) < 0.15f) 2 else 0
        }
    }

    companion object {
        private val CROSS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        private val WINDOW = rgb(0xF0B27E)
    }
}
