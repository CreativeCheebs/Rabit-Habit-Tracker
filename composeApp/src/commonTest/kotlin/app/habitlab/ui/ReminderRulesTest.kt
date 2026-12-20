package app.habitlab.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReminderRulesTest {
    private val nine = 9 * 60
    private val ok = ReminderFacts(habitExists = true, archived = false, inActiveRun = true, loggedToday = false)

    @Test fun firesTodayWhenTheTimeIsStillAhead() {
        assertEquals("2026-11-29", nextReminderDay("2026-11-29", nowMinute = 8 * 60 + 59, reminderMinute = nine, handledDay = null))
    }

    @Test fun rollsToTomorrowAtOrAfterTheTime() {
        assertEquals("2026-11-30", nextReminderDay("2026-11-29", nowMinute = nine, reminderMinute = nine, handledDay = null))
        assertEquals("2026-11-30", nextReminderDay("2026-11-29", nowMinute = 23 * 60 + 59, reminderMinute = nine, handledDay = null))
    }

    @Test fun rollsOverMonthYearAndLeapDay() {
        assertEquals("2026-12-01", nextReminderDay("2026-11-30", 600, nine, null))
        assertEquals("2027-01-01", nextReminderDay("2026-12-31", 600, nine, null))
        assertEquals("2028-02-29", nextReminderDay("2028-02-28", 600, nine, null))
        assertEquals("2027-03-01", nextReminderDay("2027-02-28", 600, nine, null))
    }

    @Test fun movingTheTimeLaterAfterTodaysNudgeWaitsForTomorrow() {
        assertEquals("2026-11-30", nextReminderDay("2026-11-29", nowMinute = 600, reminderMinute = 20 * 60, handledDay = "2026-11-29"))
        // Yesterday's handled marker does not block today.
        assertEquals("2026-11-29", nextReminderDay("2026-11-29", nowMinute = 600, reminderMinute = 20 * 60, handledDay = "2026-11-28"))
    }

    @Test fun timeZoneChangeIsReDerivedFromTheNewLocalClock() {
        // 08:30 in London is 19:30 in Sydney (already the next local day there after flying east overnight).
        val before = nextReminderDay("2026-11-29", nowMinute = 8 * 60 + 30, reminderMinute = nine, handledDay = null)
        assertEquals("2026-11-29", before)
        val afterEast = nextReminderDay("2026-11-30", nowMinute = 19 * 60 + 30, reminderMinute = nine, handledDay = null)
        assertEquals("2026-12-01", afterEast)
        // Flying west sets the clock back before 9:00 on a day already handled elsewhere: still only one nudge that day.
        val afterWest = nextReminderDay("2026-11-29", nowMinute = 6 * 60, reminderMinute = nine, handledDay = "2026-11-29")
        assertEquals("2026-11-30", afterWest)
    }

    @Test fun notifiesOnlyForAnOpenActiveHabitOnItsDay() {
        assertTrue(shouldNotify("2026-11-29", "2026-11-29", null, ok))
        assertTrue(shouldNotify("2026-11-29", "2026-11-29", "2026-11-28", ok))
    }

    @Test fun staysQuietWhenLoggedDeletedArchivedOrOutsideTheRun() {
        assertFalse(shouldNotify("2026-11-29", "2026-11-29", null, ok.copy(loggedToday = true)))
        assertFalse(shouldNotify("2026-11-29", "2026-11-29", null, ok.copy(habitExists = false)))
        assertFalse(shouldNotify("2026-11-29", "2026-11-29", null, ok.copy(archived = true)))
        assertFalse(shouldNotify("2026-11-29", "2026-11-29", null, ok.copy(inActiveRun = false)))
    }

    @Test fun atMostOneNudgePerDayAndNoLateCatchUp() {
        assertFalse(shouldNotify("2026-11-29", "2026-11-29", "2026-11-29", ok))
        assertFalse(shouldNotify("2026-11-28", "2026-11-29", null, ok))
    }

    @Test fun runCoversItsFirstAndLastDayOnly() {
        assertTrue(runCoversDay("2026-11-01", 21, "2026-11-01"))
        assertTrue(runCoversDay("2026-11-01", 21, "2026-11-21"))
        assertFalse(runCoversDay("2026-11-01", 21, "2026-11-22"))
        assertFalse(runCoversDay("2026-11-01", 21, "2026-10-31"))
        assertTrue(runCoversDay("2026-12-25", 14, "2027-01-07"))
        assertFalse(runCoversDay("", 21, "2026-11-01"))
        assertFalse(runCoversDay("2026-11-01", 0, "2026-11-01"))
    }
}
