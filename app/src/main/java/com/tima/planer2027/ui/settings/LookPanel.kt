package com.tima.planer2027.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.tima.planer2027.tr
import com.tima.planer2027.ui.pixel.Look
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.Round
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.pixel.Sprite

/** The looks side by side, each shown by its own landscape. */
@Composable
internal fun LookPanel(current: Look, onPick: (Look) -> Unit) = SettingsGroup(tr("Theme", "Motyw"), Sprite.GEM) {
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(12.dp)) {
        Look.entries.forEach { look ->
            val on = look == current
            Column(
                Modifier.weight(1f).clip(Round.Control).background(if (on) Pixel.Elevated else Pixel.Input)
                    .border(if (on) 2.dp else 1.dp, if (on) Pixel.Light else Pixel.Border, Round.Control)
                    .selectable(on, role = Role.RadioButton) { onPick(look) },
            ) {
                PixelScene(Scene.HORIZON, Modifier.fillMaxWidth().height(96.dp), animated = false, look = look)
                Column(Modifier.padding(12.dp)) {
                    Text(look.label, style = MaterialTheme.typography.titleSmall)
                    Text(look.about, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft)
                }
            }
        }
    }
}
