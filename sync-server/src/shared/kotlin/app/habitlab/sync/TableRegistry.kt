package app.habitlab.sync

// Parent tables precede their children. Checked against SQLite in MigrationTest.
internal enum class ColType { TEXT, INT, REAL }

internal data class Col(
    val name: String,
    val type: ColType,
    val nullable: Boolean = false,
)

internal val tableCols: Map<String, List<Col>> =
    mapOf(
        "habit" to
            listOf(
                Col("uid", ColType.TEXT),
                Col("title", ColType.TEXT),
                Col("group_name", ColType.TEXT),
                Col("iteration", ColType.INT),
                Col("impact_points", ColType.INT),
                Col("recurrence_type", ColType.TEXT),
                Col("recurrence_value", ColType.INT),
                Col("archived", ColType.INT),
            ),
        "run" to
            listOf(
                Col("uid", ColType.TEXT),
                Col("name", ColType.TEXT),
                Col("start_date", ColType.TEXT),
                Col("duration_days", ColType.INT),
                Col("status", ColType.TEXT),
                Col("copied_from_uid", ColType.TEXT, nullable = true),
            ),
        "goal" to
            listOf(
                Col("uid", ColType.TEXT),
                Col("description", ColType.TEXT),
                Col("start_date", ColType.TEXT),
                Col("target_date", ColType.TEXT, nullable = true),
                Col("progress", ColType.REAL),
            ),
        "tracker" to
            listOf(
                Col("uid", ColType.TEXT),
                Col("name", ColType.TEXT),
                Col("unit", ColType.TEXT),
                Col("cadence", ColType.TEXT),
            ),
        "run_habit" to listOf(Col("uid", ColType.TEXT), Col("run_uid", ColType.TEXT), Col("habit_uid", ColType.TEXT)),
        "check_in" to
            listOf(
                Col("uid", ColType.TEXT),
                Col("habit_uid", ColType.TEXT),
                Col("day", ColType.TEXT),
                Col("state", ColType.TEXT),
                Col("comment", ColType.TEXT, nullable = true),
                Col("slip_count", ColType.INT),
            ),
        "tracker_entry" to
            listOf(
                Col("uid", ColType.TEXT),
                Col("tracker_uid", ColType.TEXT),
                Col("recorded_at", ColType.TEXT),
                Col("value", ColType.REAL),
                Col("note", ColType.TEXT, nullable = true),
            ),
    )
