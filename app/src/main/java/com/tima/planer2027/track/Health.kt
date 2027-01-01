package com.tima.planer2027.track

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.tima.planer2027.data.Metric
import com.tima.planer2027.data.YEAR_END
import com.tima.planer2027.data.YEAR_START
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.reflect.KClass

/** [span] without [awake] is time asleep; the night counts for the day it ends on. */
internal data class SleepSession(val span: Span, val awake: List<Span>)

/** Minutes asleep per day. Sessions of a watch and a phone for the same night count once. */
internal fun sleepPerDay(sessions: List<SleepSession>, zone: ZoneId): Map<LocalDate, Int> =
    sessions.groupBy { dayOf(it.span.end, zone) }.mapValues { (_, all) ->
        (all.flatMap { subtract(listOf(it.span), it.awake.merged()) }.merged().sumOf { it.length } / MINUTE_MS).toInt()
    }.filterValues { it > 0 }

internal object Health {
    private class Source<T : Any>(val metric: Metric, val record: KClass<out Record>, val total: AggregateMetric<T>, val number: (T) -> Double)

    private val SOURCES = listOf(
        Source(Metric.STEPS, StepsRecord::class, StepsRecord.COUNT_TOTAL) { it.toDouble() },
        Source(Metric.WORKOUT_MIN, ExerciseSessionRecord::class, ExerciseSessionRecord.EXERCISE_DURATION_TOTAL) { it.toMinutes().toDouble() },
        Source(Metric.DISTANCE_M, DistanceRecord::class, DistanceRecord.DISTANCE_TOTAL) { it.inMeters },
        Source(Metric.CALORIES, TotalCaloriesBurnedRecord::class, TotalCaloriesBurnedRecord.ENERGY_TOTAL) { it.inKilocalories },
        Source(Metric.WATER_ML, HydrationRecord::class, HydrationRecord.VOLUME_TOTAL) { it.inMilliliters },
    )
    private val SLEEP = HealthPermission.getReadPermission(SleepSessionRecord::class)
    private val READ = SOURCES.map { HealthPermission.getReadPermission(it.record) }.toSet() + SLEEP
    val PERMISSIONS: Set<String> = READ + HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
    private const val GRANTED = "health_granted"

    fun status(context: Context): Int = HealthConnectClient.getSdkStatus(context)
    private fun available(context: Context) = status(context) == HealthConnectClient.SDK_AVAILABLE

    /** As of the last [refresh]. Any one kind of data is enough: what is missing is skipped. */
    fun granted(context: Context) = available(context) && trackPrefs(context).getBoolean(GRANTED, false)

    /** Asks Health Connect what it allows now. */
    suspend fun refresh(context: Context): Set<String> {
        val granted = if (available(context)) HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions() else emptySet()
        trackPrefs(context).edit { putBoolean(GRANTED, granted.any { it in READ }) }
        return granted
    }

    /** Totals of the last 7 days; days and kinds without records are left out. */
    suspend fun collect(context: Context, zone: ZoneId): Map<LocalDate, Map<Metric, Int>> {
        val granted = refresh(context)
        if (granted.none { it in READ }) return emptyMap()
        if (!Trackers.visible() && HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND !in granted) return emptyMap()
        val client = HealthConnectClient.getOrCreate(context)
        val now = LocalDateTime.now(zone)
        val first = maxOf(now.toLocalDate().minusDays(6), YEAR_START)
        val end = minOf(now, YEAR_END.plusDays(1).atStartOfDay())
        if (first.atStartOfDay() >= end) return emptyMap()
        val out = HashMap<LocalDate, HashMap<Metric, Int>>()
        for (source in SOURCES) if (HealthPermission.getReadPermission(source.record) in granted) attempt(source.metric.key) {
            read(client, source, first.atStartOfDay(), end).forEach { (day, v) -> out.getOrPut(day) { HashMap() }[source.metric] = v }
        }
        if (SLEEP in granted) attempt("sleep") {
            sleepPerDay(sessions(client, first.minusDays(1).atTime(12, 0).atZone(zone).toInstant(), end.atZone(zone).toInstant()), zone)
                .forEach { (day, v) -> if (day in first..YEAR_END) out.getOrPut(day) { HashMap() }[Metric.SLEEP_MIN] = v }
        }
        return out
    }

    private suspend fun <T : Any> read(client: HealthConnectClient, source: Source<T>, from: LocalDateTime, to: LocalDateTime): Map<LocalDate, Int> =
        client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(source.total), TimeRangeFilter.between(from, to), Period.ofDays(1)))
            // Without any record Health Connect still makes up calories from an average body.
            .filter { it.result.dataOrigins.isNotEmpty() }
            .mapNotNull { day -> day.result[source.total]?.let { day.startTime.toLocalDate() to source.number(it).roundToInt() } }.toMap()

    private suspend fun sessions(client: HealthConnectClient, from: Instant, to: Instant): List<SleepSession> = buildList {
        var page: String? = null
        do {
            val answer = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(from, to), pageToken = page))
            answer.records.mapTo(this) { r ->
                SleepSession(
                    Span(r.startTime.toEpochMilli(), r.endTime.toEpochMilli()),
                    r.stages.filter { it.stage in AWAKE }.map { Span(it.startTime.toEpochMilli(), it.endTime.toEpochMilli()) },
                )
            }
            page = answer.pageToken
        } while (!page.isNullOrEmpty())
    }
    private val AWAKE = setOf(SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED)
}

/** One source failing must not stop the others. */
internal inline fun attempt(what: String, block: () -> Unit) {
    try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w("Trackers", "$what: $e") }
}
