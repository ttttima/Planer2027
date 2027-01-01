package com.tima.planer2027.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.monthName
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelIconButton
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.ui.pixel.ScreenHeader
import com.tima.planer2027.ui.pixel.Sprite
import java.time.LocalDate

/** Any day of the year: the past can be corrected, the future planned. */
@Composable
fun DayScreen(date: LocalDate, nav: Nav) {
    val today by rememberToday()
    val day = clampToYear(date)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(monthName(day.monthValue), nav::back) {
            PixelIconButton(Sprite.LEFT, "Previous day", { nav.replace(Dest.Day(day.minusDays(1))) }, enabled = day > YEAR_START)
            PixelIconButton(Sprite.RIGHT, "Next day", { nav.replace(Dest.Day(day.plusDays(1))) }, enabled = day < YEAR_END)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            PixelScene(Scene.month(day.monthValue), Modifier.fillMaxWidth().height(96.dp))
            Column(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(dateText(day), style = MaterialTheme.typography.headlineLarge)
                    Text("${relativeDay(day, today)}. ${yearProgress(day).first}.", color = Pixel.Lilac)
                }
                key(day) { DayPage(day, today, nav) }
            }
        }
    }
}
