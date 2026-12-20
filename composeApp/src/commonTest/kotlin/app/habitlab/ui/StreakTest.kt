package app.habitlab.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StreakTest {
    private val daily = "a" to "7 days per week"
    private val other = "b" to "3 days per week"
    private val interval = "c" to "Every 3 days"

    @Test fun tapCycleGoesDonePartialSkippedThenClears() {
        assertEquals("done", nextCheckInState(null))
        assertEquals("partial", nextCheckInState("done"))
        assertEquals("skipped", nextCheckInState("partial"))
        assertNull(nextCheckInState("skipped"))
    }

    @Test fun tapCycleReturnsToStartAfterFourTaps() {
        var state: String? = null
        val seen = mutableListOf<String?>()
        repeat(4) {
            state = nextCheckInState(state)
            seen += state
        }
        assertEquals(listOf("done", "partial", "skipped", null), seen)
    }

    @Test fun anyProgressTodayCountsEvenWithAHabitLeft() {
        val records =
            mapOf(
                "2026-11-18" to mapOf("a" to "done", "b" to "done"),
                "2026-11-19" to mapOf("a" to "done", "b" to "partial"),
                "2026-11-20" to mapOf("a" to "done"),
            )
        assertEquals(3, currentStreak(listOf(daily, other), records, "2026-11-01", "2026-11-20"))
    }

    @Test fun openTodayDoesNotBreakTheStreak() {
        val records =
            mapOf(
                "2026-11-18" to mapOf("a" to "done", "b" to "done"),
                "2026-11-19" to mapOf("a" to "done", "b" to "partial"),
            )
        assertEquals(2, currentStreak(listOf(daily, other), records, "2026-11-01", "2026-11-20"))
    }

    @Test fun oneForgottenHabitNoLongerResetsTheStreak() {
        val records =
            mapOf(
                "2026-11-18" to mapOf("a" to "done", "b" to "done"),
                "2026-11-19" to mapOf("b" to "partial"),
                "2026-11-20" to mapOf("a" to "done", "b" to "done"),
            )
        assertEquals(3, currentStreak(listOf(daily, other), records, "2026-11-18", "2026-11-20"))
    }

    @Test fun runProgressCountsDaysWithProgressAndLeavesTodayOpen() {
        val records =
            mapOf(
                "2026-11-18" to mapOf("a" to "done"),
                "2026-11-19" to mapOf("a" to "skipped"),
            )
        val doneDays = doneDaysOf(records)
        val progress = runProgress("2026-11-17", "2026-11-20") { daySummary(listOf(daily), it, records, doneDays) }
        // 17th not logged (counted), 18th progress, 19th skipped (nothing due), 20th still open.
        assertEquals(RunProgress(streak = 1, progressDays = 1, countedDays = 2), progress)
    }

    @Test fun progressLineIsNeverZeroOfN() {
        assertEquals("Any step today counts", progressLine(RunProgress(0, 0, 0)))
        assertEquals("Any step today starts your progress", progressLine(RunProgress(0, 0, 3)))
        assertEquals("1 of 1 day with progress", progressLine(RunProgress(1, 1, 1)))
        assertEquals("12 of 14 days with progress", progressLine(RunProgress(2, 12, 14)))
    }

    @Test fun keptTodayCountsToday() {
        val records =
            mapOf(
                "2026-11-19" to mapOf("a" to "done"),
                "2026-11-20" to mapOf("a" to "done"),
            )
        assertEquals(2, currentStreak(listOf(daily), records, "2026-11-01", "2026-11-20"))
    }

    @Test fun aDayWithoutCheckInBreaksTheStreak() {
        val records =
            mapOf(
                "2026-11-17" to mapOf("a" to "done"),
                "2026-11-19" to mapOf("a" to "done"),
                "2026-11-20" to mapOf("a" to "done"),
            )
        assertEquals(2, currentStreak(listOf(daily), records, "2026-11-01", "2026-11-20"))
    }

    @Test fun skippedHabitsAreExcludedFromDue() {
        val records =
            mapOf(
                "2026-11-19" to mapOf("a" to "done", "b" to "skipped"),
                "2026-11-20" to mapOf("a" to "done", "b" to "done"),
            )
        assertEquals(2, currentStreak(listOf(daily, other), records, "2026-11-19", "2026-11-20"))
    }

    @Test fun daysWithNothingDueAreSkippedOver() {
        // Only an interval habit: done on the 17th, so the 18th and 19th are rest days.
        val records =
            mapOf(
                "2026-11-14" to mapOf("c" to "done"),
                "2026-11-17" to mapOf("c" to "done"),
                "2026-11-20" to mapOf("c" to "done"),
            )
        assertEquals(3, currentStreak(listOf(interval), records, "2026-11-14", "2026-11-20"))
    }

    @Test fun intervalRestDaysDoNotBreakAMixedStreak() {
        val records =
            mapOf(
                "2026-11-18" to mapOf("a" to "done", "c" to "done"),
                "2026-11-19" to mapOf("a" to "done"),
                "2026-11-20" to mapOf("a" to "done"),
            )
        assertEquals(3, currentStreak(listOf(daily, interval), records, "2026-11-18", "2026-11-20"))
    }

    @Test fun streakNeverCountsBeforeTheFirstDay() {
        val records = (10..20).associate { "2026-11-$it" to mapOf("a" to "done") }
        assertEquals(5, currentStreak(listOf(daily), records, "2026-11-16", "2026-11-20"))
    }

    @Test fun noHabitsOrNoProgressIsZero() {
        assertEquals(0, currentStreak(emptyList(), emptyMap(), "2026-11-01", "2026-11-20"))
        assertEquals(0, currentStreak(listOf(daily), emptyMap(), "2026-11-01", "2026-11-20"))
    }

    @Test fun daySummaryCountsDonePartialAndRestingHabits() {
        val records = mapOf("2026-11-18" to mapOf("c" to "done"), "2026-11-19" to mapOf("a" to "partial"))
        val summary = daySummary(listOf(daily, interval), "2026-11-19", records, doneDaysOf(records))
        assertEquals(DaySummary(due = 1, done = 0, partial = 1), summary)
        assertEquals(true, summary.hasProgress)
        assertEquals(false, summary.allDone)
        assertEquals(false, DaySummary(due = 0, done = 0, partial = 0).hasProgress)
    }

    @Test fun undoMessagesNameTheHabitAndNewState() {
        assertEquals("Walk: done", checkInUndoMessage("Walk", "done"))
        assertEquals("Walk: partly done", checkInUndoMessage("Walk", "partial"))
        assertEquals("Walk: skipped", checkInUndoMessage("Walk", "skipped"))
        assertEquals("Walk: cleared", checkInUndoMessage("Walk", null))
    }

    @Test fun pastUnloggedDaysAreNeutralNotLogged() {
        assertEquals(CheckVisual.NotLogged, checkVisualOf(null, pastDay = true))
        assertEquals("not logged", checkStateLabel(CheckVisual.NotLogged))
        assertEquals(CheckVisual.Todo, checkVisualOf(null, pastDay = false))
    }

    @Test fun runProgressBeforeTheRunStartsIsEmpty() {
        val progress = runProgress("2026-11-10", "2026-11-05") { DaySummary(1, 1, 0) }
        assertEquals(RunProgress(0, 0, 0), progress)
    }

    @Test fun runProgressCountsFromTheFirstDayThroughToday() {
        val progress = runProgress("2026-11-10", "2026-11-12") { DaySummary(1, 1, 0) }
        assertEquals(RunProgress(3, 3, 3), progress)
    }

    @Test fun runProgressLeavesTheLastDayOpenUntilItHasProgress() {
        // Callers cap today at the run's last day, so an unlogged last day is still open and not counted.
        val progress = runProgress("2026-11-10", "2026-11-12") { if (it == "2026-11-12") DaySummary(1, 0, 0) else DaySummary(1, 1, 0) }
        assertEquals(RunProgress(2, 2, 2), progress)
    }
}
