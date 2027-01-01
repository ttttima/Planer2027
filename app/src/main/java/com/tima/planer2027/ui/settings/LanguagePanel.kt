package com.tima.planer2027.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tima.planer2027.Lang
import com.tima.planer2027.tr
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.Sprite

/** Each language is named in itself, so that it is found from the wrong one too. */
@Composable
internal fun LanguagePanel(current: Lang, onPick: (Lang) -> Unit) = SettingsGroup(tr("Language", "Język"), Sprite.BOOK) { LanguageRow(current, onPick) }

@Composable
internal fun LanguageRow(current: Lang, onPick: (Lang) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    Lang.entries.forEach { lang ->
        PixelButton(lang.label, { onPick(lang) }, Modifier.weight(1f).semantics { selected = lang == current }, if (lang == current) ButtonKind.PRIMARY else ButtonKind.SECONDARY)
    }
}
