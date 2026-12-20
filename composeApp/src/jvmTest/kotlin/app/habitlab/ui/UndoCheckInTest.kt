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
import kotlin.test.assertNull

class UndoCheckInTest {
    private val day = "2026-11-20"

    private fun freshDb(): HabitDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        HabitDatabase.Schema.create(driver)
        ensureSyncTriggers(driver)
        return HabitDatabase(driver).also { it.schemaQueries.insertHabit("h1", "Walk", "General", 1, 2, "weekly", 3) }
    }

    @Test fun undoBringsBackADeletedRowWithItsStateAndComment() {
        val db = freshDb()
        db.schemaQueries.insertCheckIn("from-server-42", "h1", day, "skipped", "rainy")
        val before = db.checkInSnapshot("h1", day)
        assertNull(db.cycleCheckIn("h1", day))
        assertNull(db.checkInSnapshot("h1", day))
        db.restoreCheckIn("h1", day, before)
        val restored = db.checkInSnapshot("h1", day)
        assertEquals("skipped", restored?.state)
        assertEquals("rainy", restored?.comment)
        // The deleted uid may already be a tombstone elsewhere, so the row returns under a new one.
        assertNotEquals("from-server-42", restored?.uid)
    }

    @Test fun undoKeepsTheUidWhenTheRowStillExists() {
        val db = freshDb()
        db.schemaQueries.insertCheckIn("from-server-42", "h1", day, "done", "early")
        val before = db.checkInSnapshot("h1", day)
        assertEquals("partial", db.cycleCheckIn("h1", day))
        db.restoreCheckIn("h1", day, before)
        assertEquals(before, db.checkInSnapshot("h1", day))
    }

    @Test fun undoneDeleteReachesAnotherDeviceAfterBothSynced() {
        val a = freshDb()
        val b = freshDb()

        fun sync() {
            val outA = exportChanges(a)
            applyChanges(b, outA.changes)
            markExported(a, outA.upto)
            val outB = exportChanges(b)
            applyChanges(a, outB.changes)
            markExported(b, outB.upto)
        }
        a.schemaQueries.insertCheckIn("h1:$day", "h1", day, "skipped", "rainy")
        sync()
        val before = a.checkInSnapshot("h1", day)
        assertNull(a.cycleCheckIn("h1", day))
        sync()
        assertNull(b.checkInSnapshot("h1", day))
        a.restoreCheckIn("h1", day, before)
        sync()
        sync()
        for (db in listOf(a, b)) {
            val row = db.checkInSnapshot("h1", day)
            assertEquals("skipped", row?.state)
            assertEquals("rainy", row?.comment)
        }
        assertEquals(a.checkInSnapshot("h1", day)?.uid, b.checkInSnapshot("h1", day)?.uid)
    }

    @Test fun undoOfAFirstCheckInRemovesTheRow() {
        val db = freshDb()
        val before = db.checkInSnapshot("h1", day)
        assertEquals("done", db.cycleCheckIn("h1", day))
        db.restoreCheckIn("h1", day, before)
        assertNull(db.checkInSnapshot("h1", day))
    }

    @Test fun undoRestoresStateAndClearsACommentAddedByTheLog() {
        val db = freshDb()
        db.schemaQueries.insertCheckIn("h1:$day", "h1", day, "partial", null)
        val before = db.checkInSnapshot("h1", day)
        // Quick Log style update that also attaches a note.
        db.schemaQueries.updateCheckIn("done", "felt good", "h1", day)
        db.restoreCheckIn("h1", day, before)
        val restored = db.checkInSnapshot("h1", day)
        assertEquals("partial", restored?.state)
        assertNull(restored?.comment)
        val rows = db.schemaQueries.selectCheckInsForDay(day).executeAsList()
        assertEquals(1, rows.size)
    }

    @Test fun undoReplacesARowThatGotADifferentUid() {
        val db = freshDb()
        db.schemaQueries.insertCheckIn("from-server-7", "h1", day, "done", null)
        val before = db.checkInSnapshot("h1", day)
        db.schemaQueries.deleteCheckInRow("from-server-7")
        db.schemaQueries.insertCheckIn("h1:$day", "h1", day, "skipped", null)
        db.restoreCheckIn("h1", day, before)
        val rows = db.schemaQueries.selectCheckInsForDay(day).executeAsList()
        assertEquals(listOf("done"), rows.map { it.state })
    }
}
