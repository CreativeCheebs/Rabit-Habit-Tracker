package app.habitlab.ui

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import app.habitlab.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Device-only habit reminders: settings in SharedPreferences, one inexact alarm per habit
 * (setAndAllowWhileIdle, no exact-alarm permission), one gentle notification at most per day.
 */
internal object HabitReminders {
    const val CHANNEL_ID = "habit_reminders"
    private const val PREFS = "habit_reminders"
    private const val TIME_PREFIX = "time:"
    private const val HANDLED_PREFIX = "handled:"
    private const val ASKED_PERMISSION = "asked_notification_permission"
    private const val EXTRA_DAY = "day"
    private const val URI_SCHEME = "rabit-reminder"
    private const val DATABASE_NAME = "habitlab.db"
    private const val READ_RETRY_DELAY_MS = 2_000L
    private const val NOTIFICATION_ID_PREFIX = "nid:"
    private const val NEXT_NOTIFICATION_ID = "next_nid"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Minute of day for this habit's reminder, or null when it is off. */
    fun minuteFor(
        context: Context,
        habitUid: String,
    ): Int? = prefs(context).getInt(TIME_PREFIX + habitUid, -1).takeIf { it in 0 until 24 * 60 }

    /** Turns a reminder on at [minute], changes its time, or turns it off with null. */
    fun setReminder(
        context: Context,
        habitUid: String,
        minute: Int?,
    ) {
        if (minute == null) {
            // The handled day is kept, so switching off and on again cannot nudge twice in one day.
            prefs(context).edit().remove(TIME_PREFIX + habitUid).apply()
            alarmManager(context).cancel(alarmIntent(context, habitUid, ""))
            context.getSystemService(NotificationManager::class.java).cancel(notificationId(context, habitUid))
        } else {
            prefs(context).edit().putInt(TIME_PREFIX + habitUid, minute).apply()
            schedule(context, habitUid)
        }
    }

    fun askedPermission(context: Context): Boolean = prefs(context).getBoolean(ASKED_PERMISSION, false)

    fun markPermissionAsked(context: Context) = prefs(context).edit().putBoolean(ASKED_PERMISSION, true).apply()

    fun notificationsEnabled(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** Re-arms every saved reminder; used after boot, app update, clock or time-zone change, and app open. */
    fun rescheduleAll(context: Context) {
        prefs(context)
            .all
            .keys
            .filter { it.startsWith(TIME_PREFIX) }
            .forEach { schedule(context, it.removePrefix(TIME_PREFIX)) }
    }

    /** Arms this habit's next alarm from the current local date and time. Replaces any earlier alarm. */
    fun schedule(
        context: Context,
        habitUid: String,
    ) {
        val minute = minuteFor(context, habitUid) ?: return
        val now = java.time.LocalDateTime.now()
        val day =
            nextReminderDay(
                today = now.toLocalDate().toString(),
                nowMinute = now.hour * 60 + now.minute,
                reminderMinute = minute,
                handledDay = prefs(context).getString(HANDLED_PREFIX + habitUid, null),
            )
        val at =
            LocalDate
                .parse(day)
                .atTime(LocalTime.of(minute / 60, minute % 60))
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        alarmManager(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(context, habitUid, day))
    }

    /** Runs when an alarm fires, off the main thread: decides, maybe posts, then schedules tomorrow. */
    fun onAlarm(
        context: Context,
        habitUid: String,
        intendedDay: String,
    ) {
        if (minuteFor(context, habitUid) == null) return
        val today = LocalDate.now().toString()
        // One retry: the database can be briefly unreadable (mid-restore or locked). Stays well under the 10 s receiver limit.
        val snapshot =
            readHabit(context, habitUid, today) ?: run {
                Thread.sleep(READ_RETRY_DELAY_MS)
                readHabit(context, habitUid, today)
            }
        if (snapshot != null && (!snapshot.facts.habitExists || snapshot.facts.archived)) {
            setReminder(context, habitUid, null)
            return
        }
        val handled = prefs(context).getString(HANDLED_PREFIX + habitUid, null)
        if (snapshot != null && shouldNotify(intendedDay, today, handled, snapshot.facts) && notificationsEnabled(context)) {
            post(context, habitUid, snapshot.title)
        }
        // Today counts as handled only after a successful read; an unreadable database leaves it open.
        if (snapshot != null && intendedDay == today) prefs(context).edit().putString(HANDLED_PREFIX + habitUid, today).apply()
        schedule(context, habitUid)
    }

    private class HabitSnapshot(
        val title: String,
        val facts: ReminderFacts,
    )

    /**
     * Reads the habit read-only, straight from the app database file, so a receiver never creates or migrates it.
     * Returns null when the database is missing or unreadable (for example mid-restore); the nudge is then skipped.
     */
    private fun readHabit(
        context: Context,
        habitUid: String,
        today: String,
    ): HabitSnapshot? {
        val file = context.getDatabasePath(DATABASE_NAME)
        if (!file.exists()) return null
        return runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val row =
                    db.rawQuery("SELECT title, archived FROM habit WHERE uid = ?", arrayOf(habitUid)).use { c ->
                        if (c.moveToFirst()) c.getString(0) to (c.getLong(1) != 0L) else null
                    } ?: return@use HabitSnapshot("", ReminderFacts(false, false, false, false))
                val logged =
                    db.rawQuery("SELECT 1 FROM check_in WHERE habit_uid = ? AND day = ? LIMIT 1", arrayOf(habitUid, today)).use {
                        it.moveToFirst()
                    }
                // Same run the Today screen shows: newest active run (start date, then uid) that has not ended.
                val run =
                    db
                        .rawQuery(
                            "SELECT uid, start_date, duration_days FROM run WHERE status = 'active' ORDER BY start_date DESC, uid DESC",
                            null,
                        ).use { c ->
                            var found: Triple<String, String, Int>? = null
                            while (found == null && c.moveToNext()) {
                                val start = c.getString(1)
                                val days = c.getInt(2)
                                if (start.isNotBlank() && today <= addIsoDays(start, days - 1)) found = Triple(c.getString(0), start, days)
                            }
                            found
                        }
                val inRun =
                    run != null &&
                        runCoversDay(run.second, run.third, today) &&
                        db
                            .rawQuery(
                                "SELECT 1 FROM run_habit WHERE run_uid = ? AND habit_uid = ? LIMIT 1",
                                arrayOf(run.first, habitUid),
                            ).use { it.moveToFirst() }
                HabitSnapshot(row.first, ReminderFacts(true, row.second, inRun, logged))
            }
        }.getOrNull()
    }

    private fun post(
        context: Context,
        habitUid: String,
        title: String,
    ) {
        ensureChannel(context)
        val launch =
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                // Bring the existing task forward like the launcher does; CLEAR_TOP would recreate it and drop unsaved drafts.
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            } ?: return
        val open =
            PendingIntent.getActivity(
                context,
                notificationId(context, habitUid),
                launch,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val notification =
            Notification
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_reminder)
                .setContentTitle(title)
                .setContentText(REMINDER_TEXT)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
        val manager = context.getSystemService(NotificationManager::class.java)
        runCatching { manager.notify(notificationId(context, habitUid), notification) }
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Habit reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "One gentle nudge a day for habits you chose."
            },
        )
    }

    fun habitUidOf(intent: Intent): String? = intent.data?.takeIf { it.scheme == URI_SCHEME }?.schemeSpecificPart

    fun dayOf(intent: Intent): String = intent.getStringExtra(EXTRA_DAY).orEmpty()

    /** A stable, collision-free id per habit: handed out from a counter once and remembered. */
    @Synchronized
    private fun notificationId(
        context: Context,
        habitUid: String,
    ): Int {
        val store = prefs(context)
        val key = NOTIFICATION_ID_PREFIX + habitUid
        if (store.contains(key)) return store.getInt(key, 0)
        val id = store.getInt(NEXT_NOTIFICATION_ID, 1)
        store
            .edit()
            .putInt(key, id)
            .putInt(NEXT_NOTIFICATION_ID, id + 1)
            .apply()
        return id
    }

    private fun alarmManager(context: Context) = context.getSystemService(AlarmManager::class.java)

    /** The habit uid lives in the data URI so each habit has its own PendingIntent; extras alone would collide. */
    private fun alarmIntent(
        context: Context,
        habitUid: String,
        day: String,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderAlarmReceiver::class.java)
                .setData(Uri.fromParts(URI_SCHEME, habitUid, null))
                .putExtra(EXTRA_DAY, day),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
