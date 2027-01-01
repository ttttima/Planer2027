package com.tima.planer2027.ui.today

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tima.planer2027.ui.pixel.Look
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.Scene
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private val HERO_HEIGHT = 528.dp
private val WINTER = setOf(Scene.DECEMBER, Scene.JANUARY, Scene.FEBRUARY)

/**
 * The month's landscape as the background of the top of a page, behind the status bar too. It melts into the app's own
 * background and moves away with [scroll]. Place it first in a Box that holds the page.
 */
@Composable
internal fun HeroBackdrop(scene: Scene, scroll: ScrollState) {
    val top = WindowInsets.statusBars.getTop(LocalDensity.current)
    val winter = scene in WINTER
    val shade = Pixel.Background
    Box(
        Modifier.requiredWidth(LocalConfiguration.current.screenWidthDp.dp).requiredHeight(HERO_HEIGHT)
            .graphicsLayer { translationY = -top - scroll.value.toFloat(); compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // Stars would make the date hard to read.
                drawRect(Brush.verticalGradient(listOf(shade.copy(alpha = 0.72f), shade.copy(alpha = 0f)), endY = 150.dp.toPx()))
                drawRect(Brush.verticalGradient(0f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
    ) {
        PixelScene(scene, Modifier.fillMaxSize(), sparks = !winter)
        if (winter) Snowfall(scroll, Modifier.fillMaxSize())
    }
}

/** One flake: start as a share of the area, [size] in art pixels, [turns] whole falls in one round, so that the loop has no seam. */
private class Flake(val x: Float, val y: Float, val size: Int, val turns: Int, val sway: Float, val phase: Float, val alpha: Float)

private const val ROUND_S = 60f

/** Square flakes in three depths: near ones are bigger, faster and brighter. */
@Composable
private fun Snowfall(scroll: ScrollState, modifier: Modifier) {
    val flakes = remember {
        val r = Random(2027)
        List(110) { i ->
            val near = if (i % 10 == 0) 2 else if (i % 3 == 0) 1 else 0
            Flake(r.nextFloat(), r.nextFloat(), near + 1, 3 + near * 2 + r.nextInt(2), 3f + r.nextFloat() * 6, r.nextFloat(), 0.45f + near * 0.2f)
        }
    }
    var time by remember { mutableFloatStateOf(0f) }
    val owner = LocalLifecycleOwner.current
    val gone = with(LocalDensity.current) { HERO_HEIGHT.toPx() }
    LaunchedEffect(owner, gone) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = System.nanoTime()
            while (true) {
                // Not every frame: pixel snow does not need it, and the battery notices.
                delay(40)
                val now = System.nanoTime()
                // Nothing is redrawn while it is scrolled away or the system's animations are off.
                if (scroll.value < gone && ValueAnimator.areAnimatorsEnabled()) time = (time + (now - last) / 1e9f) % ROUND_S
                last = now
            }
        }
    }
    // White flakes would be lost on white.
    val color = if (Pixel.look == Look.WHITE) Pixel.TextMuted else Pixel.Text
    Canvas(modifier) {
        val u = Pixel.Unit.toPx(); val t = time / ROUND_S
        for (f in flakes) {
            val y = (f.y + t * f.turns) % 1f
            val x = f.x * size.width + sin((t * f.turns * 2 + f.phase) * 2 * PI.toFloat()) * f.sway * u
            drawRect(color.copy(alpha = f.alpha), Offset((x / u).toInt() * u, y * size.height), Size(f.size * u, f.size * u))
        }
    }
}