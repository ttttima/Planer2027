package com.tima.planer2027.ui.pixel

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelArtTest {
    @Test fun `every sprite is drawn and different`() {
        for (look in Look.entries) {
        val all = Sprite.entries.map { SpriteArt.decode(it, look) }
        // Signs are thin lines, pictures fill their square.
        val signs = setOf(Sprite.PLUS, Sprite.MINUS, Sprite.CHECK, Sprite.CROSS, Sprite.LEFT, Sprite.RIGHT, Sprite.EDIT)
        all.forEachIndexed { i, px -> assertTrue("${Sprite.entries[i]}", px.size == 256 && px.count { it != 0 } > if (Sprite.entries[i] in signs) 18 else 50) }
        assertEquals(all.size, all.map { it.toList() }.toSet().size)
        }
    }

    @Test fun `tinted sprites lose the outline and keep the shape`() {
        for (s in Sprite.entries) {
            val px = SpriteArt.decode(s); val t = SpriteArt.tinted(px, 0xFFFFFFFF.toInt())
            for (i in px.indices) assertEquals("$s $i", px[i] != 0 && px[i] != SpriteArt.INK, t[i] != 0)
        }
    }

    @Test fun `scenes fill every size and never change`() {
        // Widget, month card, banner, tablet, whole phone, next to nothing.
        for ((w, h) in listOf(1080 to 480, 330 to 180, 1080 to 168, 2560 to 400, 1080 to 2340, 3 to 3)) for (s in Scene.entries) for (look in Look.entries) {
            val f = SceneArt.fit(w, h)
            assertTrue("$w x $h", f.w * f.scale >= w && f.h * f.scale >= h && f.left(w) <= 0 && f.top(h) <= 0)
            assertTrue(f.left(w) + f.w * f.scale >= w && f.top(h) + f.h * f.scale >= h)
            val px = SceneArt.render(s, f.w, f.h, look)
            assertTrue("$s has holes", px.all { it ushr 24 == 255 })
            assertArrayEquals(px, SceneArt.render(s, f.w, f.h, look))
            for (n in listOf(0, 1, 5000)) for (k in SceneArt.Motion(s, px, f.w, f.h, look).frame(n)) assertTrue(k.x in 0 until f.w && k.y in 0 until f.h)
        }
    }

    @Test fun `bars are honest at their ends`() {
        assertEquals(0, litSegments(20, null)); assertEquals(0, litSegments(20, 0f)); assertEquals(0, litSegments(20, Float.NaN))
        assertEquals(1, litSegments(20, 0.001f)); assertEquals(10, litSegments(20, 0.5f))
        assertEquals(19, litSegments(20, 0.999f)); assertEquals(20, litSegments(20, 7f)); assertEquals(1, litSegments(1, 0.5f))
    }

    @Test fun `a bar dissolves only at its end`() {
        for (count in listOf(1, 3, 10, 120)) for (lit in 0..count) {
            val rows = (0 until count).map { BarArt.column(it, lit, count) }
            assertTrue("$lit of $count", rows.take(lit).all { it != 0 } && rows.drop(lit).all { it == 0 })
            if (lit == count) assertTrue(rows.all { it == 15 })
            if (lit > 0) assertEquals(15, rows[0])
        }
    }

    @Test fun `the emblem lights one column for each point`() {
        for (s in listOf(null) + (0..100)) assertEquals("$s", s ?: 0, (0 until EmblemArt.COLUMNS).count { EmblemArt.column(it, s) != 0 })
        assertTrue((0 until EmblemArt.COLUMNS).all { EmblemArt.column(it, 100) == 7 })
    }

    private fun everyLook(check: () -> Unit) = try { for (look in Look.entries) { Pixel.look = look; check() } } finally { Pixel.look = Look.MIDNIGHT }

    private fun contrast(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return maxOf(x, y) / minOf(x, y) }

    @Test fun `the backdrop never gets in the way of text`() = everyLook {
        // Phone, tablet, next to nothing.
        for ((w, h) in listOf(216 to 480, 640 to 400, 1 to 1)) {
            val px = BackdropArt.render(w, h, Pixel.Background.toArgb(), BackdropGlow.toArgb(), BackdropWhisper.toArgb(), Pixel.Light.toArgb())
            assertTrue("$w x $h", px.size == w * h && px.all { it ushr 24 == 255 })
            val rare = px.groupBy { it }.filterValues { it.size > w * h / 1000 }.keys
            for (c in rare) assertTrue(contrast(Pixel.TextSoft, Color(c)) >= 7f && contrast(Color(c), Pixel.Background) < 1.3f)
        }
    }

    @Test fun `text is readable`() = everyLook {
        val surfaces = listOf(Pixel.Background, Pixel.Card, Pixel.Elevated, Pixel.Input, Pixel.Ink, BackdropGlow)
        val pairs = surfaces.flatMap { bg -> listOf(Pixel.Text to bg, Pixel.TextSoft to bg, Pixel.Pink to bg, Lavender to bg) } +
            listOf(Pixel.Danger to Pixel.Card, Pixel.Danger to Pixel.Background, Pixel.Text to Pixel.Deep) +
            ButtonKind.entries.flatMap { k -> listOf(0f, 0.5f, 1f).map { w -> buttonColors(k, true, w).let { it.ink to it.fill } } } +
            listOf(null, 10, 40, 55, 70, 90, 97).flatMap { listOf(Pixel.onScore(it) to Pixel.score(it), Pixel.scoreText(it) to Pixel.Card) }
        for ((text, bg) in pairs) assertTrue("$text on $bg: ${contrast(text, bg)}", contrast(text, bg) >= 4.5f)
        // Large text, icons and the outlines of controls.
        val marks = surfaces.map { Pixel.Light to it } + listOf(Pixel.Accent to Pixel.Ink, ControlEdge to Pixel.Card, ControlEdge to Pixel.Input)
        for ((mark, bg) in marks) assertTrue("$mark on $bg: ${contrast(mark, bg)}", contrast(mark, bg) >= 3f)
    }
}
