package app.habitlab.ui

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.habitlab.db.HabitDatabase
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse

class RunReportTest {
    @Test fun reportAssessesOnlyCompleteWeeksAndIncludesNotesOnRequest() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("r", "Run", "2026-12-01", 14)
        db.schemaQueries.insertHabit("h", "Walk", "Health", 1, 1, "weekly", 3)
        db.schemaQueries.attachHabitToRun("l", "r", "h")
        db.schemaQueries.insertCheckIn("c", "h", "2026-12-02", "done", "A private note")
        val run = db.schemaQueries.selectRunByUid("r").executeAsOne()
        val report = buildRunReport(db, run, "2026-12-09", true)
        assertContains(report, "Week 1: 1 of 3 done; 2 missed")
        assertContains(report, "Week 2: 0 of 3 done; in progress; not assessed")
        assertContains(report, "A private note")
        assertFalse(buildRunReport(db, run, "2026-12-09", false).contains("A private note"))
        driver.close()
    }

    @Test fun reportIncludesLoggedStandaloneAndRestEstablishedBeforeRun() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("r", "Run", "2026-12-01", 3)
        db.schemaQueries.insertHabit("h", "Stretch", "Health", 1, 2, "interval", 3)
        db.schemaQueries.insertHabit("s", "Standalone", "Health", 1, 1, "interval", 1)
        db.schemaQueries.insertHabit("n", "No logs", "Health", 1, 1, "interval", 1)
        db.schemaQueries.attachHabitToRun("l", "r", "h")
        db.schemaQueries.insertCheckIn("before", "h", "2026-11-30", "done", null)
        db.schemaQueries.insertCheckIn("partial", "s", "2026-12-01", "partial", null)
        db.schemaQueries.insertCheckIn("skip", "s", "2026-12-02", "skipped", null)
        val run = db.schemaQueries.selectRunByUid("r").executeAsOne()
        val report = buildRunReport(db, run, "2026-12-04", true)
        assertContains(report, "2026-12-01: rest")
        assertContains(report, "## Standalone")
        assertContains(report, "1 partial, 1 skipped")
        assertFalse(report.contains("## No logs"))
        driver.close()
    }
}
