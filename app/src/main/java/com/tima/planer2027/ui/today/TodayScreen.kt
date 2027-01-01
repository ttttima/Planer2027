package com.tima.planer2027.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tima.planer2027.data.YEAR_START
import com.tima.planer2027.tr
import com.tima.planer2027.ui.Dest
import com.tima.planer2027.ui.Nav
import com.tima.planer2027.ui.dateText
import com.tima.planer2027.ui.pixel.ButtonKind
import com.tima.planer2027.ui.pixel.Pixel
import com.tima.planer2027.ui.pixel.PixelBar
import com.tima.planer2027.ui.pixel.PixelButton
import com.tima.planer2027.ui.pixel.Scene
import com.tima.planer2027.update.UpdateBanner

/** The dashboard. Also works before and after the planner's year: the day is tracked all the same. */
@Composable
fun TodayScreen(nav: Nav) {
    val today by rememberToday()
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        HeroBackdrop(Scene.month(today.monthValue), scroll)
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
                Column(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
                    val (line, fraction) = yearProgress(today)
                    Text(dateText(today), style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(line, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.width(12.dp))
                        PixelBar(fraction, Modifier.weight(1f).height(6.dp), Pixel.Accent)
                    }
                }
                // Outside the key: a task being typed at midnight is not lost.
                val taskDraft = rememberSaveable { mutableStateOf("") }
                key(today) {
                    DayPage(today, today, nav, taskDraft) {
                        UpdateBanner()
                        if (today < YEAR_START) PixelButton(tr("Plan the first day", "Zaplanuj pierwszy dzień"), { nav.open(Dest.Day(YEAR_START)) }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
                    }
                }
            }
        }
    }
}
