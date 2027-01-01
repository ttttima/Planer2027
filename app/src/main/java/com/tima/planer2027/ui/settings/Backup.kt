package com.tima.planer2027.ui.settings

import com.tima.planer2027.data.Goals
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Settings
import com.tima.planer2027.data.lookOf
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

typealias Tables = Map<String, List<Map<String, Any?>>>

/** A backup file that passed every check. [created] is null if the file does not say. */
data class BackupFile(val tables: Tables, val settings: Settings, val created: Instant?) {
    private fun rows(table: String) = tables[table].orEmpty()
    val days get() = listOf("metric", "journal", "task", "app_usage", "habit_check").flatMap { rows(it).map { r -> r["day"] } }.distinct().size
    val quests get() = rows("task").size
    val habits get() = rows("habit").size
    val goals get() = rows("goal").size
}

/** [message] is shown to the user. */
class BackupException(message: String) : Exception(message)

/** The JSON backup: pure, so it can be tested without a phone. */
object Backup {
    private const val APP = "planer2027"
    /** Raise it when an older app could not read the file any more. */
    private const val FORMAT = 1

    private class Column(val name: String, val range: LongRange? = null, val nullable: Boolean = false)
    private class Table(val name: String, val key: List<String>, vararg val columns: Column)

    private fun text(name: String) = Column(name)
    private fun number(name: String, range: LongRange = Int.MIN_VALUE.toLong()..Int.MAX_VALUE, nullable: Boolean = false) = Column(name, range, nullable)
    // The journal scores every day between its first and last entry: one absurd date would freeze the app.
    private val DAYS = LocalDate.of(2000, 1, 1).toEpochDay()..LocalDate.of(2099, 12, 31).toEpochDay()
    private val ID = 1L..(1L shl 40)
    /** SQLite on Android cannot read a row above about 2 MB back. */
    private const val MAX_ROW_TEXT = 600_000

    private val TABLES = listOf(
        Table("metric", listOf("day", "key"), number("day", DAYS), text("key"), number("auto", nullable = true), number("manual", nullable = true)),
        Table("app_usage", listOf("day", "pkg"), number("day", DAYS), text("pkg"), text("label"), number("minutes")),
        Table("journal", listOf("day"), number("day", DAYS), text("learned"), text("note")),
        Table("task", listOf("id"), number("id", ID), number("day", DAYS), text("title"), number("done", 0L..1), number("priority")),
        Table(
            "habit", listOf("id"), number("id", ID), text("name"), text("icon"), number("days_mask", 0L..127),
            number("created", DAYS), number("archived", DAYS, nullable = true), number("position"),
        ),
        Table("habit_check", listOf("habit_id", "day"), number("habit_id", ID), number("day", DAYS)),
        Table("goal", listOf("id"), number("id", ID), number("month", 0L..12), text("title"), number("progress", 0L..100)),
        Table("month_page", listOf("month"), number("month", 1L..12), text("intention"), text("reflection")),
    )

    fun encode(tables: Tables, s: Settings, created: Instant): String = JSONObject()
        .put("app", APP).put("format", FORMAT).put("created", created.toString())
        .put(
            "settings", JSONObject()
                .put("goal_screen", s.goals.screenMin).put("goal_outdoor", s.goals.outdoorMin).put("goal_water", s.goals.waterMl)
                .put("goal_workout", s.goals.workoutMin).put("goal_steps", s.goals.steps).put("goal_sleep", s.goals.sleepMin)
                .put("weights", JSONObject().also { o -> s.weights.forEach { (p, w) -> o.put(p.key, w) } })
                .put("results_hour", s.resultsHour).put("results_minute", s.resultsMinute).put("results_enabled", s.resultsEnabled)
                .put("track_outdoors", s.trackOutdoors).put("health_connect", s.useHealthConnect).put("cup_ml", s.cupMl).put("look", s.look.name),
        )
        .put(
            "tables", JSONObject().also { o ->
                tables.forEach { (name, rows) ->
                    o.put(name, JSONArray().also { a ->
                        rows.forEach { row -> a.put(JSONObject().also { r -> row.forEach { (c, v) -> r.put(c, v ?: JSONObject.NULL) } }) }
                    })
                }
            },
        ).toString()

    /** Throws [BackupException] unless the whole file is sound: nothing is replaced before this returned. */
    fun decode(text: String): BackupFile = try {
        // Some editors put a byte order mark in front.
        val root = JSONObject(text.removePrefix("\uFEFF"))
        if (root.opt("app") != APP) fail("This is not a Planer 2027 backup.")
        val format = (root.opt("format") as? Int) ?: fail("This backup does not say which format it has.")
        if (format > FORMAT) fail("This backup comes from a newer version of the app. Update the app first.")
        if (format < 1) fail("Unknown backup format $format.")
        val tables = root.opt("tables") as? JSONObject ?: fail("The backup has no planner data in it.")
        BackupFile(
            tables = TABLES.associate { it.name to rows(it, tables) },
            settings = settings(root.opt("settings") as? JSONObject ?: fail("The backup has no settings in it.")),
            created = runCatching { Instant.parse(root.optString("created")) }.getOrNull(),
        )
    } catch (e: BackupException) {
        throw e
    } catch (_: Exception) {
        fail("The file is damaged or is not a backup.")
    } catch (_: StackOverflowError) {
        fail("The file is damaged or is not a backup.")
    }

    private fun rows(t: Table, tables: JSONObject): List<Map<String, Any?>> {
        // Importing replaces every table, so a missing one would silently erase it.
        val array = tables.opt(t.name) as? JSONArray ?: fail("The backup is incomplete: \"${t.name}\" is missing.")
        val seen = HashSet<List<Any?>>()
        return List(array.length()) { i ->
            val where = "\"${t.name}\", entry ${i + 1}"
            val o = array.opt(i) as? JSONObject ?: fail("The backup is damaged: $where.")
            val row = t.columns.associate { c ->
                c.name to when (val v = o.opt(c.name)) {
                    null, JSONObject.NULL -> if (c.nullable) null else fail("The backup is damaged: $where has no ${c.name}.")
                    is Int, is Long -> (v as Number).toLong().takeIf { c.range != null && it in c.range }
                    is String -> v.takeIf { c.range == null }
                    else -> null
                }.also { if (it == null && !(c.nullable && o.isNull(c.name))) fail("The backup is damaged: $where has a wrong ${c.name}.") }
            }
            if (row.values.sumOf { (it as? String)?.length ?: 0 } > MAX_ROW_TEXT) fail("The backup has a text that is too long: $where.")
            if (!seen.add(t.key.map(row::get))) fail("The backup is damaged: $where is there twice.")
            row
        }
    }

    private fun settings(o: JSONObject): Settings {
        val d = Settings()
        fun int(from: JSONObject, key: String, default: Int, range: IntRange): Int =
            if (!from.has(key)) default else (from.opt(key) as? Int)?.takeIf { it in range } ?: fail("The backup is damaged: wrong setting $key.")
        fun flag(key: String, default: Boolean): Boolean =
            if (!o.has(key)) default else o.opt(key) as? Boolean ?: fail("The backup is damaged: wrong setting $key.")
        val goal = 1..100_000
        val weights = if (o.has("weights")) o.opt("weights") as? JSONObject ?: fail("The backup is damaged: wrong setting weights.") else JSONObject()
        return Settings(
            onboarded = true,
            goals = Goals(
                int(o, "goal_screen", d.goals.screenMin, goal), int(o, "goal_outdoor", d.goals.outdoorMin, goal),
                int(o, "goal_water", d.goals.waterMl, goal), int(o, "goal_workout", d.goals.workoutMin, goal),
                int(o, "goal_steps", d.goals.steps, goal), int(o, "goal_sleep", d.goals.sleepMin, goal),
            ),
            weights = ScorePart.entries.associateWith { int(weights, it.key, it.defaultWeight, 0..1000) },
            resultsHour = int(o, "results_hour", d.resultsHour, 0..23),
            resultsMinute = int(o, "results_minute", d.resultsMinute, 0..59),
            resultsEnabled = flag("results_enabled", d.resultsEnabled),
            trackOutdoors = flag("track_outdoors", d.trackOutdoors),
            useHealthConnect = flag("health_connect", d.useHealthConnect),
            cupMl = int(o, "cup_ml", d.cupMl, 1..10_000),
            look = lookOf(o.opt("look") as? String),
        )
    }

    private fun fail(message: String): Nothing = throw BackupException(message)
}
