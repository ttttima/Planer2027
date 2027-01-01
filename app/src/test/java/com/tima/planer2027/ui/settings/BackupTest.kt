package com.tima.planer2027.ui.settings

import com.tima.planer2027.data.Goals
import com.tima.planer2027.data.ScorePart
import com.tima.planer2027.data.Settings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class BackupTest {
    private val day = LocalDate.of(2027, 3, 1).toEpochDay()
    private val tables: Tables = mapOf(
        "metric" to listOf(
            mapOf("day" to day, "key" to "steps", "auto" to 8123L, "manual" to null),
            mapOf("day" to day, "key" to "water_ml", "auto" to null, "manual" to 750L),
        ),
        "app_usage" to listOf(mapOf("day" to day, "pkg" to "a.b", "label" to "App", "minutes" to 12L)),
        "journal" to listOf(mapOf("day" to day + 1, "learned" to "Zażółć \"gęślą\"\n\u2028 123", "note" to "")),
        "task" to listOf(mapOf("id" to 7L, "day" to day, "title" to "42", "done" to 1L, "priority" to 2L)),
        "habit" to listOf(mapOf("id" to 3L, "name" to "Read", "icon" to "BOOK", "days_mask" to 31L, "created" to day, "archived" to null, "position" to 0L)),
        "habit_check" to listOf(mapOf("habit_id" to 3L, "day" to day)),
        "goal" to listOf(mapOf("id" to 1L, "month" to 0L, "title" to "Win", "progress" to 40L)),
        "month_page" to listOf(mapOf("month" to 12L, "intention" to "a", "reflection" to "")),
    )
    private val settings = Settings(
        true, Goals(1, 2, 3, 4, 5, 6), ScorePart.entries.associateWith { it.ordinal }, 22, 35, false, true, true, 330,
    )
    private val created = Instant.parse("2027-03-02T10:00:00Z")
    private val good = Backup.encode(tables, settings, created)

    private fun rejected(text: String): String = assertThrows(BackupException::class.java) { Backup.decode(text) }.message!!
    private fun changed(edit: JSONObject.() -> Unit) = JSONObject(good).apply(edit).toString()
    private fun JSONObject.row(table: String) = getJSONObject("tables").getJSONArray(table).getJSONObject(0)

    @Test fun roundTripKeepsEverything() {
        val file = Backup.decode(good)
        assertEquals(tables, file.tables)
        assertEquals(settings, file.settings)
        assertEquals(created, file.created)
        assertEquals(2, file.days)
    }

    @Test fun emptyPlannerRoundTrips() {
        val empty = tables.mapValues { emptyList<Map<String, Any?>>() }
        assertEquals(empty, Backup.decode(Backup.encode(empty, Settings(), created)).tables)
    }

    @Test fun rejectsWhatIsNotABackup() {
        listOf("", "hello", "[]", "{}", "{\"app\":\"other\",\"format\":1}", good.dropLast(40), "[".repeat(200_000)).forEach(::rejected)
        assertTrue("newer version" in rejected(changed { put("format", 2) }))
    }

    @Test fun rejectsMissingAndBrokenData() {
        assertTrue("\"goal\" is missing" in rejected(changed { getJSONObject("tables").remove("goal") }))
        rejected(changed { remove("settings") })
        rejected(changed { row("task").remove("title") })
        rejected(changed { row("task").put("title", 42) })
        rejected(changed { row("task").put("day", "$day") })
        rejected(changed { row("task").put("day", 1.5) })
        rejected(changed { row("journal").put("day", 999_999_999L) })
        rejected(changed { row("metric").put("auto", 3_000_000_000L) })
        rejected(changed { row("metric").put("auto", "many") })
        rejected(changed { row("habit").put("days_mask", 128) })
        rejected(changed { row("journal").put("note", "x".repeat(700_000)) })
        assertTrue("twice" in rejected(changed { getJSONObject("tables").getJSONArray("goal").let { it.put(it.getJSONObject(0)) } }))
    }

    @Test fun rejectsBrokenSettingsButFillsInMissingOnes() {
        rejected(changed { getJSONObject("settings").put("results_hour", 24) })
        rejected(changed { getJSONObject("settings").put("results_enabled", "yes") })
        rejected(changed { getJSONObject("settings").getJSONObject("weights").put("water", -1) })
        assertEquals(250, Backup.decode(changed { getJSONObject("settings").remove("cup_ml") }).settings.cupMl)
    }
}
