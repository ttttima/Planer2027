package com.tima.planer2027.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** All planner data, in one SQLite file. Flows re-emit after every write. */
class Repository(context: Context, private val settings: SettingsStore) {
    private val installed = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrDefault(0L)
        .let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay() }
    private val helper = Db(context.applicationContext)
    private val db: SQLiteDatabase get() = helper.writableDatabase
    private val version = MutableStateFlow(0L)

    /** Changes after every write. */
    val changes: StateFlow<Long> = version.asStateFlow()

    private fun <T> observe(query: (Settings) -> T): Flow<T> =
        combine(version, settings.settings) { _, s -> s }.conflate().map { query(it) }.distinctUntilChanged().flowOn(Dispatchers.IO)

    private suspend fun <T> write(block: SQLiteDatabase.() -> T): T = withContext(Dispatchers.IO) {
        val d = db
        d.beginTransaction()
        val r = try { d.block().also { d.setTransactionSuccessful() } } finally { d.endTransaction() }
        synchronized(version) { version.value++ }
        r
    }

    // ---- days ----
    fun day(date: LocalDate): Flow<DayData> = observe { loadDays(date, date).getValue(date) }
    fun score(date: LocalDate): Flow<DayScore> = observe { s -> Scoring.score(loadDays(date, date).getValue(date), s.goals, s.weights) }
    /** Every day from [from] to [to], both included, in order. */
    fun days(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, DayData>> = observe { loadDays(from, to) }
    /** Only days that have a score. */
    fun scores(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, Int>> = observe { s -> loadScores(from, to, s) }

    suspend fun dayNow(date: LocalDate): DayData = withContext(Dispatchers.IO) { loadDays(date, date).getValue(date) }
    suspend fun scoreNow(date: LocalDate): DayScore = settings.settings.value.let { Scoring.score(dayNow(date), it.goals, it.weights) }

    private fun loadScores(from: LocalDate, to: LocalDate, s: Settings) =
        loadDays(from, to).mapNotNull { (d, v) -> Scoring.score(v, s.goals, s.weights).total?.let { d to it } }.toMap()

    private fun loadDays(from: LocalDate, to: LocalDate): Map<LocalDate, DayData> {
        val a = arrayOf(from.toEpochDay().toString(), to.toEpochDay().toString())
        val metrics = HashMap<Long, HashMap<Metric, MetricValue>>()
        db.rawQuery("SELECT day, key, auto, manual FROM metric WHERE day BETWEEN ? AND ?", a).rows {
            val m = METRICS[it.getString(1)] ?: return@rows
            metrics.getOrPut(it.getLong(0)) { HashMap() }[m] = MetricValue(it.intOrNull(2), it.intOrNull(3))
        }
        val tasks = db.rawQuery("SELECT id, day, title, done, priority FROM task WHERE day BETWEEN ? AND ? ORDER BY done, priority DESC, id", a)
            .list(::task).groupBy { it.day.toEpochDay() }
        // A habit counts only on days since it was created and until it was archived.
        val habits = db.rawQuery("SELECT id, name, icon, days_mask, created, archived FROM habit ORDER BY position, id", null)
            .list { Triple(habit(it), it.getLong(4), if (it.isNull(5)) Long.MAX_VALUE else it.getLong(5)) }
        val checks = db.rawQuery("SELECT habit_id, day FROM habit_check WHERE day BETWEEN ? AND ?", a)
            .list { it.getLong(0) to it.getLong(1) }.toHashSet()
        val texts = db.rawQuery("SELECT day, learned, note FROM journal WHERE day BETWEEN ? AND ?", a)
            .list { it.getLong(0) to (it.getString(1) to it.getString(2)) }.toMap()
        val apps = db.rawQuery("SELECT day, pkg, label, minutes FROM app_usage WHERE day BETWEEN ? AND ? ORDER BY minutes DESC", a)
            .list { it.getLong(0) to AppUsage(it.getString(1), it.getString(2), it.getInt(3)) }.groupBy({ it.first }, { it.second })
        // An imported backup can hold days from before this install, so a day with own entries counts as used too.
        val firstDay = minOf(installed, habits.minOfOrNull { it.second } ?: Long.MAX_VALUE)
        return (from.toEpochDay()..to.toEpochDay()).associate { e ->
            val date = LocalDate.ofEpochDay(e)
            date to DayData(
                date, metrics[e].orEmpty(), tasks[e].orEmpty(),
                habits.filter { (h, created, archived) -> e in created..<archived && h.isDue(date) }
                    .map { HabitStatus(it.first, (it.first.id to e) in checks) },
                texts[e]?.first.orEmpty(), texts[e]?.second.orEmpty(), apps[e].orEmpty(),
                usedApp = e >= firstDay || e in texts || metrics[e]?.values?.any { it.manual != null } == true,
            )
        }
    }

    // ---- metrics ----
    /** For trackers. Never touches what the user typed. */
    suspend fun setAuto(date: LocalDate, values: Map<Metric, Int>) {
        val now = dayNow(date)
        val changed = values.filter { (m, v) -> now.metrics[m]?.auto != v }
        if (changed.isNotEmpty()) write { changed.forEach { (m, v) -> upsertMetric(date, m, "auto", v) } }
    }
    /** For the user. null goes back to the tracked value. */
    suspend fun setManual(date: LocalDate, metric: Metric, value: Int?) = write { upsertMetric(date, metric, "manual", value) }
    /** Adds to what is shown now (never below 0), e.g. one cup of water. */
    suspend fun addManual(date: LocalDate, metric: Metric, delta: Int) = write {
        val now = rawQuery("SELECT COALESCE(manual, auto, 0) FROM metric WHERE day=? AND key=?", arrayOf(date.toEpochDay().toString(), metric.key))
            .list { it.getInt(0) }.firstOrNull() ?: 0
        upsertMetric(date, metric, "manual", (now + delta).coerceAtLeast(0))
    }
    /** Atomic, for trackers that count up. */
    suspend fun addAuto(date: LocalDate, metric: Metric, delta: Int) = write {
        execSQL("INSERT OR IGNORE INTO metric(day, key) VALUES(?,?)", arrayOf<Any>(date.toEpochDay(), metric.key))
        execSQL("UPDATE metric SET auto = COALESCE(auto, 0) + ? WHERE day=? AND key=?", arrayOf<Any>(delta, date.toEpochDay(), metric.key))
    }
    private fun SQLiteDatabase.upsertMetric(date: LocalDate, m: Metric, column: String, v: Int?) {
        execSQL("INSERT OR IGNORE INTO metric(day, key) VALUES(?,?)", arrayOf<Any>(date.toEpochDay(), m.key))
        execSQL("UPDATE metric SET $column = ? WHERE day=? AND key=?", arrayOf<Any?>(v, date.toEpochDay(), m.key))
    }
    suspend fun setApps(date: LocalDate, apps: List<AppUsage>) {
        if (dayNow(date).apps.toSet() == apps.toSet()) return
        write {
            delete("app_usage", "day=?", arrayOf(date.toEpochDay().toString()))
            apps.forEach { insert("app_usage", null, values("day" to date.toEpochDay(), "pkg" to it.packageName, "label" to it.label, "minutes" to it.minutes)) }
        }
    }

    // ---- journal ----
    suspend fun setLearned(date: LocalDate, text: String) = setText(date, "learned", text)
    suspend fun setNote(date: LocalDate, text: String) = setText(date, "note", text)
    private suspend fun setText(date: LocalDate, column: String, text: String) = write {
        execSQL("INSERT OR IGNORE INTO journal(day) VALUES(?)", arrayOf<Any>(date.toEpochDay()))
        execSQL("UPDATE journal SET $column = ? WHERE day=?", arrayOf<Any>(text, date.toEpochDay()))
    }
    /** Days with something written, newest first, filtered by [query]. */
    fun journal(query: String = ""): Flow<List<JournalEntry>> = observe { s ->
        val rows = db.rawQuery("SELECT day, learned, note FROM journal WHERE learned != '' OR note != '' ORDER BY day DESC", null)
            .list { Triple(LocalDate.ofEpochDay(it.getLong(0)), it.getString(1), it.getString(2)) }
            .filter { query.isBlank() || it.second.contains(query.trim(), true) || it.third.contains(query.trim(), true) }
        val scores = if (rows.isEmpty()) emptyMap() else loadScores(rows.last().first, rows.first().first, s)
        rows.map { (d, l, n) -> JournalEntry(d, l, n, scores[d]) }
    }

    // ---- tasks ----
    suspend fun addTask(date: LocalDate, title: String, priority: Int = 0): Long =
        write { insert("task", null, values("day" to date.toEpochDay(), "title" to title.trim(), "priority" to priority)) }
    suspend fun updateTask(task: Task) = write {
        update("task", values("day" to task.day.toEpochDay(), "title" to task.title.trim(), "done" to (if (task.done) 1 else 0), "priority" to task.priority), "id=?", arrayOf("${task.id}"))
    }
    suspend fun deleteTask(id: Long) = write { delete("task", "id=?", arrayOf("$id")) }

    // ---- habits ----
    /** Active habits. */
    fun habits(): Flow<List<Habit>> = observe {
        db.rawQuery("SELECT id, name, icon, days_mask FROM habit WHERE archived IS NULL ORDER BY position, id", null).list(::habit)
    }
    suspend fun addHabit(name: String, icon: String, daysMask: Int = 127, from: LocalDate = LocalDate.now()): Long =
        write { insert("habit", null, values("name" to name.trim(), "icon" to icon, "days_mask" to daysMask, "created" to from.toEpochDay())) }
    suspend fun updateHabit(h: Habit) = write { update("habit", values("name" to h.name.trim(), "icon" to h.icon, "days_mask" to h.daysMask), "id=?", arrayOf("${h.id}")) }
    /** Hides it from today on; past days keep it. */
    suspend fun archiveHabit(id: Long, from: LocalDate = LocalDate.now()) = write { update("habit", values("archived" to from.toEpochDay()), "id=?", arrayOf("$id")) }
    suspend fun setHabitDone(id: Long, date: LocalDate, done: Boolean) = write {
        if (done) execSQL("INSERT OR IGNORE INTO habit_check(habit_id, day) VALUES(?,?)", arrayOf<Any>(id, date.toEpochDay()))
        else delete("habit_check", "habit_id=? AND day=?", arrayOf("$id", "${date.toEpochDay()}"))
    }

    // ---- goals and month pages ----
    /** [month] 1-12, or 0 for the year. */
    fun goals(month: Int): Flow<List<Goal>> = observe {
        db.rawQuery("SELECT id, month, title, progress FROM goal WHERE month=? ORDER BY id", arrayOf("$month"))
            .list { Goal(it.getLong(0), it.getInt(1), it.getString(2), it.getInt(3)) }
    }
    suspend fun addGoal(month: Int, title: String): Long = write { insert("goal", null, values("month" to month, "title" to title.trim())) }
    suspend fun updateGoal(g: Goal) = write { update("goal", values("month" to g.month, "title" to g.title.trim(), "progress" to g.progress.coerceIn(0, 100)), "id=?", arrayOf("${g.id}")) }
    suspend fun deleteGoal(id: Long) = write { delete("goal", "id=?", arrayOf("$id")) }
    fun monthPage(month: Int): Flow<MonthPage> = observe {
        db.rawQuery("SELECT intention, reflection FROM month_page WHERE month=?", arrayOf("$month"))
            .list { MonthPage(month, it.getString(0), it.getString(1)) }.firstOrNull() ?: MonthPage(month)
    }
    suspend fun setMonthPage(p: MonthPage) = write { replace("month_page", null, values("month" to p.month, "intention" to p.intention, "reflection" to p.reflection)) }

    // ---- backup ----
    /** Every table as rows of column to value (Long, String or null). */
    suspend fun exportTables(): Map<String, List<Map<String, Any?>>> = withContext(Dispatchers.IO) {
        TABLES.associateWith { t ->
            db.rawQuery("SELECT * FROM $t", null).list { c ->
                (0 until c.columnCount).associate { i ->
                    c.getColumnName(i) to when (c.getType(i)) {
                        Cursor.FIELD_TYPE_NULL -> null
                        Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                        else -> c.getString(i)
                    }
                }
            }
        }
    }
    /** Replaces everything, or changes nothing if a row does not fit. Unknown tables and columns are ignored. */
    suspend fun importTables(data: Map<String, List<Map<String, Any?>>>) = write {
        TABLES.forEach { t ->
            val columns = rawQuery("SELECT * FROM $t LIMIT 0", null).use { it.columnNames.toSet() }
            delete(t, null, null)
            data[t].orEmpty().forEach { row ->
                insertOrThrow(t, null, values(*row.filterKeys { it in columns }.map { it.key to it.value }.toTypedArray()))
            }
        }
    }

    private fun task(c: Cursor) = Task(c.getLong(0), LocalDate.ofEpochDay(c.getLong(1)), c.getString(2), c.getInt(3) != 0, c.getInt(4))
    private fun habit(c: Cursor) = Habit(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3))

    private class Db(context: Context) : SQLiteOpenHelper(context, "planner.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE metric(day INTEGER NOT NULL, key TEXT NOT NULL, auto INTEGER, manual INTEGER, PRIMARY KEY(day, key))")
            db.execSQL("CREATE TABLE app_usage(day INTEGER NOT NULL, pkg TEXT NOT NULL, label TEXT NOT NULL, minutes INTEGER NOT NULL, PRIMARY KEY(day, pkg))")
            db.execSQL("CREATE TABLE journal(day INTEGER PRIMARY KEY, learned TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '')")
            db.execSQL("CREATE TABLE task(id INTEGER PRIMARY KEY AUTOINCREMENT, day INTEGER NOT NULL, title TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, priority INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE INDEX task_day ON task(day)")
            db.execSQL("CREATE TABLE habit(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, icon TEXT NOT NULL, days_mask INTEGER NOT NULL DEFAULT 127, created INTEGER NOT NULL, archived INTEGER, position INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE TABLE habit_check(habit_id INTEGER NOT NULL, day INTEGER NOT NULL, PRIMARY KEY(habit_id, day))")
            db.execSQL("CREATE TABLE goal(id INTEGER PRIMARY KEY AUTOINCREMENT, month INTEGER NOT NULL, title TEXT NOT NULL, progress INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE TABLE month_page(month INTEGER PRIMARY KEY, intention TEXT NOT NULL DEFAULT '', reflection TEXT NOT NULL DEFAULT '')")
        }
        // Updates keep the user's data: add a migration here for every new version.
        override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit
    }

    private companion object {
        val METRICS = Metric.entries.associateBy { it.key }
        val TABLES = listOf("metric", "app_usage", "journal", "task", "habit", "habit_check", "goal", "month_page")
    }
}

private fun values(vararg pairs: Pair<String, Any?>) = ContentValues().apply {
    pairs.forEach { (k, v) ->
        when (v) {
            null -> putNull(k)
            is String -> put(k, v)
            is Number -> put(k, v.toLong())
            else -> error("Unsupported value for $k")
        }
    }
}
private inline fun Cursor.rows(block: (Cursor) -> Unit) = use { while (it.moveToNext()) block(it) }
private inline fun <T> Cursor.list(map: (Cursor) -> T): List<T> = use { c -> buildList { while (c.moveToNext()) add(map(c)) } }
private fun Cursor.intOrNull(i: Int) = if (isNull(i)) null else getInt(i)
