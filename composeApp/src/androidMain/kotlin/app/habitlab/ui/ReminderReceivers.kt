package app.habitlab.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires one habit's reminder. Not exported: only our own PendingIntent reaches it. */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val habitUid = HabitReminders.habitUidOf(intent) ?: return
        val day = HabitReminders.dayOf(intent)
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                HabitReminders.onAlarm(app, habitUid, day)
            } finally {
                pending.finish()
            }
        }.start()
    }
}

/** Re-arms saved reminders after boot, an app update, or a clock or time-zone change. */
class ReminderRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action !in RESCHEDULE_ACTIONS) return
        HabitReminders.rescheduleAll(context.applicationContext)
    }

    private companion object {
        val RESCHEDULE_ACTIONS =
            setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
            )
    }
}
