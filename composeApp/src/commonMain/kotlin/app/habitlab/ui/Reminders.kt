package app.habitlab.ui

import androidx.compose.runtime.Composable

/*
 * Per-habit phone reminders. Settings live on the device only (never synced, no schema change).
 * The platform decides how to store and schedule them; the rules below are pure so they are tested once.
 */

/** Default reminder time for a habit when the switch is first turned on: 9:00. */
internal const val DEFAULT_REMINDER_MINUTE = 9 * 60

internal const val REMINDER_TEXT = "A small step counts. Tap to check in."

/** Reminder switch and time for one habit. Android shows the real control; other platforms say it is Android-only. */
@Composable
internal expect fun HabitReminderCard(habitUid: String)

/**
 * The local day (ISO `yyyy-MM-dd`) the next reminder should fire on.
 * It is today only if the chosen minute is still ahead and today has not been handled yet; otherwise tomorrow.
 * Callers pass the current local date and minute, so a time-zone or clock change is handled by re-asking.
 */
internal fun nextReminderDay(
    today: String,
    nowMinute: Int,
    reminderMinute: Int,
    handledDay: String?,
): String = if (reminderMinute > nowMinute && handledDay != today) today else addIsoDays(today, 1)

/** What the database says about a habit when its reminder fires. */
internal data class ReminderFacts(
    val habitExists: Boolean,
    val archived: Boolean,
    val inActiveRun: Boolean,
    val loggedToday: Boolean,
)

/**
 * Whether a firing reminder should post its one gentle notification.
 * Any log today (done, partial, or skipped) counts, so a deliberate skip is never nagged.
 * A late alarm meant for an earlier day stays quiet, and a habit is nudged at most once per day.
 */
internal fun shouldNotify(
    intendedDay: String,
    today: String,
    handledDay: String?,
    facts: ReminderFacts,
): Boolean =
    facts.habitExists &&
        !facts.archived &&
        facts.inActiveRun &&
        !facts.loggedToday &&
        intendedDay == today &&
        handledDay != today

/** True when an active run with this start and length includes [today]. */
internal fun runCoversDay(
    startDate: String,
    durationDays: Int,
    today: String,
): Boolean {
    if (startDate.isBlank() || durationDays < 1) return false
    return startDate <= today && today <= addIsoDays(startDate, durationDays - 1)
}
