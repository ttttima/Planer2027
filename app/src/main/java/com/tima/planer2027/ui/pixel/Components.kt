package com.tima.planer2027.ui.pixel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.tima.planer2027.ui.Dest

// The signatures here are the contract every screen is written against: looks may change, these may not.
// New optional parameters may be added at the end.

/** A bordered stone panel; the building block of every screen, like a Notion block. */
@Composable
fun PixelPanel(modifier: Modifier = Modifier, accent: Color = Pixel.Edge, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.background(Pixel.Crypt).border(Pixel.Unit, accent)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(12.dp),
        content = content,
    )
}

/** Title row of a block: sprite, title, and an optional action on the right. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, icon: Sprite? = null, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { PixelIcon(icon, null, size = 24.dp); Spacer(Modifier.width(8.dp)) }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        action?.invoke()
    }
}

/** Top of a detail screen: back arrow and a gothic title. */
@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) PixelIconButton(Sprite.LEFT, "Back", onBack)
        Text(title, Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.headlineMedium)
        actions()
    }
}

enum class ButtonKind { PRIMARY, SECONDARY, DANGER }

@Composable
fun PixelButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: ButtonKind = ButtonKind.PRIMARY, icon: Sprite? = null, enabled: Boolean = true) {
    val bg = when (kind) { ButtonKind.PRIMARY -> Pixel.Violet; ButtonKind.SECONDARY -> Pixel.Stone; ButtonKind.DANGER -> Pixel.Blood }
    Row(
        modifier.heightIn(min = 48.dp).background(if (enabled) bg else Pixel.Stone).border(Pixel.Unit, Pixel.Edge)
            .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { PixelIcon(icon, null, size = 16.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled && kind != ButtonKind.SECONDARY) Pixel.Void else if (enabled) Pixel.Moon else Pixel.Mist)
    }
}

/** 48dp touch target. */
@Composable
fun PixelIconButton(icon: Sprite, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color? = null, enabled: Boolean = true) {
    Box(modifier.size(48.dp).clickable(enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        PixelIcon(icon, contentDescription, size = 24.dp, tint = if (enabled) tint else Pixel.Edge)
    }
}

/** A row with a checkbox; [trailing] goes on the right, outside the toggle. */
@Composable
fun PixelCheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, icon: Sprite? = null, strikeWhenChecked: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).background(Pixel.Stone).border(Pixel.Unit, if (checked) Pixel.Gold else Pixel.Edge), Alignment.Center) {
                if (checked) PixelIcon(Sprite.CHECK, null, size = 16.dp)
            }
            Spacer(Modifier.width(12.dp))
            if (icon != null) { PixelIcon(icon, null, size = 24.dp); Spacer(Modifier.width(8.dp)) }
            Text(label, color = if (checked && strikeWhenChecked) Pixel.Mist else Pixel.Moon)
        }
        trailing?.invoke()
    }
}

/** A settings row with an on/off switch. */
@Composable
fun PixelSwitchRow(title: String, subtitle: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Pixel.Mist)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(48.dp, 24.dp).background(if (checked) Pixel.Violet else Pixel.Stone).border(Pixel.Unit, Pixel.Edge), if (checked) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(24.dp).background(if (checked) Pixel.Gold else Pixel.Mist))
        }
    }
}

/** A segmented bar like a game's health bar. [fraction] null: no data, drawn empty. */
@Composable
fun PixelBar(fraction: Float?, modifier: Modifier = Modifier, color: Color = Pixel.Violet) {
    Box(modifier.fillMaxWidth().height(12.dp).background(Pixel.Stone).border(Pixel.Unit, Pixel.Edge)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth((fraction ?: 0f).coerceIn(0f, 1f)).padding(Pixel.Unit).background(color))
    }
}

/** minus, value, plus. The caller clamps. */
@Composable
fun PixelStepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, label: String = "value") {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        PixelIconButton(Sprite.MINUS, "Less $label", onMinus)
        Text(value, Modifier.widthIn(min = 64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.titleSmall)
        PixelIconButton(Sprite.PLUS, "More $label", onPlus)
    }
}

@Composable
fun PixelTextField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, minLines: Int = 1, singleLine: Boolean = minLines == 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    BasicTextField(
        value, onValueChange, modifier.fillMaxWidth().heightIn(min = 48.dp).background(Pixel.Stone).border(Pixel.Unit, Pixel.Edge).padding(12.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Pixel.Moon), cursorBrush = SolidColor(Pixel.Gold),
        minLines = minLines, singleLine = singleLine, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
        decorationBox = { field -> Box { if (value.isEmpty()) Text(placeholder, color = Pixel.Mist, style = MaterialTheme.typography.bodyLarge); field() } },
    )
}

/** The day's score in a big emblem: number and rank, or "--" without data. */
@Composable
fun ScoreEmblem(score: Int?, modifier: Modifier = Modifier) {
    Column(modifier.size(128.dp).background(Pixel.Crypt).border(Pixel.Unit * 2, Pixel.score(score)), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(score?.toString() ?: "--", style = MaterialTheme.typography.displayMedium, color = if (score == null) Pixel.Mist else Pixel.score(score))
        if (score != null) Text(com.tima.planer2027.data.Scoring.rank(score).second, style = MaterialTheme.typography.labelMedium, color = Pixel.Mist)
    }
}

@Composable
fun PixelDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismiss) {
        PixelPanel(accent = Pixel.Violet) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/** The five tabs. [current] is a tab. Handles the navigation bar inset. */
@Composable
fun PixelNavBar(current: Dest, onSelect: (Dest) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().background(Pixel.Void).navigationBarsPadding()) {
        listOf(Dest.Today to Sprite.CASTLE, Dest.Year to Sprite.CALENDAR, Dest.Journal to Sprite.BOOK, Dest.Stats to Sprite.CHART, Dest.Settings to Sprite.GEAR).forEach { (d, s) ->
            val name = d.encode().replaceFirstChar(Char::uppercase)
            Column(Modifier.weight(1f).heightIn(min = 56.dp).clickable(role = Role.Tab) { onSelect(d) }, Arrangement.Center, Alignment.CenterHorizontally) {
                PixelIcon(s, null, size = 24.dp, tint = if (d == current) null else Pixel.Edge)
                Text(name, style = MaterialTheme.typography.labelSmall, color = if (d == current) Pixel.Gold else Pixel.Mist)
            }
        }
    }
}
