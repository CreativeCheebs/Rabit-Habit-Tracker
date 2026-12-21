package app.habitlab.ui

import app.habitlab.db.HabitDatabase
import app.habitlab.db.Run

/** Device-local UI preferences, kept in sync_meta; these keys are never synced. */
internal const val PREF_DENSE_LAYOUT = "ui_dense_layout"
internal const val PREF_THEME_MODE = "ui_theme_mode"
internal const val PREF_ACCENT = "ui_accent"
internal const val PREF_STYLE = "ui_style"
internal const val PREF_HIDE_POINTS = "ui_hide_points"
internal const val PREF_REDUCE_MOTION = "ui_reduce_motion"
internal const val PREF_SIMPLE_QUICK_LOG = "ui_simple_quick_log"
internal const val PREF_CURRENT_RUN = "ui_current_run"
internal const val PREF_SCREEN_ORDER = "ui_screen_order"
internal const val PREF_HIDDEN_SCREENS = "ui_hidden_screens"
private const val ICON_PREFIX = "habit_icon:"
private const val SHARE_PREFIX = "habit_share:"
internal const val PREF_SHARE_HABITS = "ui_share_habit_completion"
internal const val PREF_SHARE_TODAY = "ui_share_today_completion"
internal const val PREF_SHARE_RUN = "ui_share_run_completion"
internal const val PREF_SHARE_FULL_RUN = "ui_share_full_run_completion"

internal fun HabitDatabase.pref(key: String): String? = schemaQueries.selectMetaValue(key).executeAsOneOrNull()

internal fun HabitDatabase.setPref(
    key: String,
    value: String,
) = schemaQueries.upsertMetaValue(key, value)

internal fun HabitDatabase.isHabitShareable(habitUid: String): Boolean = pref(SHARE_PREFIX + habitUid) == "1"

internal fun HabitDatabase.setHabitShareable(
    habitUid: String,
    shareable: Boolean,
) = setPref(SHARE_PREFIX + habitUid, if (shareable) "1" else "0")

internal fun HabitDatabase.isRunEnded(
    run: app.habitlab.db.Run,
    today: String,
): Boolean {
    if (run.start_date.isBlank() || today.isBlank()) return false
    val days = run.duration_days.toInt()
    val end = addIsoDays(run.start_date, days - 1)
    return today > end
}

internal fun Run.canLogOn(
    day: String,
    today: String,
): Boolean {
    val end = addIsoDays(start_date, duration_days.toInt() - 1)
    return day in start_date..minOf(end, today) && (status == "active" || today > end)
}

internal fun HabitDatabase.currentRun(today: String? = null): app.habitlab.db.Run? {
    val runs = schemaQueries.selectRuns().executeAsList()
    val active =
        runs
            .filter { it.status == "active" }
            .sortedWith(compareByDescending<app.habitlab.db.Run> { it.start_date }.thenByDescending { it.uid })
    if (today != null) {
        val ongoing = active.firstOrNull { !isRunEnded(it, today) }
        if (ongoing != null) return ongoing
    }
    return active.firstOrNull() ?: runs.firstOrNull()
}

internal fun HabitDatabase.activeRuns(today: String? = null) =
    schemaQueries.selectRuns().executeAsList().filter {
        it.status == "active" && (today == null || !isRunEnded(it, today))
    }

/** Resolve old or concurrently synced parallel runs without deleting their habits or check-ins. */
internal fun HabitDatabase.ensureSingleActiveRun(): Int {
    val active = activeRuns().sortedWith(compareByDescending<app.habitlab.db.Run> { it.start_date }.thenByDescending { it.uid })
    if (active.size <= 1) return 0
    transaction {
        active.drop(1).forEach { schemaQueries.stopRun(it.uid) }
    }
    return active.size - 1
}

/** Switch to an existing run in one transaction; retain all rows and check-in history. */
internal fun HabitDatabase.activateExistingRun(runUid: String): Boolean {
    val target = schemaQueries.selectRunByUid(runUid).executeAsOneOrNull() ?: return false
    if (target.status == "active") return true
    if (target.status != "stopped") return false
    transaction {
        activeRuns().forEach { schemaQueries.stopRun(it.uid) }
        schemaQueries.activateRun(runUid)
        setPref(PREF_CURRENT_RUN, runUid)
    }
    return true
}

/** Delete only the run and its links; habits and dated check-ins may be shared. */
internal fun HabitDatabase.deleteRunKeepingHabits(runUid: String) {
    transaction {
        schemaQueries.selectRunLinks(runUid).executeAsList().forEach { schemaQueries.deleteRunHabitRow(it.uid) }
        schemaQueries.deleteRunRow(runUid)
        if (pref(PREF_CURRENT_RUN) == runUid) setPref(PREF_CURRENT_RUN, "")
    }
}

internal fun duplicateHabitTitle(names: List<String>): String? {
    val seen = mutableSetOf<String>()
    for (name in names) {
        val normalized = name.trim().replace(Regex("\\s+"), " ").lowercase()
        if (normalized.isNotEmpty() && !seen.add(normalized)) return name.trim()
    }
    return null
}

internal fun HabitDatabase.habitIcon(habitUid: String): String = pref(ICON_PREFIX + habitUid).orEmpty()

internal fun HabitDatabase.setHabitIcon(
    habitUid: String,
    icon: String,
) {
    if (icon.isNotBlank()) setPref(ICON_PREFIX + habitUid, icon)
}

private const val COLOR_PREFIX = "habit_color:"

internal fun HabitDatabase.habitColor(habitUid: String): String = pref(COLOR_PREFIX + habitUid).orEmpty()

internal fun HabitDatabase.setHabitColor(
    habitUid: String,
    color: String,
) = setPref(COLOR_PREFIX + habitUid, color)
