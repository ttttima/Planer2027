package com.tima.planer2027.ui.today

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tima.planer2027.data.DayData
import com.tima.planer2027.data.Metric
import com.tima.planer2027.tr
import com.tima.planer2027.ui.numberText
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Lavender
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelDialog
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.PixelTextField
import com.tima.planer2027.ui.pixel.Round
import com.tima.planer2027.ui.pixel.Scene

/** A dialog that scrolls, buttons included, so nothing is out of reach above the keyboard. */
@Composable
internal fun FormDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = PixelDialog(title, onDismiss) {
    Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), content = content)
}

@Composable
internal fun DialogButton(text: String, kind: ButtonKind = ButtonKind.SECONDARY, enabled: Boolean = true, onClick: () -> Unit) =
    PixelButton(text, onClick, Modifier.fillMaxWidth(), kind, enabled = enabled)

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = Pixel.TextSoft, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

/** A quiet text button, for showing more or less. */
@Composable
internal fun TextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, label: String? = null) =
    Box(modifier.heightIn(min = 48.dp).clip(Round.Small).clickable(onClickLabel = label, role = Role.Button, onClick = onClick), Alignment.CenterStart) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = Lavender)
    }

/** A landscape as a rounded picture on top of a page. */
@Composable
internal fun Cover(scene: Scene, height: Dp) =
    PixelScene(scene, Modifier.fillMaxWidth().height(height).clip(Round.Card).border(1.dp, Pixel.Border, Round.Card))

/** Types in or corrects one number of the day. */
@Composable
internal fun MetricDialog(metric: Metric, day: DayData, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val stored = day.metrics[metric]
    val value = stored?.value
    var hours by rememberSaveable { mutableStateOf(value?.let { "${it / 60}" }.orEmpty()) }
    var minutes by rememberSaveable { mutableStateOf(value?.let { "${it % 60}" }.orEmpty()) }
    // Water is mostly added to, so its field starts empty.
    var amount by rememberSaveable { mutableStateOf(if (metric == Metric.WATER_ML) "" else amountInput(metric, value)) }
    val typed = if (metric.isDuration) parseDuration(hours, minutes) else parseAmount(metric, amount)
    fun save(v: Int?) { context.write { setManual(day.date, metric, v) }; onDismiss() }
    val done = KeyboardActions(onDone = { if (typed != null && metric != Metric.WATER_ML) save(typed) })

    FormDialog(metric.label, onDismiss) {
        if (stored?.auto != null) Hint(tr("Tracked: ${metricText(metric, stored.auto)}", "Zmierzone: ${metricText(metric, stored.auto)}"))
        if (metric.isDuration) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Hint(tr("Hours", "Godziny"))
                    PixelTextField(hours, { hours = digits(it, 2) }, "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
                }
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Hint(tr("Minutes", "Minuty"))
                    PixelTextField(minutes, { minutes = digits(it, 4) }, "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = done)
                }
            }
        } else {
            Hint(when (metric) { Metric.WATER_ML -> tr("Millilitres", "Mililitry"); Metric.DISTANCE_M -> tr("Kilometres", "Kilometry"); Metric.CALORIES -> "kcal"; else -> tr("Count", "Liczba") })
            val km = metric == Metric.DISTANCE_M
            PixelTextField(
                amount, { new -> amount = if (km) new.filter { it.isDigit() || it == '.' || it == ',' }.take(8) else digits(new, 6) }, "0",
                keyboardOptions = KeyboardOptions(keyboardType = if (km) KeyboardType.Decimal else KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = done,
            )
        }
        val empty = if (metric.isDuration) hours.isBlank() && minutes.isBlank() else amount.isBlank()
        if (typed == null && !empty) Text(
            if (metric.isDuration) tr("A day has only 24 hours.", "Doba ma tylko 24 godziny.")
            else numberText(if (metric == Metric.DISTANCE_M) metric.maxValue / 1000 else metric.maxValue).let { tr("Enter a number up to $it.", "Wpisz liczbę do $it.") },
            style = MaterialTheme.typography.bodySmall, color = Pixel.Danger,
        )
        if (metric == Metric.WATER_ML) {
            val room = metric.maxValue - (value ?: 0)
            DialogButton(tr("Add to ${metricText(metric, value ?: 0)}", "Dodaj do ${metricText(metric, value ?: 0)}"), ButtonKind.PRIMARY, typed != null && typed in 1..room) {
                typed?.let { ml -> context.write { addManual(day.date, metric, ml) } }; onDismiss()
            }
            DialogButton(tr("Set as the day's total", "Ustaw jako sumę dnia"), enabled = typed != null) { save(typed) }
        } else DialogButton(tr("Save", "Zapisz"), ButtonKind.PRIMARY, typed != null) { save(typed) }
        if (stored?.manual != null) {
            val tracked = stored.auto != null || (metric != Metric.WATER_ML && metric != Metric.WORKOUT_MIN)
            DialogButton(if (tracked) tr("Use tracked value", "Użyj zmierzonej wartości") else tr("Clear entry", "Wyczyść wpis")) { save(null) }
        }
        DialogButton(tr("Cancel", "Anuluj"), onClick = onDismiss)
    }
}

private fun digits(s: String, max: Int) = s.filter { it in '0'..'9' }.take(max)
