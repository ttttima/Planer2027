package com.tima.planer2027.track

// When to ask "do you really want to watch this?" at home. Pure, unit tested.

/** The center of the home, kept only on this phone: not in backup files, not in logs. */
data class Home(val lat: Double, val lon: Double)

/** TikTok goes by different names in different countries. */
val TIKTOK = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go")

internal const val ASK_EVERY_MS = 10 * MINUTE_MS

/** Home is a flat and its yard; indoors a fix is often wrong by more than that, but not without limit. */
internal fun atHome(metres: Float, accuracy: Float): Boolean = metres <= 100f + minOf(accuracy, 100f)

/** The app in front after [events], oldest first, when [front] was there before; null for none or a dark screen. */
internal fun frontApp(front: String?, events: List<RawEvent>): String? = events.fold(front) { now, e ->
    when (e.type) {
        RESUMED -> e.pkg
        PAUSED, STOPPED -> now.takeIf { it != e.pkg }
        SCREEN_OFF -> null
        else -> now
    }
}
private const val RESUMED = 1
private const val PAUSED = 2
private const val SCREEN_OFF = 16
private const val STOPPED = 23

/**
 * One app being watched. [askedAt] and [seenAt] in time since boot. [watched]: how long it was in front since the last
 * real break, so that a short look at another app neither resets the count nor brings a new question at once.
 */
internal data class Watching(val app: String, val seenAt: Long, val watched: Long = 0, val askedAt: Long? = null) {
    fun due(now: Long) = askedAt == null || now - askedAt >= ASK_EVERY_MS
}

/** [app] is in front at [now]. */
internal fun watch(before: Watching?, app: String, now: Long): Watching = when {
    before == null || before.app != app || now - before.seenAt >= ASK_EVERY_MS -> Watching(app, now)
    // A longer hole means it was not in front all the time.
    else -> before.copy(seenAt = now, watched = before.watched + (now - before.seenAt).takeIf { it <= MINUTE_MS }.let { it ?: 0 })
}
