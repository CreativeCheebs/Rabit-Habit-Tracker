package app.habitlab.ui

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.habitlab.db.HabitDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RunHabitsTest {
    @Test fun runDatesIncludeBothEndpoints() {
        assertTrue(runDatesOverlap("2026-12-01", 7, "2026-12-07", 3))
        assertTrue(runDatesOverlap("2026-12-04", 1, "2026-12-01", 7))
        assertFalse(runDatesOverlap("2026-12-08", 7, "2026-12-01", 7))
    }

    @Test fun duplicateTitlesIgnoreCaseAndWhitespace() {
        assertEquals("MORNING   light", duplicateHabitTitle(listOf("Morning light", "  MORNING   light ")))
        assertEquals(null, duplicateHabitTitle(listOf("Morning light", "Evening light")))
    }

    @Test fun stoppingAndDeletingRunKeepsHabitsAndCheckIns() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("run", "Run", "2026-11-07", 7)
        db.schemaQueries.insertHabit("habit", "Habit", "General", 1, 1, "interval", 1)
        db.schemaQueries.attachHabitToRun("link", "run", "habit")
        db.schemaQueries.insertCheckIn("check", "habit", "2026-11-07", "done", null)
        db.schemaQueries.stopRun("run")
        assertEquals(
            "stopped",
            db.schemaQueries
                .selectRunByUid("run")
                .executeAsOne()
                .status,
        )
        db.deleteRunKeepingHabits("run")
        assertEquals(null, db.schemaQueries.selectRunByUid("run").executeAsOneOrNull())
        assertEquals(
            "Habit",
            db.schemaQueries
                .selectHabitByUid("habit")
                .executeAsOne()
                .title,
        )
        assertEquals(
            "done",
            db.schemaQueries
                .selectCheckInByUid("check")
                .executeAsOne()
                .state,
        )
    }

    @Test fun editingKeepsExistingLinksAndCheckIns() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("run", "Before", "2026-11-07", 7)
        db.schemaQueries.insertHabit("habit", "Before", "General", 1, 2, "interval", 2)
        db.schemaQueries.attachHabitToRun("link", "run", "habit")
        db.schemaQueries.insertCheckIn("check", "habit", "2026-11-07", "done", null)
        db.schemaQueries.updateRunDetails("After", "2026-11-07", 14, "run")
        db.schemaQueries.updateHabitDetails("After", "General", 3, "weekly", 4, "habit")
        assertEquals(
            "After",
            db.schemaQueries
                .selectRunByUid("run")
                .executeAsOne()
                .name,
        )
        assertEquals(
            "After",
            db.schemaQueries
                .selectHabitsForRun("run")
                .executeAsOne()
                .title,
        )
        assertEquals(
            "done",
            db.schemaQueries
                .selectCheckInsForHabit("habit")
                .executeAsOne()
                .state,
        )
        assertEquals(
            "link",
            db.schemaQueries
                .selectRunLinks("run")
                .executeAsOne()
                .uid,
        )
    }

    @Test fun parallelActiveRunsAreStoppedWithoutDeletingHistory() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("older", "Older", "2026-11-07", 21)
        db.schemaQueries.insertRun("newer", "Newer", "2026-11-07", 21)
        db.setPref(PREF_CURRENT_RUN, "newer")
        assertEquals("older", db.currentRun()?.uid)
        assertEquals(1, db.ensureSingleActiveRun())
        assertEquals(listOf("older"), db.activeRuns().map { it.uid })
        assertEquals(
            "stopped",
            db.schemaQueries
                .selectRunByUid("newer")
                .executeAsOne()
                .status,
        )
        assertEquals(0, db.ensureSingleActiveRun())
        driver.close()
    }

    @Test fun manuallyActivatingPastRunStopsCurrentAndKeepsCheckIns() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("current", "Current", "2026-11-10", 21)
        db.schemaQueries.insertRun("past", "Past", "2026-11-01", 21)
        db.schemaQueries.stopRun("past")
        db.schemaQueries.insertHabit("habit", "Habit", "General", 1, 2, "weekly", 7)
        db.schemaQueries.attachHabitToRun("past:habit", "past", "habit")
        db.schemaQueries.insertCheckIn("habit:2026-11-01", "habit", "2026-11-01", "done", null)

        assertTrue(db.activateExistingRun("past"))
        assertEquals(listOf("past"), db.activeRuns().map { it.uid })
        assertEquals("past", db.currentRun()?.uid)
        assertEquals(
            "stopped",
            db.schemaQueries
                .selectRunByUid("current")
                .executeAsOne()
                .status,
        )
        assertEquals(
            "done",
            db.schemaQueries
                .selectCheckInByUid("habit:2026-11-01")
                .executeAsOne()
                .state,
        )
        assertEquals(0, db.ensureSingleActiveRun())
        driver.close()
    }

    @Test fun endedRunIsRecognizedAndExcludedFromActiveRunsForDate() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("ended-run", "Ended", "2026-10-01", 21)
        val run = db.schemaQueries.selectRunByUid("ended-run").executeAsOne()
        assertFalse(db.isRunEnded(run, "2026-10-21"))
        assertTrue(db.isRunEnded(run, "2026-10-22"))
        assertTrue(db.isRunEnded(run, "2026-11-18"))
        assertEquals(emptyList<String>(), db.activeRuns("2026-11-18").map { it.uid })
        assertEquals("ended-run", db.currentRun()?.uid)
        driver.close()
    }

    @Test fun emptyRealRunNeverDisplaysExampleOrUnrelatedHabits() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("run-one", "Empty", "2026-11-01", 21)
        db.schemaQueries.insertHabit("unrelated", "Other", "General", 1, 1, "interval", 1)
        assertTrue(loadRunHabits(db, "run-one").isEmpty())
        db.schemaQueries.attachHabitToRun("link", "run-one", "unrelated")
        assertEquals(listOf("Other"), loadRunHabits(db, "run-one").map { it.name })
    }

    @Test fun endedRunDatesStayEditableAfterStartingAnotherRun() {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            HabitDatabase.Schema.create(driver)
            val db = HabitDatabase(driver)
            db.schemaQueries.insertRun("first", "First", "2026-11-01", 7)
            val run = db.schemaQueries.selectRunByUid("first").executeAsOne()
            assertTrue(run.canLogOn("2026-11-07", "2026-11-07"))
            assertFalse(run.canLogOn("2026-11-07", "2026-11-06"))
            assertTrue(run.canLogOn("2026-11-05", "2026-11-08"))
            assertFalse(run.canLogOn("2026-11-07", "2026-10-31"))

            db.schemaQueries.stopRun("first")
            db.schemaQueries.insertRun("next", "Next", "2026-11-08", 7)
            val past = db.schemaQueries.selectRunByUid("first").executeAsOne()
            assertEquals("next", db.currentRun()?.uid)
            assertTrue(past.canLogOn("2026-11-01", "2026-11-08"))
            assertTrue(past.canLogOn("2026-11-07", "2026-11-08"))
            assertFalse(past.canLogOn("2026-10-31", "2026-11-08"))
            assertFalse(past.canLogOn("2026-11-08", "2026-11-08"))
            assertFalse(past.canLogOn("2026-11-05", "2026-11-06"))
        }
    }

    @Test fun standaloneHabitsAreThoseOutsideEveryRun() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("run", "Run", "2026-11-01", 7)
        db.schemaQueries.insertHabit("linked", "Linked", "General", 1, 1, "weekly", 7)
        db.schemaQueries.insertHabit("solo", "Solo", "General", 1, 1, "weekly", 7)
        db.schemaQueries.attachHabitToRun("link", "run", "linked")
        assertEquals(listOf("Solo"), loadStandaloneHabits(db).map { it.name })
        db.deleteRunKeepingHabits("run")
        assertEquals(listOf("Linked", "Solo"), loadStandaloneHabits(db).map { it.name })
        driver.close()
    }

    @Test fun runEndsAfterItsLastDay() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        val db = HabitDatabase(driver)
        db.schemaQueries.insertRun("run", "Run", "2026-11-01", 7)
        val run = db.schemaQueries.selectRunByUid("run").executeAsOne()
        assertFalse(db.isRunEnded(run, "2026-11-07"))
        assertTrue(db.isRunEnded(run, "2026-11-08"))
        assertTrue(db.activeRuns("2026-11-08").isEmpty())
        driver.close()
    }

    @Test fun datePickerMillisRoundTripIsoDates() {
        assertEquals(0L, isoDateToUtcMillis("1970-01-01"))
        listOf("2026-11-20", "2024-02-29", "2000-03-01", "1999-12-31").forEach {
            assertEquals(it, utcMillisToIsoDate(isoDateToUtcMillis(it)!!))
        }
        assertEquals("2026-11-21", utcMillisToIsoDate(isoDateToUtcMillis("2026-11-20")!! + 86_400_000L))
        assertEquals(null, isoDateToUtcMillis("2026-02-30"))
    }
}
