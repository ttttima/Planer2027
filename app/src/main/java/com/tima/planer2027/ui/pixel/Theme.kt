package com.tima.planer2027.ui.pixel

import androidx.activity.SystemBarStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.tima.planer2027.tr

/** The looks to choose from. Names are stored: never rename one. */
enum class Look { MIDNIGHT, FOREST, WHITE, BLACK;
    val label get() = when (this) { MIDNIGHT -> tr("Midnight", "Północ"); FOREST -> tr("Forest", "Las"); WHITE -> tr("White", "Biel"); BLACK -> tr("Black", "Czerń") }
    val about get() = when (this) {
        MIDNIGHT -> tr("Purple night", "Fioletowa noc"); FOREST -> tr("Green woods", "Zielony las")
        WHITE -> tr("Monochrome, light", "Jasny, bez kolorów"); BLACK -> tr("Monochrome, dark", "Ciemny, bez kolorów")
    }
    /** Only greys; main buttons are filled with the text colour. */
    val mono get() = this == WHITE || this == BLACK
}

/** The colours of one [Look], in the order of [Pixel]. */
private class Palette(vararg rgb: Int) { val colors = rgb.map { Color(it or (0xFF shl 24)) } }
private val MIDNIGHT = Palette(
    0x13091F, 0x100719, 0x160B24, 0x20112F, 0x29163D, 0x170C25,
    0x39204F, 0x7136A1, 0x563078, 0x8139B5, 0xA45BCB, 0xF4ECFA,
    0xB9A9C9, 0x81718F, 0xC23891, 0xD66AAE, 0xE64C5F, 0xFF7838,
    0x301A44, 0xC08AE0, 0xCDB8DF, 0x7C5E99, 0x9A82B3,
)
private val FOREST = Palette(
    0x0A150E, 0x07110B, 0x0C1A11, 0x12241A, 0x1A3123, 0x0B1A11,
    0x2A4936, 0x2E7546, 0x2A5939, 0x337E4B, 0x67B472, 0xF1F7EC,
    0xB2C6B2, 0x74897A, 0xB57C45, 0xDDAA6B, 0xEC6A5C, 0xF08E42,
    0x1E3829, 0x94CF9A, 0xC8DDC6, 0x658A6E, 0x88A68D,
)
private val WHITE = Palette(
    0xFFFFFF, 0xF6F6F6, 0xEFEFEF, 0xFFFFFF, 0xEAEAEA, 0xF4F4F4,
    0xD0D0D0, 0xC8C8C8, 0xBBBBBB, 0x9C9C9C, 0x2E2E2E, 0x111111,
    0x444444, 0x8A8A8A, 0x000000, 0x1A1A1A, 0xB3261E, 0x707070,
    0xDEDEDE, 0x2A2A2A, 0x333333, 0x7A7A7A, 0x666666,
)
private val BLACK = Palette(
    0x000000, 0x050505, 0x0C0C0C, 0x121212, 0x1E1E1E, 0x0A0A0A,
    0x303030, 0x4A4A4A, 0x3C3C3C, 0x5E5E5E, 0xC4C4C4, 0xF5F5F5,
    0xB4B4B4, 0x7A7A7A, 0xFFFFFF, 0xFFFFFF, 0xF07070, 0x8A8A8A,
    0x262626, 0xDADADA, 0xD8D8D8, 0x7C7C7C, 0x9A9A9A,
)

/**
 * The colours of the app: modern first, pixel art second. About 70% near-black, 20% lighter surfaces, 7% main colour and
 * accent, 3% highlights. All looks but WHITE are dark. Everything follows [look] at once, so never keep a colour in a top-level val.
 * See docs/DESIGN.md.
 */
object Pixel {
    /** Set from the settings by PlanerApp. */
    var look by mutableStateOf(Look.MIDNIGHT)
    private fun c(i: Int) = when (look) { Look.MIDNIGHT -> MIDNIGHT; Look.FOREST -> FOREST; Look.WHITE -> WHITE; Look.BLACK -> BLACK }.colors[i]

    /** Under everything, and the navigation bar. */
    val Ink get() = c(0)
    /** Screen background. */
    val Background get() = c(1)
    val BackgroundSoft get() = c(2)
    val Card get() = c(3)
    /** Surfaces on a card, chips, empty tracks. */
    val Elevated get() = c(4)
    val Input get() = c(5)
    /** Thin borders and separators. */
    val Border get() = c(6)
    /** Filled buttons and selected states, with [Text] on top. Too dark to be text itself: use [Light]. */
    val Primary get() = c(7)
    val Deep get() = c(8)
    val Royal get() = c(9)
    /** Icons, links and active labels. */
    val Light get() = c(10)
    val Text get() = c(11)
    val TextSoft get() = c(12)
    /** Placeholders and disabled only: low contrast. */
    val TextMuted get() = c(13)
    /** The one highlight: active marks, today, progress that matters. Sparingly. */
    val Accent get() = c(14)
    /** [Accent] where it is text or a small icon. */
    val Pink get() = c(15)
    val Danger get() = c(16)
    val Warm get() = c(17)
    internal val ScoreLow get() = c(18)
    internal val ScoreText get() = c(19)
    internal val Lavender get() = c(20)
    internal val ControlEdge get() = c(21)
    internal val IdleTab get() = c(22)

    /** One art pixel of scenes, icons and dithered details. */
    val Unit = 2.dp

    /** Score 0-100 (null: no data) to a colour, for badges, heatmaps and calendars: one scale of the main colour, the accent only for the rare 95+. */
    fun score(score: Int?): Color = when {
        score == null -> Elevated
        score >= 95 -> Pink
        score >= 80 -> Light
        score >= 65 -> Royal
        score >= 50 -> Deep
        score >= 30 -> Border
        else -> ScoreLow
    }
    /** Text and icons on top of a [score] coloured background. */
    fun onScore(score: Int?): Color = if (score != null && score >= 80) Background else Text
    /** The same scale for text on cards, where its darker steps are too dim to read. */
    fun scoreText(score: Int?): Color = when {
        score == null -> TextSoft
        score >= 95 -> Pink
        score >= 50 -> ScoreText
        else -> TextSoft
    }
}

/** Dark bar icons on the light look. */
fun systemBars(): SystemBarStyle = if (Pixel.look == Look.WHITE) SystemBarStyle.light(0, 0) else SystemBarStyle.dark(0)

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
