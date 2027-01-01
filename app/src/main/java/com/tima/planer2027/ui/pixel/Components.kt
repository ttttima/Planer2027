package com.tima.planer2027.ui.pixel

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Dialog
import com.tima.planer2027.data.Scoring
import com.tima.planer2027.ui.Dest
import kotlin.math.roundToInt

// The signatures here are the contract every screen is written against: looks may change, these may not.
// New optional parameters may be added at the end.

/** The stepped, bevelled box everything here is made of. [sunken] swaps light and shadow, for inputs and tracks. */
fun Modifier.pixelFrame(fill: Color, edge: Color = Pixel.Border, cut: Int = 2, sunken: Boolean = false): Modifier = drawWithCache {
    val u = Pixel.Unit.roundToPx().coerceAtLeast(1)
    val light = lerp(fill, Pixel.Light, 0.16f).toArgb(); val shade = lerp(fill, Pixel.Ink, 0.4f).toArgb()
    onDrawBehind { frame(0, size.width.toInt(), size.height.toInt(), u, cut, fill.toArgb(), edge.toArgb(), if (sunken) shade else light, if (sunken) light else shade) }
}

private fun DrawScope.frame(y: Int, w: Int, h: Int, u: Int, cut: Int, fill: Int, edge: Int, light: Int, shade: Int) =
    FrameArt.draw(w, h, u, cut, fill, edge, light, shade) { rx, ry, rw, rh, c -> drawRect(Color(c), Offset(rx.toFloat(), (y + ry).toFloat()), Size(rw.toFloat(), rh.toFloat())) }

/** Moves the content down by [units] art pixels while [pressed]. */
private fun Modifier.sink(pressed: Boolean, units: Int = 1) = offset { IntOffset(0, if (pressed) Pixel.Unit.roundToPx() * units else 0) }

/** A bordered stone panel; the building block of every screen, like a Notion block. */
@Composable
fun PixelPanel(modifier: Modifier = Modifier, accent: Color = Pixel.Border, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState(); val focused by touch.collectIsFocusedAsState()
    Column(
        modifier.sink(pressed).pixelFrame(if (pressed) PressedCrypt else Pixel.Card, if (focused) Pixel.Accent else accent, sunken = pressed)
            .then(if (onClick != null) Modifier.clickable(touch, null, role = Role.Button, onClick = onClick) else Modifier).padding(12.dp),
        content = content,
    )
}
private val PressedCrypt = Color(0xFF211442)

/** Title row of a block: sprite, title, and an optional action on the right. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, icon: Sprite? = null, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { PixelIcon(icon, null, size = 24.dp); Spacer(Modifier.width(8.dp)) }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        action?.invoke()
    }
}

/** Top of a detail screen: back arrow and a gothic title. */
@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) PixelIconButton(Sprite.LEFT, "Back", onBack)
        Text(title, Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        actions()
    }
}

enum class ButtonKind { PRIMARY, SECONDARY, DANGER }

@Composable
fun PixelButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: ButtonKind = ButtonKind.PRIMARY, icon: Sprite? = null, enabled: Boolean = true) {
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState(); val focused by touch.collectIsFocusedAsState()
    val pressed = down && enabled
    val face = if (!enabled) Pixel.Card else when (kind) { ButtonKind.PRIMARY -> Pixel.Primary; ButtonKind.SECONDARY -> Pixel.Elevated; ButtonKind.DANGER -> Pixel.Danger }
    val edge = if (focused) Pixel.Text else if (!enabled) Pixel.Elevated else if (kind == ButtonKind.SECONDARY) Pixel.Border else Pixel.Ink
    Row(
        modifier.heightIn(min = 48.dp).drawWithCache {
            val u = Pixel.Unit.roundToPx().coerceAtLeast(1)
            val w = size.width.toInt(); val h = size.height.toInt() - 2 * u
            val light = lerp(face, Color.White, if (enabled) 0.35f else 0.05f).toArgb(); val shade = lerp(face, Pixel.Ink, 0.35f).toArgb()
            val base = lerp(face, Pixel.Ink, 0.65f).toArgb()
            onDrawBehind {
                // The key stands on a dark base and sinks into it when pressed.
                if (enabled) frame(2 * u, w, h, u, 2, base, edge.toArgb(), base, base)
                frame(if (pressed || !enabled) 2 * u else 0, w, h, u, 2, face.toArgb(), edge.toArgb(), if (pressed) shade else light, if (pressed) light else shade)
            }
        }.clickable(touch, null, enabled, role = Role.Button, onClick = onClick)
            .sink(pressed || !enabled, 2).padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp + Pixel.Unit * 2),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (!enabled) Pixel.TextSoft else if (kind == ButtonKind.SECONDARY) Pixel.Text else Pixel.Ink
        if (icon != null) { PixelIcon(icon, null, size = 16.dp, tint = if (enabled) null else Pixel.TextSoft); Spacer(Modifier.width(8.dp)) }
        Text(text, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, color = ink, textAlign = TextAlign.Center)
    }
}

/** 48dp touch target. */
@Composable
fun PixelIconButton(icon: Sprite, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color? = null, enabled: Boolean = true) {
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState(); val focused by touch.collectIsFocusedAsState()
    val pressed = down && enabled
    Box(
        modifier.size(48.dp).then(if (pressed || focused) Modifier.pixelFrame(Pixel.Elevated, if (focused) Pixel.Accent else Pixel.Border, sunken = pressed) else Modifier)
            .clickable(touch, null, enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PixelIcon(icon, contentDescription, Modifier.sink(pressed), size = 24.dp, tint = if (enabled) tint else Pixel.Border)
    }
}

/** An empty box must still be easy to see. */
private val CheckEdge = Color(0xFF7D63BE)

/** A row with a checkbox; [trailing] goes on the right, outside the toggle. */
@Composable
fun PixelCheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, icon: Sprite? = null, strikeWhenChecked: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).pixelFrame(if (checked) Pixel.Elevated else Pixel.Background, if (checked) Pixel.Accent else CheckEdge, cut = 1, sunken = true), Alignment.Center) {
                if (checked) PixelIcon(Sprite.CHECK, null, size = 16.dp)
            }
            Spacer(Modifier.width(12.dp))
            if (icon != null) { PixelIcon(icon, null, size = 24.dp); Spacer(Modifier.width(8.dp)) }
            val done = checked && strikeWhenChecked
            Text(label, Modifier.weight(1f).padding(vertical = 4.dp), color = if (done) Pixel.TextSoft else Pixel.Text, textDecoration = if (done) TextDecoration.LineThrough else null)
        }
        trailing?.invoke()
    }
}

/** A settings row with an on/off switch. */
@Composable
fun PixelSwitchRow(title: String, subtitle: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) Pixel.Text else Pixel.TextSoft)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(48.dp, 24.dp).pixelFrame(if (checked && enabled) SwitchOn else Pixel.Background, if (checked && enabled) Pixel.Primary else CheckEdge, sunken = true),
            if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(24.dp).pixelFrame(if (!enabled) Pixel.Border else if (checked) Pixel.Accent else Pixel.TextSoft, Pixel.Ink))
        }
    }
}
private val SwitchOn = Color(0xFF4A2A96)

/** A segmented bar like a game's health bar. [fraction] null: no data, drawn empty. */
@Composable
fun PixelBar(fraction: Float?, modifier: Modifier = Modifier, color: Color = Pixel.Primary) {
    Spacer(modifier.fillMaxWidth().height(12.dp).drawWithCache {
        val u = Pixel.Unit.roundToPx().coerceAtLeast(1)
        val w = size.width.toInt(); val h = size.height.toInt()
        // Whole segments of 3 art pixels with gaps of 1; the left over pixels widen the last one.
        val room = w - 2 * u; val step = 4 * u
        val count = ((room + u) / step).coerceAtLeast(1)
        val lit = litSegments(count, fraction)
        val top = lerp(color, Color.White, 0.45f); val low = lerp(color, Pixel.Ink, 0.4f)
        val body = h - 2 * u
        onDrawBehind {
            frame(0, w, h, u, 1, Pixel.Ink.toArgb(), Pixel.Border.toArgb(), Pixel.Ink.toArgb(), Pixel.Ink.toArgb())
            for (i in 0 until count) {
                val x = (u + i * step).toFloat()
                val sw = (if (i == count - 1) w - u - x else 3f * u).coerceAtLeast(0f)
                val y = u.toFloat()
                drawRect(if (i < lit) color else Pixel.Elevated, Offset(x, y), Size(sw, body.toFloat()))
                if (i < lit) {
                    drawRect(top, Offset(x, y), Size(sw, u.toFloat()))
                    drawRect(low, Offset(x, y + body - u), Size(sw, u.toFloat()))
                }
            }
        }
    })
}

/** minus, value, plus. The caller clamps. */
@Composable
fun PixelStepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, label: String = "value") {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        PixelIconButton(Sprite.MINUS, "Less $label", onMinus)
        Text(
            value, Modifier.weight(1f, fill = false).widthIn(min = 64.dp).pixelFrame(Pixel.Background, cut = 1, sunken = true).padding(horizontal = 8.dp, vertical = 6.dp),
            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall,
        )
        PixelIconButton(Sprite.PLUS, "More $label", onPlus)
    }
}

@Composable
fun PixelTextField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, minLines: Int = 1, singleLine: Boolean = minLines == 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val touch = remember { MutableInteractionSource() }
    val focused by touch.collectIsFocusedAsState()
    BasicTextField(
        value, onValueChange, modifier.fillMaxWidth().heightIn(min = 48.dp).pixelFrame(Pixel.Elevated, if (focused) Pixel.Accent else CheckEdge, sunken = true).padding(12.dp),
        interactionSource = touch,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Pixel.Text), cursorBrush = SolidColor(Pixel.Accent),
        minLines = minLines, singleLine = singleLine, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
        decorationBox = { field -> Box { if (value.isEmpty()) Text(placeholder, color = Pixel.TextSoft, style = MaterialTheme.typography.bodyLarge); field() } },
    )
}

/** The day's score in a big emblem: shield, progress ring, number and rank letter, or "--" without data. Any square size works. */
@Composable
fun ScoreEmblem(score: Int?, modifier: Modifier = Modifier) {
    val rank = score?.let { Scoring.rank(it) }
    val said = if (score == null || rank == null) "No score yet" else "Score $score of 100, rank ${rank.first}, ${rank.second}"
    val image = remember(score) {
        Bitmap.createBitmap(EmblemArt.render(score, Pixel.score(score).toArgb()), EmblemArt.SIZE, EmblemArt.SIZE, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    BoxWithConstraints(modifier.size(128.dp).clearAndSetSemantics { contentDescription = said }, Alignment.Center) {
        val side = min(maxWidth, maxHeight)
        // Sized to the shield, not to the font scale, so 100 always fits.
        fun Modifier.at(y: Float) = offset { IntOffset(0, (side.toPx() * (y / EmblemArt.SIZE - 0.5f)).roundToInt()) }
        val density = LocalDensity.current
        fun fit(part: Float) = with(density) { (side * part).toSp() }
        Canvas(Modifier.size(side)) { drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None) }
        Text(
            score?.toString() ?: "--", Modifier.at(28.5f), color = Pixel.Text, maxLines = 1, softWrap = false,
            style = TextStyle(fontFamily = AppFont, fontSize = fit(0.45f), lineHeight = fit(0.45f)),
        )
        if (rank != null) Text(
            rank.first, Modifier.at(52f), color = Pixel.onScore(score), maxLines = 1, softWrap = false,
            style = TextStyle(fontFamily = AppFont, fontSize = fit(0.18f), lineHeight = fit(0.18f)),
        )
    }
}

@Composable
fun PixelDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismiss) {
        PixelPanel(accent = Pixel.Primary) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

private val TAB_ICONS = mapOf(Dest.Today to Sprite.CASTLE, Dest.Year to Sprite.CALENDAR, Dest.Journal to Sprite.BOOK, Dest.Stats to Sprite.CHART, Dest.Settings to Sprite.GEAR)

/** The five tabs. [current] is a tab. Handles the navigation bar inset. */
@Composable
fun PixelNavBar(current: Dest, onSelect: (Dest) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(Pixel.Ink).drawBehind {
            val u = Pixel.Unit.roundToPx().toFloat()
            drawRect(Pixel.Border, size = Size(size.width, u)); drawRect(Pixel.Card, Offset(0f, u), Size(size.width, u))
        }.navigationBarsPadding().padding(top = Pixel.Unit * 2).selectableGroup(),
    ) {
        for (d in Dest.TABS) {
            val on = d == current
            val touch = remember { MutableInteractionSource() }
            val pressed by touch.collectIsPressedAsState(); val focused by touch.collectIsFocusedAsState()
            val label = MaterialTheme.typography.labelSmall
            // Five tabs on a 360dp phone: labels stop growing where they would no longer fit.
            val size = with(LocalDensity.current) { min(label.fontSize.toDp(), 17.dp).toSp() }
            Column(
                Modifier.weight(1f).heightIn(min = 56.dp).padding(horizontal = 2.dp)
                    .then(if (on || focused) Modifier.pixelFrame(Pixel.Elevated, if (focused) Pixel.Accent else Pixel.Border) else Modifier)
                    .then(if (on) Modifier.drawBehind { // A gold clasp on top of the open tab.
                        val u = Pixel.Unit.roundToPx().toFloat()
                        val left = ((this.size.width / u / 2).toInt() - 6) * u
                        drawRect(Pixel.Accent, Offset(left, 0f), Size(12 * u, u)); drawRect(Pixel.Accent, Offset(left + 2 * u, u), Size(8 * u, u))
                    } else Modifier)
                    .selectable(on, touch, null, role = Role.Tab) { onSelect(d) }.sink(pressed).padding(vertical = 6.dp),
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                PixelIcon(TAB_ICONS.getValue(d), null, size = 24.dp, tint = if (on) null else IdleTab)
                Text(
                    d.encode().replaceFirstChar(Char::uppercase), style = label.copy(fontSize = size), maxLines = 1, softWrap = false,
                    color = if (on) Pixel.Accent else Pixel.TextSoft,
                )
            }
        }
    }
}
private val IdleTab = Color(0xFF8A74C4)

/** The app's backdrop: near-black purple with a soft violet light and a faint dithered pixel texture. Cheap: drawn once. */
fun Modifier.atmosphere(): Modifier = background(Pixel.Background)
