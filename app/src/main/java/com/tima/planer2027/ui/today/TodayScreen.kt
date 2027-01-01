package com.tima.planer2027.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.PixelScene
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.update.UpdateBanner

/** The dashboard. Also works before and after the planner's year: the day is tracked all the same. */
@Composable
fun TodayScreen(nav: Nav) {
    val today by rememberToday()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PixelScene(Scene.month(today.monthValue), Modifier.fillMaxWidth().height(144.dp))
        Column(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp)) {
            Column {
                val (line, fraction) = yearProgress(today)
                Text(dateText(today), style = MaterialTheme.typography.headlineLarge)
                Text(line, color = Pixel.Light)
                Spacer(Modifier.height(4.dp))
                PixelBar(fraction, color = Pixel.Accent)
                UpdateBanner(Modifier.padding(top = 12.dp))
            }
            if (today < YEAR_START) PixelButton("Plan the first day", { nav.open(Dest.Day(YEAR_START)) }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
            // Outside the key: a quest being typed at midnight is not lost.
            val questDraft = rememberSaveable { mutableStateOf("") }
            key(today) { DayPage(today, today, nav, questDraft) }
        }
    }
}
