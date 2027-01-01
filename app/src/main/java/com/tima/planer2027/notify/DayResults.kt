package com.tima.planer2027.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The results notification, every day at the time in settings (23:00 local time). */
object DayResults {
    /** Plans the next one, or cancels it if switched off. Safe to call often. */
    fun schedule(context: Context) = Unit
    /** Shows it now, for the test button in settings. */
    suspend fun showNow(context: Context) = Unit
}

/** The alarm, and the reply typed into the notification. */
class DayResultsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}

/** Reboot, app update, and clock or time zone changes: alarms and trackers must be set up again. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}
