package com.tima.planer2027.ui.pixel

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Dialog
import com.tima.planer2027.Words
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.tr
import com.tima.planer2027.ui.Dest
import kotlin.math.PI
import kotlin.math.ceil

// The signatures here are the contract every screen is written against: looks may change, these may not.
// New optional parameters may be added at the end.

/** Labels and icons of quiet controls. */
internal val Lavender get() = Pixel.Lavender
/** The outline of an empty box or switch: brighter than [Pixel.Border], or nobody would find it. */
internal val ControlEdge get() = Pixel.ControlEdge
private val DisabledInk get() = lerp(Pixel.Card, Pixel.TextMuted, 0.75f)
private val FocusWidth = 2.dp

/** A plain rounded surface with a thin border. [cut] and [sunken] are left from the old frames and do nothing. */
@Suppress("UNUSED_PARAMETER")
fun Modifier.pixelFrame(fill: Color, edge: Color = Pixel.Border, cut: Int = 2, sunken: Boolean = false): Modifier =
    background(fill, Round.Control).border(1.dp, edge, Round.Control)

@Composable
private fun calm(color: Color) = animateColorAsState(color, tween(150), label = "colour").value

/** 0 at rest, more under a pointer, most while pressed. */
@Composable
private fun InteractionSource.warmth(): Float {
    val pressed by collectIsPressedAsState(); val hovered by collectIsHoveredAsState()
    return if (pressed) 1f else if (hovered) 0.5f else 0f
}

/** Keyboard focus, always drawn the same way. */
@Composable
private fun Modifier.focusRing(touch: InteractionSource, shape: Shape): Modifier {
    val focused by touch.collectIsFocusedAsState()
    return if (focused) border(FocusWidth, Pixel.Light, shape) else this
}

/** The same around a row that has no surface of its own, with a little air, so it does not cut through the content. */
@Composable
private fun Modifier.rowFocusRing(touch: InteractionSource): Modifier {
    val focused by touch.collectIsFocusedAsState()
    return if (!focused) this else drawBehind {
        val out = 5.dp.toPx()
        drawRoundRect(Pixel.Light, Offset(-out, 0f), Size(size.width + 2 * out, size.height), CornerRadius(8.dp.toPx()), Stroke(FocusWidth.toPx()))
    }
}

/** A card; the building block of every screen, like a Notion block. [accent] only tints its border. */
@Composable
fun PixelPanel(modifier: Modifier = Modifier, accent: Color = Pixel.Border, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val warmth = touch.warmth()
    val edge = lerp(Pixel.Border, accent, 0.45f)
    Column(
        modifier.background(calm(lerp(Pixel.Card, Pixel.Elevated, warmth * 0.7f)), Round.Card)
            .border(1.dp, calm(lerp(edge, Pixel.Light, warmth * 0.3f)), Round.Card).focusRing(touch, Round.Card)
            .then(if (onClick != null) Modifier.clickable(touch, null, role = Role.Button, onClick = onClick) else Modifier).padding(16.dp),
        content = content,
    )
}

/** Title row of a block: sprite, title, and an optional action on the right. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, icon: Sprite? = null, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { PixelIcon(icon, null, size = 20.dp); Spacer(Modifier.width(10.dp)) }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        action?.invoke()
    }
}

/** Top of a screen: an optional back arrow and the title. */
@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) PixelIconButton(Sprite.LEFT, tr("Back", "Wstecz"), onBack)
        Text(
            title, Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 4.dp, end = 8.dp).semantics { heading() },
            style = if (onBack == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
        )
        actions()
    }
}

enum class ButtonKind { PRIMARY, SECONDARY, DANGER }

internal class ButtonColors(val fill: Color, val edge: Color, val ink: Color)
/** [warmth] 1 is pressed. */
internal fun buttonColors(kind: ButtonKind, enabled: Boolean, warmth: Float = 0f): ButtonColors = when {
    !enabled -> ButtonColors(Pixel.Card, Pixel.Border, DisabledInk)
    kind == ButtonKind.PRIMARY && Pixel.look.mono -> lerp(Pixel.Text, Pixel.TextSoft, warmth * 0.5f).let { ButtonColors(it, it, Pixel.Background) }
    kind == ButtonKind.PRIMARY -> ButtonColors(lerp(Pixel.Primary, Pixel.Royal, warmth), lerp(Pixel.Royal, Pixel.Light, 0.2f + warmth * 0.4f), Pixel.Text)
    kind == ButtonKind.SECONDARY -> ButtonColors(lerp(Pixel.Elevated, Pixel.Deep, warmth * 0.5f), lerp(Pixel.Border, Pixel.Light, 0.25f + warmth * 0.35f), Lavender)
    else -> ButtonColors(lerp(Pixel.Card, Pixel.Danger, 0.14f + warmth * 0.12f), lerp(Pixel.Border, Pixel.Danger, 0.5f + warmth * 0.3f), lerp(Pixel.Danger, Pixel.Text, 0.45f))
}

@Composable
fun PixelButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: ButtonKind = ButtonKind.PRIMARY, icon: Sprite? = null, enabled: Boolean = true) {
    val touch = remember { MutableInteractionSource() }
    val look = buttonColors(kind, enabled, if (enabled) touch.warmth() else 0f)
    val fill = calm(look.fill)
    // Light falls on the upper edge of a filled button, barely.
    val shine = if (enabled && kind == ButtonKind.PRIMARY && !Pixel.look.mono) lerp(fill, Pixel.Royal, 0.6f) else fill
    Row(
        modifier.heightIn(min = 48.dp).background(Brush.verticalGradient(listOf(shine, fill)), Round.Control)
            .border(1.dp, calm(look.edge), Round.Control).focusRing(touch, Round.Control)
            .clickable(touch, null, enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { PixelIcon(icon, null, size = 18.dp, tint = look.ink); Spacer(Modifier.width(8.dp)) }
        Text(text, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, color = look.ink, textAlign = TextAlign.Center)
    }
}

/** 48dp touch target. */
@Composable
fun PixelIconButton(icon: Sprite, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color? = null, enabled: Boolean = true) {
    val touch = remember { MutableInteractionSource() }
    val warmth = if (enabled) touch.warmth() else 0f
    Box(
        modifier.size(48.dp).clickable(touch, null, enabled, role = Role.Button, onClick = onClick).padding(4.dp)
            .background(calm(Pixel.Deep.copy(alpha = warmth * 0.6f)), Round.Control).focusRing(touch, Round.Control),
        contentAlignment = Alignment.Center,
    ) {
        PixelIcon(icon, contentDescription, size = 20.dp, tint = if (enabled) tint ?: Lavender else lerp(Pixel.Card, Pixel.TextMuted, 0.5f))
    }
}

private val CheckShape = RoundedCornerShape(7.dp)

@Composable
private fun CheckBox(checked: Boolean) {
    val fill = calm(if (checked) Pixel.Primary else Pixel.Input)
    val edge = calm(if (checked) lerp(Pixel.Royal, Pixel.Light, 0.3f) else ControlEdge)
    Canvas(Modifier.size(24.dp).background(fill, CheckShape).border(1.5.dp, edge, CheckShape)) {
        if (!checked) return@Canvas
        val tick = Path().apply { moveTo(size.width * 0.28f, size.height * 0.52f); lineTo(size.width * 0.44f, size.height * 0.67f); lineTo(size.width * 0.73f, size.height * 0.35f) }
        drawPath(tick, Pixel.Text, style = Stroke(2.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** A row with a checkbox; [trailing] goes on the right, outside the toggle. */
@Composable
fun PixelCheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, icon: Sprite? = null, strikeWhenChecked: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    val touch = remember { MutableInteractionSource() }
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).rowFocusRing(touch).clip(Round.Small)
                .toggleable(checked, touch, LocalIndication.current, role = Role.Checkbox, onValueChange = onCheckedChange),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckBox(checked)
            Spacer(Modifier.width(12.dp))
            if (icon != null) { PixelIcon(icon, null, size = 20.dp); Spacer(Modifier.width(10.dp)) }
            val done = checked && strikeWhenChecked
            Text(label, Modifier.weight(1f).padding(vertical = 4.dp), color = calm(if (done) Pixel.TextSoft else Pixel.Text), textDecoration = if (done) TextDecoration.LineThrough else null)
        }
        trailing?.invoke()
    }
}

/** A settings row with an on/off switch. */
@Composable
fun PixelSwitchRow(title: String, subtitle: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val touch = remember { MutableInteractionSource() }
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).rowFocusRing(touch).clip(Round.Small)
            .toggleable(checked, touch, LocalIndication.current, enabled, Role.Switch, onCheckedChange).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) Pixel.Text else Pixel.TextSoft)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
        }
        Spacer(Modifier.width(16.dp))
        val on = checked && enabled
        val at by animateDpAsState(if (checked) 22.dp else 4.dp, tween(150), label = "thumb")
        Box(
            Modifier.size(46.dp, 28.dp).background(calm(if (on) Pixel.Primary else Pixel.Input), CircleShape)
                .border(1.5.dp, calm(if (on) lerp(Pixel.Royal, Pixel.Light, 0.3f) else if (enabled) ControlEdge else Pixel.Border), CircleShape),
            Alignment.CenterStart,
        ) {
            Box(Modifier.offset { IntOffset(at.roundToPx(), 0) }.size(20.dp).background(calm(if (on) Pixel.Text else if (enabled) Pixel.TextSoft else DisabledInk), CircleShape))
        }
    }
}

/** A slim progress bar whose end dissolves into pixels. [fraction] null: no data, an empty track. */
@Composable
fun PixelBar(fraction: Float?, modifier: Modifier = Modifier, color: Color = if (Pixel.look.mono) Pixel.Light else Pixel.Primary) {
    Spacer(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Track).drawWithCache {
        // Whole device pixels, or the squares would blur.
        val u = (size.height / BarArt.ROWS).toInt().coerceAtLeast(1)
        val count = ceil(size.width / u).toInt()
        val lit = litSegments(count, fraction); val solid = BarArt.solid(lit, count)
        val cells = buildList {
            for (i in solid until lit) {
                val rows = BarArt.column(i, lit, count)
                for (r in 0 until BarArt.ROWS) if (rows shr r and 1 == 1) add(Offset((i * u).toFloat(), (r * u).toFloat()))
            }
        }
        // The last row takes the left over pixels of the height.
        val rest = size.height - (BarArt.ROWS - 1) * u
        onDrawBehind {
            if (solid > 0) drawRect(color, size = Size((solid * u).toFloat(), size.height))
            for (c in cells) drawRect(color, c, Size(u.toFloat(), if (c.y >= (BarArt.ROWS - 1) * u) rest else u.toFloat()))
        }
    })
}
/** Seen on [Pixel.Card] and on [Pixel.Background] alike. */
private val Track get() = lerp(Pixel.Elevated, Pixel.Border, 0.6f)

/** minus, value, plus. The caller clamps. */
@Composable
fun PixelStepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, label: String = tr("value", "wartość")) {
    Row(modifier.background(Pixel.Input, Round.Control).border(1.dp, Pixel.Border, Round.Control), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        PixelIconButton(Sprite.MINUS, tr("Less $label", "Mniej: $label"), onMinus)
        Text(
            value, Modifier.weight(1f, fill = false).widthIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 6.dp),
            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false,
        )
        PixelIconButton(Sprite.PLUS, tr("More $label", "Więcej: $label"), onPlus)
    }
}

@Composable
fun PixelTextField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, minLines: Int = 1, singleLine: Boolean = minLines == 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val touch = remember { MutableInteractionSource() }
    val focused by touch.collectIsFocusedAsState(); val hovered by touch.collectIsHoveredAsState()
    val edge = calm(if (focused) Pixel.Light else if (hovered) ControlEdge else Pixel.Border)
    BasicTextField(
        value, onValueChange, modifier.fillMaxWidth().heightIn(min = 48.dp).background(Pixel.Input, Round.Control).border(if (focused) 1.5.dp else 1.dp, edge, Round.Control).padding(horizontal = 14.dp, vertical = 12.dp),
        interactionSource = touch,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Pixel.Text), cursorBrush = SolidColor(Pixel.Pink),
        minLines = minLines, singleLine = singleLine, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
        decorationBox = { field -> Box { if (value.isEmpty()) Text(placeholder, color = Pixel.TextSoft, style = MaterialTheme.typography.bodyLarge); field() } },
    )
}

/** The day's score as a ring of small squares around the number and its rank, or "--" without data. Any square size works. */
@Composable
fun ScoreEmblem(score: Int?, modifier: Modifier = Modifier) {
    val rank = score?.let { Scoring.rank(it) }
    val said = if (score == null || rank == null) tr("No score yet", "Nie ma jeszcze wyniku") else tr("Score $score of 100, rank ${rank.first}, ${rank.second}", "Wynik $score na 100, ranga ${rank.first}, ${rank.second}")
    BoxWithConstraints(modifier.size(128.dp).clearAndSetSemantics { contentDescription = said }, Alignment.Center) {
        val side = min(maxWidth, maxHeight)
        // Sized to the ring, not to the font scale, so 100 always fits.
        val density = LocalDensity.current
        fun fit(part: Float) = with(density) { (side * part).toSp() }
        Canvas(Modifier.size(side)) {
            val pitch = (size.width * 0.5f - 1) * 2 * PI.toFloat() / (EmblemArt.COLUMNS + 2 * PI.toFloat())
            val square = pitch * 0.76f
            for (i in 0 until EmblemArt.COLUMNS) {
                val rows = EmblemArt.column(i, score)
                val color = lerp(if (Pixel.look.mono) Pixel.ControlEdge else Pixel.Primary, Pixel.Pink, i / (EmblemArt.COLUMNS - 1f))
                rotate((i + 0.5f) * 360f / EmblemArt.COLUMNS) {
                    for (r in 0 until EmblemArt.ROWS) {
                        val lit = rows shr r and 1 == 1
                        // The bare track is only the middle row: thin.
                        if (!lit && r != 1) continue
                        drawRect(if (lit) color else Track, Offset((size.width - square) / 2, 1 + r * pitch), Size(square, square))
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                score?.toString() ?: "--", color = if (score == null) Pixel.TextSoft else Pixel.Text, maxLines = 1, softWrap = false,
                style = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = fit(0.3f), lineHeight = fit(0.33f), letterSpacing = (-0.04f).em),
            )
            if (rank != null) Text(
                tr("Rank ${rank.first}", "Ranga ${rank.first}"), color = Pixel.TextSoft, maxLines = 1, softWrap = false,
                style = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Medium, fontSize = fit(0.095f), lineHeight = fit(0.125f)),
            )
        }
    }
}

/** A card on the dimmed screen. Long content scrolls itself. */
@Composable
fun PixelDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismiss) {
        PixelPanel(Modifier.widthIn(max = 480.dp), accent = Pixel.Primary) {
            Text(title, Modifier.padding(top = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

private val TAB_ICONS = mapOf(Dest.Today to Sprite.CASTLE, Dest.Year to Sprite.CALENDAR, Dest.Journal to Sprite.BOOK, Dest.Stats to Sprite.CHART, Dest.Settings to Sprite.GEAR)

private fun tabName(d: Dest): String = when (d) {
    Dest.Today -> tr("Today", "Dziś")
    Dest.Year -> tr("Year", "Rok")
    Dest.Journal -> tr("Journal", "Dziennik")
    Dest.Stats -> tr("Stats", "Statystyki")
    Dest.Settings -> tr("Settings", "Ustawienia")
    else -> error("Not a tab: $d")
}

/** The five tabs. [current] is a tab. Handles the navigation bar inset. */
@Composable
fun PixelNavBar(current: Dest, onSelect: (Dest) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().background(Pixel.Ink).drawBehind { drawRect(Pixel.Border, size = Size(size.width, 1.dp.toPx())) }.navigationBarsPadding(),
        Alignment.TopCenter,
    ) {
        Row(Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().padding(horizontal = 4.dp).selectableGroup()) {
            for (d in Dest.TABS) {
                val on = d == current
                val touch = remember { MutableInteractionSource() }
                val label = MaterialTheme.typography.labelSmall
                // Five tabs on a 360dp phone: labels stop growing where they would no longer fit.
                val size = with(LocalDensity.current) { min(label.fontSize.toDp(), if (Words.polish) 12.5.dp else 15.dp).toSp() }
                val mark = calm(if (on) Pixel.Accent else Pixel.Accent.copy(alpha = 0f))
                Column(
                    Modifier.weight(1f).heightIn(min = 64.dp).selectable(on, touch, null, role = Role.Tab) { onSelect(d) }
                        .drawBehind { drawRect(mark, Offset((this.size.width - 20.dp.toPx()) / 2, 0f), Size(20.dp.toPx(), 2.dp.toPx())) }
                        .padding(top = 8.dp, bottom = 6.dp),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    val warmth = touch.warmth()
                    val pill = if (on) lerp(Pixel.Deep, Pixel.Primary, warmth * 0.6f) else Pixel.Deep.copy(alpha = warmth * 0.5f)
                    Box(Modifier.size(56.dp, 30.dp).background(calm(pill), CircleShape).focusRing(touch, CircleShape), Alignment.Center) {
                        PixelIcon(TAB_ICONS.getValue(d), null, size = 20.dp, tint = calm(if (on) Pixel.Text else IdleTab))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tabName(d), style = label.copy(fontSize = size, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                        maxLines = 1, softWrap = false, color = calm(if (on) Pixel.Text else Pixel.TextSoft),
                    )
                }
            }
        }
    }
}
private val IdleTab get() = Pixel.IdleTab

/** On wide windows the content stays centred and no wider than this. */
internal val MaxContentWidth = 720.dp

/** Backdrops by size in art pixels: a phone needs two, upright and turned. */
private val backdrops = LruCache<Triple<Look, Int, Int>, ImageBitmap>(2)

/** The app's backdrop: near-black purple with a soft violet light and a faint dithered pixel texture. Cheap: drawn once. */
fun Modifier.atmosphere(): Modifier = drawWithCache {
    val u = Pixel.Unit.roundToPx().coerceAtLeast(1)
    val w = (size.width / u).toInt() + 1; val h = (size.height / u).toInt() + 1
    val key = Triple(Pixel.look, w, h)
    val image = backdrops.get(key) ?: BackdropArt.render(w, h, Pixel.Background.toArgb(), BackdropGlow.toArgb(), BackdropWhisper.toArgb(), Pixel.Light.toArgb())
        .let { Bitmap.createBitmap(it, w, h, Bitmap.Config.ARGB_8888).asImageBitmap() }.also { backdrops.put(key, it) }
    onDrawBehind { drawImage(image, dstSize = IntSize(w * u, h * u), filterQuality = FilterQuality.None) }
}
internal val BackdropGlow get() = lerp(Pixel.Background, Pixel.Primary, 0.26f)
internal val BackdropWhisper get() = lerp(Pixel.Background, Pixel.Accent, if (Pixel.look.mono) 0.05f else 0.1f)
