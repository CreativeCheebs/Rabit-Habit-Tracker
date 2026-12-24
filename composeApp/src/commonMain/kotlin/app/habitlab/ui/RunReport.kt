package app.habitlab.ui

import app.habitlab.db.HabitDatabase
import app.habitlab.db.Run

/** A portable, plain-text report. It describes recordings rather than estimating automaticity. */
internal fun buildRunReport(
    database: HabitDatabase,
    run: Run,
    today: String,
    includeNotes: Boolean,
): String {
    val end = addIsoDays(run.start_date, run.duration_days.toInt() - 1)
    val linked = loadRunHabits(database, run.uid)
    val allLinkedIds =
        database.schemaQueries
            .selectRuns()
            .executeAsList()
            .flatMap { existing ->
                database.schemaQueries
                    .selectRunLinks(existing.uid)
                    .executeAsList()
                    .map { it.habit_uid }
            }.toSet()
    val standalone =
        database.schemaQueries
            .selectAllHabits()
            .executeAsList()
            .filter { it.uid !in allLinkedIds }
            .map { it.toUiHabit(database) }
            .filter { habit ->
                database.schemaQueries
                    .selectCheckInsForHabit(habit.uid())
                    .executeAsList()
                    .any { it.day in run.start_date..end && it.day <= today }
            }
    val habits = linked + standalone
    val lines = mutableListOf<String>()
    lines += "# Habit Lab run report: ${run.name}"
    lines += "Generated for $today. This is recorded activity, not a measurement of habit automaticity."
    lines += "Run: ${run.start_date} to $end; ${run.duration_days} days; ${run.status}."
    lines += "Configuration: ${linked.size} run habits; ${standalone.size} logged standalone habits."
    lines +=
        "Past unlogged positive scheduled days count as missed. Assessed completion includes only past days and complete seven-day run weeks."
    lines += "Partial logs are progress but are not full completions. Notes are ${if (includeNotes) "included" else "excluded"}."
    var allDone = 0
    var allPartial = 0
    var allSkipped = 0
    var allOpportunities = 0
    var allCompletedOpportunities = 0
    val sections = mutableListOf<String>()
    habits.forEach { habit ->
        val allRecords = database.schemaQueries.selectCheckInsForHabit(habit.uid()).executeAsList()
        val records =
            allRecords
                .filter { it.day in run.start_date..end && it.day <= today }
                .associateBy { it.day }
        val completed =
            allRecords
                .filter { it.state == "done" }
                .map { it.day }
                .toSet()
        val done = records.values.count { it.state == "done" }
        val partial = records.values.count { it.state == "partial" }
        if (habit.negative) {
            val periods = database.limitPeriods(habit, run.start_date, end, today)
            allOpportunities += periods.count { it.closed }
            allCompletedOpportunities += periods.count { it.met }
            sections += "\n## ${habit.name} · ${habit.recurrence} · Bad points: −${periods.sumOf { it.count } * habit.points}"
            periods.forEach { sections += "${it.start}: ${it.count} slips · ${it.status}" }
            records.values.filter { it.slip_count > 0 }.forEach {
                val note = if (includeNotes) it.comment.orEmpty() else ""
                sections += "- ${it.day}: ${it.slip_count} slips $note"
            }
            return@forEach
        }
        val skipped = records.values.count { it.state == "skipped" }
        allDone += done
        allPartial += partial
        allSkipped += skipped
        val section = mutableListOf<String>()
        section += "\n## ${habit.name}"
        val kind = if (habit in standalone) "Standalone" else "Run habit"
        section += "$kind; group: ${habit.group}; schedule: ${habit.recurrence}; impact points: ${habit.points}."
        section += "Recorded: $done done, $partial partial, $skipped skipped."
        val weekly = habit.recurrence.contains("per week")
        val target = Regex("\\d+").find(habit.recurrence)?.value?.toIntOrNull() ?: 1
        val elapsed = (0 until run.duration_days.toInt()).takeWhile { addIsoDays(run.start_date, it) <= today }
        var opportunities = 0
        var completedOpportunities = 0
        if (weekly) {
            elapsed.chunked(7).forEachIndexed { index, offsets ->
                val weekDone = offsets.count { records[addIsoDays(run.start_date, it)]?.state == "done" }
                val closed = offsets.size == 7 && addIsoDays(run.start_date, offsets.last()) < today
                val result = if (closed) "${(target - weekDone).coerceAtLeast(0)} missed" else "in progress; not assessed"
                if (closed) {
                    opportunities += target
                    completedOpportunities += weekDone.coerceAtMost(target)
                }
                section += "Week ${index + 1}: $weekDone of $target done; $result."
                section += "Weekly target progress: ${weekDone * 100 / target}%."
            }
        }
        elapsed.forEach { offset ->
            val date = addIsoDays(run.start_date, offset)
            val record = records[date]
            val state =
                record?.state ?: when {
                    weekly -> "rest / unscheduled"
                    isIntervalRestDay(habit.recurrence, date, completed) -> "rest"
                    date == today -> "pending"
                    else -> "missed (unlogged)"
                }
            if (!weekly && date < today && (record != null || !isIntervalRestDay(habit.recurrence, date, completed))) {
                opportunities++
                if (record?.state == "done") completedOpportunities++
            }
            val note = if (includeNotes && !record?.comment.isNullOrBlank()) " — note: ${record?.comment}" else ""
            section += "- $date: $state$note"
        }
        allOpportunities += opportunities
        allCompletedOpportunities += completedOpportunities
        section += "Assessed completion: $completedOpportunities of $opportunities opportunities" +
            if (opportunities == 0) "." else " (${completedOpportunities * 100 / opportunities}%)."
        sections += section.joinToString("\n")
    }
    lines += "Overall recorded: $allDone done, $allPartial partial, $allSkipped skipped."
    lines += "Overall assessed completion: $allCompletedOpportunities of $allOpportunities opportunities" +
        if (allOpportunities == 0) "." else " (${allCompletedOpportunities * 100 / allOpportunities}%)."
    lines += sections
    return lines.joinToString("\n")
}
