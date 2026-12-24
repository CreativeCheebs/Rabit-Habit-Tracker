package app.habitlab.ui

import app.habitlab.db.HabitDatabase

internal val Habit.negative get() = recurrence.startsWith("Limit ")
internal val Habit.dailyLimit get() = recurrence.endsWith("per day")
internal val Habit.limit get() = recurrence.substringAfter("Limit ").substringBefore(" ").toIntOrNull() ?: 1

internal fun schedule(
    type: String,
    count: Long,
): String =
    when (type) {
        "limit_daily" -> "Limit $count per day"
        "limit_weekly" -> "Limit $count per week"
        "interval" -> "Every $count days"
        else -> "$count days per week"
    }

internal data class LimitPeriod(
    val start: String,
    val end: String,
    val count: Long,
    val limit: Int,
    val closed: Boolean,
) {
    val met get() = closed && count <= limit
    val status get() =
        when {
            count > limit -> "Over limit"
            met -> "100% within limit"
            else -> "Pending"
        }
}

internal fun HabitDatabase.limitPeriods(
    habit: Habit,
    start: String,
    end: String,
    today: String,
): List<LimitPeriod> {
    val counts = schemaQueries.selectCheckInsForHabit(habit.uid()).executeAsList().associate { it.day to it.slip_count }
    val width = if (habit.dailyLimit) 1 else 7
    return buildList {
        var date = start
        while (date <= end && date <= today) {
            val last = addIsoDays(date, width - 1)
            val count =
                (0 until width).sumOf {
                    val day = addIsoDays(date, it)
                    if (day <= end && day <= today) counts[day] ?: 0L else 0L
                }
            add(LimitPeriod(date, last, count, habit.limit, last <= end && last < today))
            date = addIsoDays(date, width)
        }
    }
}

internal fun HabitDatabase.adjustSlips(
    uid: String,
    day: String,
    delta: Int,
) = transaction {
    val row = checkInSnapshot(uid, day)
    if (row != null && row.slip_count == 0L) return@transaction
    val count = (row?.slip_count ?: 0L) + delta
    if (count > 0 && row != null) {
        schemaQueries.updateSlipCount(count, row.uid)
    } else if (count > 0) {
        schemaQueries.upsertCheckInRow(newCheckInUid(uid, day), uid, day, "skipped", null, count)
    } else if (row != null) {
        schemaQueries.deleteCheckInRow(row.uid)
    }
}
