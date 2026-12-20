package app.habitlab.ui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Runs the progress rule cases shared with the web app's streak test against [runProgress]. */
class StreakCasesTest {
    @Test fun everySharedCasePasses() {
        val root = Json.parseToJsonElement(repoFile("testdata/streak-cases.json").readText()).jsonObject
        val cases = root.getValue("cases").jsonArray
        assertTrue(cases.isNotEmpty(), "testdata/streak-cases.json has no cases")
        cases.forEach { element ->
            val case = element.jsonObject
            val name = case.getValue("name").jsonPrimitive.content
            val days =
                case.getValue("days").jsonObject.mapValues { (_, value) ->
                    val day = value.jsonObject
                    DaySummary(
                        due = day.getValue("due").jsonPrimitive.int,
                        done = day.getValue("done").jsonPrimitive.int,
                        partial = day.getValue("partial").jsonPrimitive.int,
                    )
                }
            val result =
                runProgress(
                    firstDay = case.getValue("firstDay").jsonPrimitive.content,
                    today = case.getValue("today").jsonPrimitive.content,
                ) { days[it] ?: DaySummary(0, 0, 0) }
            assertEquals(case.getValue("expectStreak").jsonPrimitive.int, result.streak, "$name: streak")
            assertEquals(case.getValue("expectProgressDays").jsonPrimitive.int, result.progressDays, "$name: progressDays")
            assertEquals(case.getValue("expectCountedDays").jsonPrimitive.int, result.countedDays, "$name: countedDays")
        }
    }
}

/** A file under the repository root, found by walking up from the test's working directory. */
internal fun repoFile(path: String): File {
    var dir: File? = File(System.getProperty("user.dir")).absoluteFile
    while (dir != null) {
        val candidate = File(dir, path)
        if (candidate.isFile) return candidate
        dir = dir.parentFile
    }
    error("Could not find $path above ${System.getProperty("user.dir")}")
}
