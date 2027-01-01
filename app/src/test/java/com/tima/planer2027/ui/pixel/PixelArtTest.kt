package com.tima.planer2027.ui.pixel

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelArtTest {
    @Test fun `every sprite is drawn and different`() {
        val all = Sprite.entries.map { SpriteArt.decode(it) }
        // Signs are thin lines, pictures fill their square.
        val signs = setOf(Sprite.PLUS, Sprite.MINUS, Sprite.CHECK, Sprite.CROSS, Sprite.LEFT, Sprite.RIGHT, Sprite.EDIT)
        all.forEachIndexed { i, px -> assertTrue("${Sprite.entries[i]}", px.size == 256 && px.count { it != 0 } > if (Sprite.entries[i] in signs) 18 else 50) }
        assertEquals(all.size, all.map { it.toList() }.toSet().size)
    }

    @Test fun `tinted sprites lose the outline and keep the shape`() {
        for (s in Sprite.entries) {
            val px = SpriteArt.decode(s); val t = SpriteArt.tinted(px, 0xFFFFFFFF.toInt())
            for (i in px.indices) assertEquals("$s $i", px[i] != 0 && px[i] != SpriteArt.INK, t[i] != 0)
        }
    }

    @Test fun `scenes fill every size and never change`() {
        // Widget, month card, banner, tablet, whole phone, next to nothing.
        for ((w, h) in listOf(1080 to 480, 330 to 180, 1080 to 168, 2560 to 400, 1080 to 2340, 3 to 3)) for (s in Scene.entries) {
            val f = SceneArt.fit(w, h)
            assertTrue("$w x $h", f.w * f.scale >= w && f.h * f.scale >= h && f.left(w) <= 0 && f.top(h) <= 0)
            assertTrue(f.left(w) + f.w * f.scale >= w && f.top(h) + f.h * f.scale >= h)
            val px = SceneArt.render(s, f.w, f.h)
            assertTrue("$s has holes", px.all { it ushr 24 == 255 })
            assertArrayEquals(px, SceneArt.render(s, f.w, f.h))
            for (n in listOf(0, 1, 5000)) for (k in SceneArt.Motion(s, px, f.w, f.h).frame(n)) assertTrue(k.x in 0 until f.w && k.y in 0 until f.h)
        }
    }

    @Test fun `bars are honest at their ends`() {
        assertEquals(0, litSegments(20, null)); assertEquals(0, litSegments(20, 0f)); assertEquals(0, litSegments(20, Float.NaN))
        assertEquals(1, litSegments(20, 0.001f)); assertEquals(10, litSegments(20, 0.5f))
        assertEquals(19, litSegments(20, 0.999f)); assertEquals(20, litSegments(20, 7f)); assertEquals(1, litSegments(1, 0.5f))
    }

    @Test fun `the emblem is drawn for every score`() {
        for (s in listOf(null) + (0..100)) assertEquals(64 * 64, EmblemArt.render(s, 0xFFF5C451.toInt()).size)
    }

    @Test fun `text is readable`() {
        fun contrast(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return maxOf(x, y) / minOf(x, y) }
        val pairs = listOf(Pixel.Background, Pixel.Card, Pixel.Elevated).flatMap { bg -> listOf(Pixel.Text to bg, Pixel.TextSoft to bg, Pixel.Accent to bg) } +
            listOf(Pixel.Ink to Pixel.Primary, Pixel.Ink to Pixel.Danger, Pixel.Primary to Pixel.Card, Pixel.Danger to Pixel.Card) +
            listOf(10, 40, 55, 70, 90).flatMap { listOf(Pixel.onScore(it) to Pixel.score(it), Pixel.scoreText(it) to Pixel.Card) }
        for ((text, bg) in pairs) assertTrue("$text on $bg: ${contrast(text, bg)}", contrast(text, bg) >= 4.5f)
    }
}
