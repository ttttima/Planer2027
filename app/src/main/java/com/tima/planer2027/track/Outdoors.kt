package com.tima.planer2027.track

// How time outdoors is estimated. Pure, unit tested.

/** Where a sample found its owner. Only [outdoors] places count as fresh air. */
internal enum class Place(val outdoors: Boolean) { INDOORS(false), OUTDOORS(true), WALKING(true), RIDING(false) }

/**
 * What the satellite receiver saw. [signal]: average C/N0 in dB-Hz of the 4 strongest satellites, 0 with fewer than 4.
 * [used]: satellites in the fix. [accuracy] in metres and [speed] in m/s (the median of the look) are null without a fix.
 */
internal data class SkyView(val signal: Float, val used: Int, val accuracy: Float? = null, val speed: Float? = null) {
    /** A fix made of no satellites does not exist: some receivers just do not report the number. */
    fun uses(atLeast: Int) = used >= atLeast || used == 0 && accuracy != null
}

/** 10 km/h: nobody walks that fast, so it is a car, bus, train or bike. */
internal const val RIDE_SPEED = 10 / 3.6f
/** Slower than 2.5 km/h is standing, strolling or the jitter of a fix. */
private const val WALK_SPEED = 2.5f / 3.6f
/** Only a runner is faster than [RIDE_SPEED] on foot, up to 20 km/h and with this many steps a minute. */
private const val RUN_SPEED = 20 / 3.6f
private const val RUN_CADENCE = 120
/** Fewer steps are a phone being moved about, not somebody going somewhere. */
internal const val REAL_STEPS = 20L

/** Whether [speed] in m/s is a ride. [steps] were made in the [gap] before, null if the phone cannot tell. */
internal fun isRide(speed: Float?, steps: Long?, gap: Long): Boolean {
    if (speed == null || speed <= RIDE_SPEED) return false
    val running = steps != null && gap > 0 && steps * MINUTE_MS / gap >= RUN_CADENCE
    return !(running && speed <= RUN_SPEED)
}

/**
 * Speed in m/s over the whole way between two samples, in a straight line and less what the fixes may be wrong by. It shows
 * the bus that happens to stand at a stop during the look.
 */
internal fun travelSpeed(metres: Float, accuracies: Float, gap: Long): Float? =
    if (gap < MINUTE_MS) null else maxOf(0f, metres - accuracies) / (gap / 1000f)

/**
 * Indoors, outdoors, walking or riding. [before]: the last place. [steps] since then, null if the phone cannot tell.
 * [rode]: the way since then was too fast for feet. [gap]: time since then.
 */
internal fun placeOf(view: SkyView, before: Place?, steps: Long?, rode: Boolean, gap: Long): Place {
    if (isRide(view.speed, steps, gap)) return Place.RIDING
    // A red light is not the end of a ride: that takes steps. Without a step counter, a stretch without speed has to do.
    if ((before == Place.RIDING || rode) && (if (steps == null) rode else steps < REAL_STEPS)) return Place.RIDING
    val moving = (view.speed ?: 0f) >= WALK_SPEED
    // Nobody leaves a building without a step: a strong signal is then only a window.
    if (before == Place.INDOORS && steps == 0L && !moving) return Place.INDOORS
    // Steps and walking speed together prove the walk, so a phone deep in a bag may hear the sky less well.
    if (moving && steps != null && steps >= REAL_STEPS && view.signal >= 25f && view.uses(4) && (view.accuracy ?: 99f) <= 30f) return Place.WALKING
    return when {
        !openSky(view, before?.outdoors == true) -> Place.INDOORS
        moving && steps != 0L -> Place.WALKING
        else -> Place.OUTDOORS
    }
}

/**
 * Open sky gives 35 to 45 dB-Hz, a pocket takes about 5, a window lets through 25 to 30, and deep inside there is next to
 * nothing. Once outdoors a little less is enough, so that trees and tall houses do not flip it back and forth.
 */
internal fun openSky(view: SkyView, wasOutdoors: Boolean): Boolean {
    val accuracy = view.accuracy ?: return view.signal >= 35f
    return if (wasOutdoors) view.signal >= 27f && view.uses(4) && accuracy <= 30f
    else view.signal >= 30f && view.uses(5) && accuracy <= 20f
}

/** The middle value, which a single wild fix cannot move; null with fewer than 3. */
internal fun median(speeds: List<Float>): Float? = if (speeds.size < 3) null else speeds.sorted()[speeds.size / 2]

/** The average of the four strongest signals. */
internal fun signalOf(cn0: List<Float>): Float = if (cn0.size < 4) 0f else cn0.sortedDescending().take(4).average().toFloat()

/** With the screen off and no steps for this many samples (an hour) the phone lies still, e.g. by a window at night. */
internal const val STILL_SAMPLES = 12

/** What to do for a sample without turning on the receiver, or null to turn it on. */
internal enum class Skip { UNCHANGED, LYING_STILL }

/** [steps] since the last sample, null if the phone cannot tell. [still]: samples in a row without steps or screen, this one included. */
internal fun skipSample(before: Place?, screenOn: Boolean, steps: Long?, still: Int): Skip? = when {
    before == null || screenOn -> null
    // Still inside, or still in the same seat. Without a step counter, look at least every third time.
    !before.outdoors -> if (steps == 0L || steps == null && still % 3 != 0) Skip.UNCHANGED else null
    steps == 0L && still >= STILL_SAMPLES -> Skip.LYING_STILL
    else -> null
}

/** The most one pair of samples can add: when the phone slept longer, nobody knows what happened in between. */
internal const val MAX_CREDIT_MS = 10 * MINUTE_MS

/**
 * The outdoor time between two samples [gap] apart, the second at [now]: all of it, half if only one was
 * outdoors, and nothing if the way between them was a ride.
 */
internal fun outdoorSpan(before: Boolean?, after: Boolean?, rode: Boolean, gap: Long, now: Long): Span? {
    if (before == null || after == null || rode || gap <= 0) return null
    val credit = minOf(gap, MAX_CREDIT_MS)
    return when {
        before && after -> Span(now - credit, now)
        after -> Span(now - credit / 2, now)
        before -> Span(now - gap, now - gap + credit / 2)
        else -> null
    }
}
