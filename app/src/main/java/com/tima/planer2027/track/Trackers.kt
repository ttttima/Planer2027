package com.tima.planer2027.track

import android.content.Context
import android.content.Intent

/** What a tracker needs before it can work, for onboarding and settings. */
enum class Access { USAGE, STEPS, LOCATION, BACKGROUND_LOCATION, HEALTH_CONNECT, NOTIFICATIONS, EXACT_ALARM }

/** The one entry point to everything that is tracked automatically. */
object Trackers {
    /** Starts or stops background work to match settings and permissions. Cheap, safe to call often, never throws. */
    fun start(context: Context) = Unit

    /** Reads every source now and stores today and the last days. Never throws. */
    suspend fun sync(context: Context) = Unit

    /** Whether [access] is granted now. */
    fun has(context: Context, access: Access): Boolean = false
    /** Whether this phone supports it at all. */
    fun supported(context: Context, access: Access): Boolean = true
    /** Runtime permissions to request for [access]; empty when it is granted on a system screen instead. */
    fun permissions(access: Access): Array<String> = emptyArray()
    /** The system screen that grants [access]; null when [permissions] is enough. */
    fun settingsIntent(context: Context, access: Access): Intent? = null
}
