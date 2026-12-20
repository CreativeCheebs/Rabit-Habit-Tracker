package app.habitlab.ui

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.habitlab.db.HabitDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShareHabitsTest {
    @Test
    fun shareTextUsesRunDayAndSelectedSections() {
        val snapshot =
            ShareSnapshot(
                12,
                "2026-11-10",
                listOf(ShareHabit("Morning light", "done"), ShareHabit("Plan the day", "partial"), ShareHabit("Focused work block", null)),
                33,
                42,
                24,
                21,
            )
        assertEquals(
            "# Day 12, 10 November\n\n- ✓ Morning light\n- ◐ Plan the day\n- ✕ Focused work block\n\nDay: 33%\nRun so far: 42%\nFull challenge (21 days): 24%",
            formatShareText(snapshot, true, true, true, true),
        )
        assertEquals(
            "# Day 12, 10 November\n\n- Morning light\n- Plan the day\n- Focused work block",
            formatShareText(snapshot, false, false, false, false),
        )
        assertTrue(formatShareText(snapshot, false, false, false, true).endsWith("\n\nFull challenge (21 days): 24%"))
        assertFalse(formatShareText(snapshot, false, false, false, true).contains("Run so far:"))
        assertTrue(formatShareText(snapshot, false, false, true, false).endsWith("Run so far: 42%"))
        assertFalse(formatShareText(snapshot, false, false, true, false).contains("Full challenge"))
    }

    @Test
    fun shareabilityDefaultsOffAndPercentOnlyCountsEligibleSharedHabits() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val database = HabitDatabase(driver)
        database.schemaQueries.insertRun("run", "Run", "2026-11-09", 7)
        database.schemaQueries.insertHabit("shared", "Morning light", "Wellbeing", 1, 2, "weekly", 7)
        database.schemaQueries.insertHabit("private", "Journal", "Personal", 1, 4, "weekly", 7)
        database.schemaQueries.attachHabitToRun("run:shared", "run", "shared")
        database.schemaQueries.attachHabitToRun("run:private", "run", "private")
        database.schemaQueries.insertCheckIn("shared:2026-11-09", "shared", "2026-11-09", "done", null)
        database.schemaQueries.insertCheckIn("private:2026-11-10", "private", "2026-11-10", "done", null)
        assertFalse(database.isHabitShareable("shared"))
        database.setHabitShareable("shared", true)
        assertTrue(database.isHabitShareable("shared"))
        val snapshot = buildShareSnapshot(database, "2026-11-10")!!
        assertEquals(2, snapshot.dayNumber)
        assertEquals(listOf("Morning light"), snapshot.habits.map { it.title })
        assertEquals(0, snapshot.todayPercent)
        assertEquals(50, snapshot.runPercent)
        assertEquals(14, snapshot.fullRunPercent)
        val previousDay = buildShareSnapshot(database, "2026-11-09")!!
        assertEquals(1, previousDay.dayNumber)
        assertEquals("done", previousDay.habits.single().state)
        assertEquals(100, previousDay.todayPercent)
        // Whole run counts every run habit by impact points: 2 of 6 points on day one.
        assertEquals(33, previousDay.runPercent)
        assertEquals(5, previousDay.fullRunPercent)
        driver.close()
    }

    @Test
    fun wholeRunMatchesRunCompletionAndSkipsRestDays() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val database = HabitDatabase(driver)
        database.schemaQueries.insertRun("run", "Run", "2026-11-01", 3)
        database.schemaQueries.insertHabit("daily", "Read", "Mind", 1, 1, "weekly", 7)
        database.schemaQueries.insertHabit("every2", "Run", "Body", 1, 3, "interval", 2)
        database.schemaQueries.attachHabitToRun("l1", "run", "daily")
        database.schemaQueries.attachHabitToRun("l2", "run", "every2")
        database.setHabitShareable("daily", true)
        database.schemaQueries.insertCheckIn("c1", "every2", "2026-11-01", "done", null)
        database.schemaQueries.insertCheckIn("c2", "daily", "2026-11-02", "done", null)
        database.schemaQueries.insertCheckIn("c3", "daily", "2026-11-03", "done", null)
        // Day 1: 4 possible, 3 earned. Day 2: interval habit rests, 1 possible, 1 earned. Day 3: 4 possible, 1 earned.
        val habits = loadRunHabits(database, "run")
        val completion = runCompletion(database, habits, "2026-11-01", "2026-11-03")
        assertEquals(RunCompletion(5, 9), completion)
        assertEquals(56, completion.percent)
        assertEquals(56, buildShareSnapshot(database, "2026-11-03", "run")!!.runPercent)
        assertEquals(56, buildShareSnapshot(database, "2026-11-03", "run")!!.fullRunPercent)
        assertEquals(56, completedRunShare(database, database.schemaQueries.selectRunByUid("run").executeAsOne()).completionPercent)
        driver.close()
    }

    @Test
    fun laterIntervalCompletionsDoNotChangeHistoricalFullChallengeDenominator() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val database = HabitDatabase(driver)
        database.schemaQueries.insertRun("run", "Run", "2026-11-01", 7)
        database.schemaQueries.insertHabit("habit", "Run", "Body", 1, 1, "interval", 2)
        database.schemaQueries.attachHabitToRun("link", "run", "habit")
        database.setHabitShareable("habit", true)
        database.schemaQueries.insertCheckIn("day1", "habit", "2026-11-01", "done", null)
        val before = buildShareSnapshot(database, "2026-11-01")!!
        assertEquals(100, before.runPercent)
        // Only day 2 is a known rest day at this point: one earned point out of six possible.
        assertEquals(17, before.fullRunPercent)
        database.schemaQueries.insertCheckIn("day3", "habit", "2026-11-03", "done", null)
        assertEquals(before, buildShareSnapshot(database, "2026-11-01"))
        // A log on a known rest day counts as eligible too, matching existing run completion.
        database.schemaQueries.insertCheckIn("day2", "habit", "2026-11-02", "partial", null)
        val day2 = buildShareSnapshot(database, "2026-11-02")!!
        assertEquals(0, day2.todayPercent)
        assertEquals(50, day2.runPercent)
        assertEquals(14, day2.fullRunPercent)
        driver.close()
    }

    @Test
    fun firstDaySeparatesElapsedCompletionFromSevenFourteenAndTwentyOneDayProgress() {
        for ((days, expected) in listOf(7L to 5, 14L to 2, 21L to 2)) {
            val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
            HabitDatabase.Schema.create(driver)
            val database = HabitDatabase(driver)
            database.schemaQueries.insertRun("run", "Run", "2026-11-01", days)
            for (index in 1..3) {
                val uid = "h$index"
                database.schemaQueries.insertHabit(uid, uid, "Group", 1, 1, "weekly", 7)
                database.schemaQueries.attachHabitToRun("link$index", "run", uid)
                database.setHabitShareable(uid, true)
            }
            val empty = buildShareSnapshot(database, "2026-11-01")!!
            assertEquals(0, empty.runPercent)
            assertEquals(0, empty.fullRunPercent)
            database.schemaQueries.insertCheckIn("day1", "h1", "2026-11-01", "done", null)
            // A later check-in must not change the earlier day's exported progress.
            database.schemaQueries.insertCheckIn("day2", "h1", "2026-11-02", "done", null)
            val snapshot = buildShareSnapshot(database, "2026-11-01")!!
            assertEquals(33, snapshot.todayPercent)
            assertEquals(33, snapshot.runPercent)
            assertEquals(expected, snapshot.fullRunPercent)
            assertEquals(days.toInt(), snapshot.durationDays)
            val lastDay = buildShareSnapshot(database, addIsoDays("2026-11-01", days.toInt() - 1))!!
            assertEquals(lastDay.runPercent, lastDay.fullRunPercent)
            driver.close()
        }
    }
}
