package app.habitlab.ui

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.habitlab.db.HabitDatabase
import app.habitlab.sync.applyChanges
import app.habitlab.sync.ensureSyncTriggers
import app.habitlab.sync.exportChanges
import app.habitlab.sync.markExported
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ReLogAfterUndoSyncTest {
    private fun freshDb(): HabitDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        ensureSyncTriggers(driver)
        return HabitDatabase(driver)
    }

    private fun sync(
        from: HabitDatabase,
        to: HabitDatabase,
    ) {
        val out = exportChanges(from)
        applyChanges(to, out.changes)
        markExported(from, out.upto)
    }

    private fun HabitDatabase.rowsOn(day: String) = schemaQueries.selectCheckInsForDay(day).executeAsList()

    @Test fun logUndoLogAgainReachesTheOtherDevice() {
        val a = freshDb()
        val b = freshDb()
        val day = "2026-11-20"
        a.schemaQueries.insertHabit("h1", "Walk", "General", 1, 2, "weekly", 3)
        a.cycleCheckIn("h1", day)
        sync(a, b)
        assertEquals("done", b.rowsOn(day).single().state)

        val before = a.checkInSnapshot("h1", day)
        a.schemaQueries.deleteCheckInRow("h1:$day")
        sync(a, b)
        assertEquals(0, b.rowsOn(day).size)
        a.restoreCheckIn("h1", day, null)

        a.cycleCheckIn("h1", day)
        val row = a.checkInSnapshot("h1", day)!!
        assertNotEquals("h1:$day", row.uid)
        sync(a, b)
        assertEquals("done", b.rowsOn(day).single().state)
        assertEquals(before?.state, "done")
    }
}
