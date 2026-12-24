package app.habitlab.sync

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.habitlab.db.HabitDatabase
import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals

class MigrationTest {
    @Test fun upgradePreservesNotesAndRegistryMatchesSchema() {
        val copy = File.createTempFile("rabit-upgrade", ".db")
        copy.deleteOnExit()
        File("src/commonMain/sqldelight/databases/1.db").copyTo(copy, overwrite = true)
        val url = "jdbc:sqlite:${copy.absolutePath}"
        JdbcSqliteDriver(url).use { driver ->
            driver.execute(null, "INSERT INTO habit VALUES ('h','Walk','Health',1,2,'interval',1,0)", 0)
            driver.execute(null, "INSERT INTO check_in VALUES ('c','h','2026-01-01','done','note')", 0)
            HabitDatabase.Schema.migrate(driver, 1, HabitDatabase.Schema.version)
            val db = HabitDatabase(driver)
            assertEquals(
                "Walk",
                db.schemaQueries
                    .selectHabits()
                    .executeAsOne()
                    .title,
            )
            val row = db.schemaQueries.selectCheckInsForHabit("h").executeAsOne()
            assertEquals("note", row.comment)
            assertEquals("done", row.state)
            assertEquals(0L, row.slip_count)
        }
        DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use { statement ->
                val tables = statement.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sync_%'")
                assertEquals(tableCols.keys, buildSet { while (tables.next()) add(tables.getString(1)) })
                tableCols.forEach { (name, fields) ->
                    val columns = statement.executeQuery("PRAGMA table_info($name)")
                    assertEquals(fields.map { it.name }, buildList { while (columns.next()) add(columns.getString("name")) })
                }
            }
        }
    }
}
