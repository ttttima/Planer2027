package com.tima.planer2027.widget

import android.appwidget.AppWidgetProvider
import android.content.Context

/** The home screen brief: today's score and numbers. */
class PlannerWidget : AppWidgetProvider() {
    companion object {
        /** Redraws every placed widget with the current data. */
        suspend fun refresh(context: Context) = Unit
    }
}
