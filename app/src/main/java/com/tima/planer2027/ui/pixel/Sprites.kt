package com.tima.planer2027.ui.pixel

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
    /** ARGB, 16 x 16, row by row, 0 for transparent. Placeholder: replaced by the real art. */
    fun pixels(s: Sprite): IntArray = IntArray(256) { i ->
        val x = i % 16; val y = i / 16
        if (x in 3..12 && y in 3..12 && (x + y + s.ordinal) % 3 != 0) Pixel.Lilac.toArgb() else 0
    }

    /** For the widget and notifications. Scaled without smoothing; [tint] recolours every pixel. */
    fun bitmap(s: Sprite, scale: Int, tint: Int? = null): Bitmap {
        val px = pixels(s).let { p -> if (tint == null) p else IntArray(p.size) { if (p[it] == 0) 0 else tint } }
        return Bitmap.createScaledBitmap(Bitmap.createBitmap(px, 16, 16, Bitmap.Config.ARGB_8888), 16 * scale, 16 * scale, false)
    }
}

/** [tint] null keeps the sprite's own colours. Sizes that are multiples of 16 look sharpest. */
@Composable
fun PixelIcon(sprite: Sprite, contentDescription: String?, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color? = null) {
    val px = remember(sprite) { Sprites.pixels(sprite) }
    Canvas(modifier.size(size).then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)) {
        val u = this.size.width / 16
        for (i in px.indices) if (px[i] != 0) drawRect(tint ?: Color(px[i]), Offset(i % 16 * u, i / 16 * u), Size(u + 0.5f, u + 0.5f))
    }
}

/** Wide pixel-art landscapes. MONTHS[0] is January. */
@Composable
fun PixelScene(scene: Scene, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawRect(Pixel.Stone) }
}
enum class Scene {
    JANUARY, FEBRUARY, MARCH, APRIL, MAY, JUNE, JULY, AUGUST, SEPTEMBER, OCTOBER, NOVEMBER, DECEMBER,
    /** Onboarding and the year: a castle under a huge moon. */
    CASTLE,
    /** The 23:00 results. */
    MIDNIGHT;
    companion object { fun month(month: Int) = entries[month - 1] }
}
