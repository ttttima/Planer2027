package com.tima.planer2027.ui.pixel

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tima.planer2027.R

/**
 * Clean dark purple: modern first, pixel art second. About 70% near-black purple, 20% lighter purple surfaces, 7% violet and
 * magenta, 3% highlights. The app has no light theme. See docs/DESIGN.md.
 */
object Pixel {
    /** Under everything, and the navigation bar. */
    val Ink = Color(0xFF13091F)
    /** Screen background. */
    val Background = Color(0xFF100719)
    val BackgroundSoft = Color(0xFF160B24)
    val Card = Color(0xFF20112F)
    /** Surfaces on a card, chips, empty tracks. */
    val Elevated = Color(0xFF29163D)
    val Input = Color(0xFF170C25)
    /** Thin borders and separators. */
    val Border = Color(0xFF39204F)
    /** Filled buttons and selected states, with [Text] on top. Too dark to be text itself: use [Light]. */
    val Primary = Color(0xFF7136A1)
    val Deep = Color(0xFF563078)
    val Royal = Color(0xFF8139B5)
    /** Icons, links and active labels. */
    val Light = Color(0xFFA45BCB)
    val Text = Color(0xFFF4ECFA)
    val TextSoft = Color(0xFFB9A9C9)
    /** Placeholders and disabled only: low contrast. */
    val TextMuted = Color(0xFF81718F)
    /** The one highlight: active marks, today, progress that matters. Sparingly. */
    val Accent = Color(0xFFC23891)
    /** [Accent] where it is text or a small icon. */
    val Pink = Color(0xFFD66AAE)
    val Danger = Color(0xFFE64C5F)
    val Warm = Color(0xFFFF7838)

    /** One art pixel of scenes, icons and dithered details. */
    val Unit = 2.dp

    /** Score 0-100 (null: no data) to a colour, for badges, heatmaps and calendars: one violet scale, pink only for the rare 95+. */
    fun score(score: Int?): Color = when {
        score == null -> Elevated
        score >= 95 -> Pink
        score >= 80 -> Light
        score >= 65 -> Royal
        score >= 50 -> Deep
        score >= 30 -> Border
        else -> Color(0xFF301A44)
    }
    /** Text and icons on top of a [score] coloured background. */
    fun onScore(score: Int?): Color = if (score != null && score >= 80) Background else Text
    /** The same scale for text on cards, where its darker steps are too dim to read. */
    fun scoreText(score: Int?): Color = when {
        score == null -> TextSoft
        score >= 95 -> Pink
        score >= 50 -> Color(0xFFC08AE0)
        else -> TextSoft
    }
}

/** Corner radii. */
object Round {
    val Card = RoundedCornerShape(16.dp)
    val Control = RoundedCornerShape(12.dp)
    val Small = RoundedCornerShape(8.dp)
}

@OptIn(ExperimentalTextApi::class)
private fun inter(weight: Int) = Font(R.font.inter, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
/** All text. Pixel art is for pictures, never for letters. */
val AppFont = FontFamily(inter(400), inter(500), inter(600), inter(700))

private fun type(size: Int, weight: Int, line: Float = 1.45f, spacing: Float = 0f) =
    TextStyle(fontFamily = AppFont, fontSize = size.sp, lineHeight = (size * line).sp, fontWeight = FontWeight(weight), letterSpacing = spacing.em)

@Composable
fun PixelTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Pixel.Primary, onPrimary = Pixel.Text, primaryContainer = Pixel.Elevated, onPrimaryContainer = Pixel.Text,
        secondary = Pixel.Light, onSecondary = Pixel.Ink, secondaryContainer = Pixel.Elevated, onSecondaryContainer = Pixel.Text,
        tertiary = Pixel.Accent, onTertiary = Pixel.Text,
        background = Pixel.Background, onBackground = Pixel.Text, surface = Pixel.Background, onSurface = Pixel.Text,
        surfaceVariant = Pixel.Elevated, onSurfaceVariant = Pixel.TextSoft, surfaceContainer = Pixel.Card, surfaceContainerHigh = Pixel.Card,
        surfaceContainerHighest = Pixel.Elevated, surfaceContainerLow = Pixel.Card, outline = Pixel.Border, outlineVariant = Pixel.Elevated,
        error = Pixel.Danger, onError = Pixel.Background,
    ),
    shapes = Shapes(Round.Small, Round.Small, Round.Control, Round.Card, Round.Card),
    typography = Typography(
        displayLarge = type(44, 700, 1.1f, -0.03f), displayMedium = type(36, 700, 1.15f, -0.025f), displaySmall = type(30, 700, 1.2f, -0.02f),
        headlineLarge = type(26, 700, 1.25f, -0.02f), headlineMedium = type(22, 700, 1.3f, -0.015f), headlineSmall = type(19, 600, 1.3f, -0.01f),
        titleLarge = type(20, 600, 1.3f, -0.01f), titleMedium = type(16, 600, 1.35f), titleSmall = type(14, 600, 1.4f),
        bodyLarge = type(16, 400), bodyMedium = type(14, 400), bodySmall = type(13, 400),
        labelLarge = type(14, 600, 1.35f), labelMedium = type(12, 500, 1.35f, 0.01f), labelSmall = type(11, 500, 1.35f, 0.02f),
    ),
) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides Pixel.Text,
        androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.bodyMedium, content = content,
    )
}
