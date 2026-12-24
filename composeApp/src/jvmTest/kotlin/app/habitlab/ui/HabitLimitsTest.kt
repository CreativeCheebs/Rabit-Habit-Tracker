package app.habitlab.ui

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.habitlab.db.HabitDatabase
import app.habitlab.sync.applyChanges
import app.habitlab.sync.ensureSyncTriggers
import app.habitlab.sync.exportChanges
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HabitLimitsTest {
    private fun database(): HabitDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        ensureSyncTriggers(driver)
        return HabitDatabase(driver)
    }

    @Test fun repeatedSlipsSyncAndUndoWithoutSpendingGoodPoints() {
        val db = database()
        val start = "2026-12-01"
        db.schemaQueries.insertHabit("h", "Limit", "Health", 1, 3, "limit_daily", 1)
        db.schemaQueries.insertHabit("p", "Walk", "Health", 1, 2, "interval", 1)
        db.schemaQueries.insertCheckIn("c", "p", start, "done", null)
        val habits =
            db.schemaQueries
                .selectHabits()
                .executeAsList()
                .map { it.toUiHabit(db) }

        fun score() = runCompletion(db, habits, start, start, today = "2026-12-02")
        assertEquals(100, score().percent)
        db.adjustSlips("h", start, 1)
        val before = db.checkInSnapshot("h", start)
        assertEquals(100, score().percent)
        db.adjustSlips("h", start, 1)
        assertEquals(40, score().percent)
        assertEquals(2, score().earned)
        assertEquals(6L, score().badPoints)
        val other = database()
        applyChanges(other, exportChanges(db).changes)
        assertEquals(2L, other.checkInSnapshot("h", start)?.slip_count)
        other.adjustSlips("h", start, 1)
        applyChanges(db, exportChanges(other).changes)
        assertEquals(9L, score().badPoints)
        db.restoreCheckIn("h", start, before)
        applyChanges(other, exportChanges(db).changes)
        assertEquals(1L, other.checkInSnapshot("h", start)?.slip_count)
        assertEquals(3L, score().badPoints)
        db.adjustSlips("h", start, -1)
        assertNull(db.checkInSnapshot("h", start))
    }

    @Test fun reportDoesNotCreditShortFinalWeek() {
        val db = database()
        val start = "2026-12-02"
        db.schemaQueries.insertRun("r", "Limit trial", start, 9)
        db.schemaQueries.insertHabit("h", "Limit", "Health", 1, 3, "limit_weekly", 2)
        db.schemaQueries.attachHabitToRun("l", "r", "h")
        db.adjustSlips("h", start, 1)
        db.adjustSlips("h", start, 1)
        db.adjustSlips("h", "2026-12-10", 1)
        val run = db.schemaQueries.selectRuns().executeAsOne()
        val report = buildRunReport(db, run, "2026-12-12", false)
        assertEquals(true, "Bad points: −9" in report)
        assertEquals(true, "1 of 1 opportunities (100%)" in report)
        assertEquals(true, "2026-12-09: 1 slips · Pending" in report)
    }

    @Test fun weekClosesOnlyAfterSeventhDay() {
        val db = database()
        val start = "2026-12-02"
        db.schemaQueries.insertHabit("h", "Limit", "Health", 1, 3, "limit_weekly", 1)
        val habit =
            db.schemaQueries
                .selectHabits()
                .executeAsOne()
                .toUiHabit(db)

        fun score(today: String) = runCompletion(db, listOf(habit), start, today)
        assertEquals(0, score("2026-12-08").possible)
        assertEquals(100, score("2026-12-09").percent)
        db.adjustSlips("h", start, 1)
        assertEquals(100, score("2026-12-09").percent)
        db.adjustSlips("h", "2026-12-08", 1)
        assertEquals(0, score("2026-12-09").percent)
        assertEquals(50, score("2026-12-16").percent)
    }
}
