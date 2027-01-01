package com.tima.planer2027.ui.pixel

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tima.planer2027.R

/** Purple midnight, dark fantasy. The app has no light theme. Names are fixed; values may be tuned. */
object Pixel {
    val Void = Color(0xFF07040F)
    /** Screen background. */
    val Night = Color(0xFF0E0820)
    /** Panels. */
    val Crypt = Color(0xFF1A1033)
    /** Raised panels, inputs, empty track. */
    val Stone = Color(0xFF2A1B4D)
    /** Borders. */
    val Edge = Color(0xFF4B3285)
    /** Readable as text on Crypt, and Void is readable on it. */
    val Violet = Color(0xFF9467F8)
    val Lilac = Color(0xFFC4A7FF)
    /** Main text. */
    val Moon = Color(0xFFF0E8FF)
    /** Secondary text: must stay readable on Crypt. */
    val Mist = Color(0xFFA797CF)
    val Gold = Color(0xFFF5C451)
    val Blood = Color(0xFFF0476B)
    val Mana = Color(0xFF4FB7FF)
    val Poison = Color(0xFF5FE08A)
    val Ember = Color(0xFFFF8A4C)

    /** One art pixel: every border, notch and sprite is a multiple of this. */
    val Unit = 2.dp

    /** Score 0-100 (null: no data) to a colour, for badges, heatmaps and calendars. */
    fun score(score: Int?): Color = when {
        score == null -> Stone
        score >= 80 -> Gold
        score >= 65 -> Lilac
        score >= 50 -> Violet
        score >= 30 -> Color(0xFF6D3FC4)
        else -> Color(0xFF8A2C5C)
    }
    /** Text and icons on top of a [score] coloured background. */
    fun onScore(score: Int?): Color = if (score != null && score >= 50) Void else Moon
    /** The same scale for text on panels: the two darkest steps of [score] are too dim to read there. */
    fun scoreText(score: Int?): Color = when {
        score == null -> Mist
        score >= 50 -> score(score)
        score >= 30 -> Color(0xFFA584EE)
        else -> Color(0xFFE56A9C)
    }
}

/** Body and numbers. One weight only: synthetic bold would blur its pixels. */
val PixelFont = FontFamily(Font(R.font.jersey15))
/** Pixel blackletter, only for big titles (22sp or more). */
val GothicFont = FontFamily(Font(R.font.jacquard24))

private fun body(size: Int) = TextStyle(fontFamily = PixelFont, fontSize = size.sp, lineHeight = (size * 1.15f).sp)
private fun gothic(size: Int) = TextStyle(fontFamily = GothicFont, fontSize = size.sp, lineHeight = (size * 1.1f).sp)

@Composable
fun PixelTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Pixel.Violet, onPrimary = Pixel.Void, primaryContainer = Pixel.Stone, onPrimaryContainer = Pixel.Moon,
        secondary = Pixel.Lilac, onSecondary = Pixel.Void, secondaryContainer = Pixel.Stone, onSecondaryContainer = Pixel.Moon,
        tertiary = Pixel.Gold, onTertiary = Pixel.Void,
        background = Pixel.Night, onBackground = Pixel.Moon, surface = Pixel.Night, onSurface = Pixel.Moon,
        surfaceVariant = Pixel.Stone, onSurfaceVariant = Pixel.Mist, surfaceContainer = Pixel.Crypt, surfaceContainerHigh = Pixel.Crypt,
        surfaceContainerHighest = Pixel.Stone, surfaceContainerLow = Pixel.Crypt, outline = Pixel.Edge, outlineVariant = Pixel.Stone,
        error = Pixel.Blood, onError = Pixel.Void,
    ),
    shapes = RoundedCornerShape(0.dp).let { Shapes(it, it, it, it, it) },
    typography = Typography(
        displayLarge = gothic(64), displayMedium = gothic(48), displaySmall = gothic(40),
        headlineLarge = gothic(36), headlineMedium = gothic(30), headlineSmall = gothic(26),
        titleLarge = body(26), titleMedium = body(22), titleSmall = body(19),
        bodyLarge = body(20), bodyMedium = body(18), bodySmall = body(16),
        labelLarge = body(18), labelMedium = body(16), labelSmall = body(14),
    ),
) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides Pixel.Moon,
        androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.bodyMedium, content = content,
    )
}
