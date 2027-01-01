package com.tima.planer2027.ui.pixel

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** The app's icons, 16 x 16 art pixels each. Names are stored in the database (habit icons): never rename one. */
enum class Sprite {
    MOON, CASTLE, CALENDAR, BOOK, CHART, GEAR,
    EYE, TREE, POTION, SWORD, BOOT, BED,
    SCROLL, FLAME, QUILL, SKULL, CROWN, SHIELD,
    HEART, STAR, KEY, LOCK, BELL, HOURGLASS,
    PLUS, MINUS, CHECK, CROSS, TRASH, EDIT, LEFT, RIGHT,
    CANDLE, CAT, RAVEN, GEM,
    MOOD_1, MOOD_2, MOOD_3, MOOD_4, MOOD_5;

    companion object {
        /** Offered when creating a habit. */
        val HABIT_ICONS = listOf(FLAME, SWORD, BOOK, POTION, BOOT, TREE, BED, QUILL, SHIELD, HEART, STAR, CROWN, KEY, CANDLE, CAT, RAVEN, GEM, SKULL)
        fun of(name: String) = entries.firstOrNull { it.name == name } ?: FLAME
    }
}

object Sprites {
    private val decoded = java.util.concurrent.ConcurrentHashMap<Pair<Sprite, Look>, IntArray>()
    private val images = HashMap<Triple<Sprite, Look, Int?>, ImageBitmap>()

    /** ARGB, 16 x 16, row by row, 0 for transparent. Shared: do not change it. */
    fun pixels(s: Sprite, look: Look = Pixel.look): IntArray = decoded.getOrPut(s to look) { SpriteArt.decode(s, look) }

    /**
     * For the widget and notifications. Scaled without smoothing. [tint] makes it one colour with see-through fills, so a tinted
     * sprite also works as an alpha-only notification icon.
     */
    fun bitmap(s: Sprite, scale: Int, tint: Int? = null): Bitmap {
        // Tinting reads light as opaque, which the dark lines of the white look would turn around.
        val px = if (tint == null) pixels(s) else SpriteArt.tinted(pixels(s, if (Pixel.look == Look.WHITE) Look.MIDNIGHT else Pixel.look), tint)
        val k = scale.coerceAtLeast(1)
        return Bitmap.createScaledBitmap(Bitmap.createBitmap(px, 16, 16, Bitmap.Config.ARGB_8888), 16 * k, 16 * k, false)
    }

    internal fun image(s: Sprite, tint: Int?): ImageBitmap = synchronized(images) {
        images.getOrPut(Triple(s, Pixel.look, tint)) { bitmap(s, 1, tint).asImageBitmap() }
    }
}

/** [tint] null keeps the sprite's own colours. Sizes that are multiples of 16 look sharpest. */
@Composable
fun PixelIcon(sprite: Sprite, contentDescription: String?, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color? = null) {
    val image = remember(sprite, tint, Pixel.look) { Sprites.image(sprite, tint?.toArgb()) }
    Canvas(modifier.size(size).then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription; role = Role.Image } else Modifier)) {
        val px = this.size.width.toInt()
        // Equally big pixels look better than an exact size, as long as the icon stays about as big as asked.
        val whole = (px + 1) / 16 * 16
        val drawn = if (whole >= px * 0.85f) whole else px
        val at = IntOffset((this.size.width.toInt() - drawn) / 2, (this.size.height.toInt() - drawn) / 2)
        drawImage(image, dstOffset = at, dstSize = IntSize(drawn, drawn), filterQuality = FilterQuality.None)
    }
}

/** The landscapes as bitmaps. */
object Scenes {
    internal class Picture(val fit: SceneArt.Fit, val image: Bitmap, val motion: SceneArt.Motion)
    private val cache = LruCache<List<Any>, Picture>(20)

    internal fun picture(scene: Scene, width: Int, height: Int, look: Look = Pixel.look): Picture {
        val fit = SceneArt.fit(width, height)
        val key = listOf(scene, fit.w, fit.h, look)
        val old = cache.get(key)
        // The same art can be asked for at another scale.
        if (old != null) return if (old.fit.scale == fit.scale) old else Picture(fit, old.image, old.motion)
        val px = SceneArt.render(scene, fit.w, fit.h, look)
        return Picture(fit, Bitmap.createBitmap(px, fit.w, fit.h, Bitmap.Config.ARGB_8888), SceneArt.Motion(scene, px, fit.w, fit.h, look)).also { cache.put(key, it) }
    }

    /** The scene filling [width] x [height] pixels, for the widget. Safe on any thread. */
    fun bitmap(scene: Scene, width: Int, height: Int): Bitmap {
        val w = width.coerceAtLeast(1); val h = height.coerceAtLeast(1)
        val p = picture(scene, w, h); val k = p.fit.scale
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val paint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
        val x = p.fit.left(w); val y = p.fit.top(h)
        canvas.drawBitmap(p.image, null, Rect(x, y, x + p.fit.w * k, y + p.fit.h * k), paint)
        for (s in p.motion.frame(0)) {
            paint.color = s.color
            canvas.drawRect((x + s.x * k).toFloat(), (y + s.y * k).toFloat(), (x + s.x * k + k).toFloat(), (y + s.y * k + k).toFloat(), paint)
        }
        return out
    }
}

/**
 * Wide pixel-art landscapes that fill any size without stretching. Big ones twinkle a little, unless [animated] is false,
 * the system's animations are off or the app is in the background. Without [sparks] only the painting itself is drawn.
 */
@Composable
fun PixelScene(scene: Scene, modifier: Modifier = Modifier, animated: Boolean = true, look: Look = Pixel.look, sparks: Boolean = true) {
    val frame = remember { mutableIntStateOf(0) }
    var big by remember { mutableStateOf(false) }
    val minWidth = with(LocalDensity.current) { 200.dp.roundToPx() }
    val owner = LocalLifecycleOwner.current
    if (animated && big) LaunchedEffect(scene, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(350)
                if (ValueAnimator.areAnimatorsEnabled()) frame.intValue++
            }
        }
    }
    Spacer(
        modifier.onSizeChanged { big = it.width >= minWidth }.clipToBounds().drawWithCache {
            val w = size.width.toInt().coerceAtLeast(1); val h = size.height.toInt().coerceAtLeast(1)
            val p = Scenes.picture(scene, w, h, look); val k = p.fit.scale
            val image = p.image.asImageBitmap()
            val x = p.fit.left(w); val y = p.fit.top(h)
            onDrawBehind {
                drawImage(image, dstOffset = IntOffset(x, y), dstSize = IntSize(p.fit.w * k, p.fit.h * k), filterQuality = FilterQuality.None)
                if (sparks) for (s in p.motion.frame(frame.intValue)) drawRect(Color(s.color), Offset((x + s.x * k).toFloat(), (y + s.y * k).toFloat()), Size(k.toFloat(), k.toFloat()))
            }
        },
    )
}
enum class Scene {
    JANUARY, FEBRUARY, MARCH, APRIL, MAY, JUNE, JULY, AUGUST, SEPTEMBER, OCTOBER, NOVEMBER, DECEMBER,
    /** Onboarding and the year: wide hills and water under a large moon. */
    HORIZON,
    /** The 23:00 results. */
    MIDNIGHT;
    companion object { fun month(month: Int) = entries[month - 1] }
}
