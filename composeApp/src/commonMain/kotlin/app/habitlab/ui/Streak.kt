package app.habitlab.ui

import app.habitlab.db.HabitDatabase

/** Snackbar text after a check-in changes; short and neutral. */
internal fun checkInUndoMessage(
    habitName: String,
    state: String?,
): String =
    when (state) {
        "done" -> "$habitName: done"
        "partial" -> "$habitName: partly done"
        "skipped" -> "$habitName: skipped"
        else -> "$habitName: cleared"
    }

/** Tap-to-cycle check-in: not done → done → partial → skipped → not done. Null means "no check-in row". */
internal fun nextCheckInState(current: String?): String? =
    when (current) {
        null -> "done"
        "done" -> "partial"
        "partial" -> "skipped"
        else -> null
    }

/** How one day went for a set of habits; skipped habits are not counted as due. */
internal data class DaySummary(
    val due: Int,
    val done: Int,
    val partial: Int,
) {
    val isEmpty: Boolean get() = due == 0

    /** Something due was done or partly done; this is what keeps the streak going. */
    val hasProgress: Boolean get() = due > 0 && done + partial > 0

    val allDone: Boolean get() = due > 0 && done == due

    val anyProgress: Boolean get() = done + partial > 0
}

/** Run-level progress: days with any progress, out of the days that count so far. */
internal data class RunProgress(
    val streak: Int,
    val progressDays: Int,
    val countedDays: Int,
)

/**
 * Shared progress rule (see testdata/streak-cases.json). Streak: consecutive days with progress ending today,
 * or ending yesterday while today has no progress yet; days with nothing due neither break nor extend it.
 * progressDays: days from [firstDay] to [today] with progress. countedDays: days in that range with something
 * due, except that today counts only once it has progress (today is still open). Nothing before [firstDay] counts.
 */
internal fun runProgress(
    firstDay: String,
    today: String,
    summaryOf: (String) -> DaySummary,
): RunProgress {
    if (today < firstDay) return RunProgress(0, 0, 0)
    var progressDays = 0
    var countedDays = 0
    var date = firstDay
    while (date <= today) {
        val summary = summaryOf(date)
        if (summary.hasProgress) progressDays++
        if (if (date == today) summary.hasProgress else !summary.isEmpty) countedDays++
        date = addIsoDays(date, 1)
    }
    var streak = 0
    date = if (summaryOf(today).hasProgress) today else addIsoDays(today, -1)
    while (date >= firstDay) {
        val summary = summaryOf(date)
        if (!summary.isEmpty) {
            if (!summary.hasProgress) break
            streak++
        }
        date = addIsoDays(date, -1)
    }
    return RunProgress(streak, progressDays, countedDays)
}

/**
 * Due habits for [date] use the app's existing rule: a habit is due unless it is an interval habit resting
 * after a recent completion; a habit logged that day is always counted. Skipped habits are excluded.
 */
internal fun daySummary(
    habits: List<Pair<String, String>>,
    date: String,
    records: Map<String, Map<String, String>>,
    doneDays: Map<String, Set<String>>,
): DaySummary {
    val states = records[date].orEmpty()
    var due = 0
    var done = 0
    var partial = 0
    habits.forEach { (uid, recurrence) ->
        val state = states[uid]
        val resting = state == null && isIntervalRestDay(recurrence, date, doneDays[uid].orEmpty())
        if (resting || state == "skipped") return@forEach
        due++
        if (state == "done") done++
        if (state == "partial") partial++
    }
    return DaySummary(due, done, partial)
}

/** Done dates per habit uid, from date → (habit uid → state). */
internal fun doneDaysOf(records: Map<String, Map<String, String>>): Map<String, Set<String>> {
    val result = HashMap<String, MutableSet<String>>()
    records.forEach { (date, states) ->
        states.forEach { (uid, state) -> if (state == "done") result.getOrPut(uid) { mutableSetOf() }.add(date) }
    }
    return result
}

/** Consecutive days with any progress, using [runProgress]'s rule over these habits' check-ins. */
internal fun currentStreak(
    habits: List<Pair<String, String>>,
    records: Map<String, Map<String, String>>,
    firstDay: String,
    today: String,
): Int {
    if (habits.isEmpty()) return 0
    val doneDays = doneDaysOf(records)
    return runProgress(firstDay, today) { daySummary(habits, it, records, doneDays) }.streak
}

/** Streak of the current run's habits, counted from the run start up to today (or the run's last day). */
internal fun currentRunStreak(
    database: HabitDatabase,
    today: String,
): Int {
    val run = database.currentRun(today) ?: return 0
    if (run.start_date.isBlank() || today.isBlank()) return 0
    val habits = database.schemaQueries.selectHabitsForRun(run.uid).executeAsList()
    if (habits.isEmpty()) return 0
    val runEnd = addIsoDays(run.start_date, run.duration_days.toInt() - 1)
    val last = if (today < runEnd) today else runEnd
    val ids = habits.map { it.uid }.toSet()
    val records = HashMap<String, Map<String, String>>()
    habits.forEach { habit ->
        database.schemaQueries.selectCheckInsForHabit(habit.uid).executeAsList().forEach { row ->
            if (row.day >= run.start_date && row.day <= last && row.habit_uid in ids) {
                records[row.day] = records[row.day].orEmpty() + (row.habit_uid to row.state)
            }
        }
    }
    val pairs =
        habits.filterNot { it.recurrence_type.startsWith("limit_") }.map {
            it.uid to
                if (it.recurrence_type == "interval") "Every ${it.recurrence_value} days" else "${it.recurrence_value} days per week"
        }
    return currentStreak(pairs, records, run.start_date, last)
}
