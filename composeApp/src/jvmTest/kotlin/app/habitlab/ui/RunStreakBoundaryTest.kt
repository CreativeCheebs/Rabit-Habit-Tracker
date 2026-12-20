package app.habitlab.ui

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.habitlab.db.HabitDatabase
import kotlin.test.Test
import kotlin.test.assertEquals

class RunStreakBoundaryTest {
    /** A 3-day run (Nov 10 to 12) with one daily habit and the given check-in days. */
    private fun dbWithRun(vararg doneDays: String): HabitDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("run", "Run", "2026-11-10", 3)
        db.schemaQueries.insertHabit("h1", "Walk", "General", 1, 2, "weekly", 7)
        db.schemaQueries.attachHabitToRun("link", "run", "h1")
        doneDays.forEach { db.schemaQueries.insertCheckIn("h1:$it", "h1", it, "done", null) }
        return db
    }

    @Test fun todayAfterTheRunEndIsCappedAtTheLastDay() {
        val db = dbWithRun("2026-11-10", "2026-11-11", "2026-11-12", "2026-11-14")
        assertEquals(3, currentRunStreak(db, "2026-11-20"))
    }

    @Test fun todayBeforeTheRunStartsHasNoStreak() {
        val db = dbWithRun("2026-11-10")
        assertEquals(0, currentRunStreak(db, "2026-11-05"))
    }

    @Test fun anEndedRunKeepsTheStreakItFinishedWith() {
        val db = dbWithRun("2026-11-10", "2026-11-11")
        // The last day (Nov 12) is still open when the viewer looks, so the streak runs through Nov 11.
        assertEquals(2, currentRunStreak(db, "2026-11-13"))
    }
}
