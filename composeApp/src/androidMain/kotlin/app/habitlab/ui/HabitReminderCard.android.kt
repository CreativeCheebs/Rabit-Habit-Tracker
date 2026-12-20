package app.habitlab.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal actual fun HabitReminderCard(habitUid: String) {
    val context = LocalContext.current
    var minute by remember(habitUid) { mutableStateOf(HabitReminders.minuteFor(context, habitUid)) }
    var notificationsOn by remember { mutableStateOf(HabitReminders.notificationsEnabled(context)) }
    var picking by remember { mutableStateOf(false) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            notificationsOn = HabitReminders.notificationsEnabled(context)
        }
    // Re-check after the user returns from system settings.
    LifecycleResumeEffect(Unit) {
        notificationsOn = HabitReminders.notificationsEnabled(context)
        onPauseOrDispose {}
    }
    // Alarms are cleared by a force-stop; opening a habit re-arms every saved reminder (idempotent).
    LaunchedEffect(Unit) { HabitReminders.rescheduleAll(context) }

    val enabled = minute != null
    val timeLabel =
        minute?.let { LocalTime.of(it / 60, it % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)) }

    fun turnOn() {
        val chosen = DEFAULT_REMINDER_MINUTE
        HabitReminders.setReminder(context, habitUid, chosen)
        minute = chosen
        val needsAsk =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        // Ask once ever, only when a reminder is first turned on; afterwards the quiet note below offers settings.
        if (needsAsk && !HabitReminders.askedPermission(context)) {
            HabitReminders.markPermissionAsked(context)
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = surface), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = enabled, role = Role.Switch) { on ->
                        if (on) {
                            turnOn()
                        } else {
                            HabitReminders.setReminder(context, habitUid, null)
                            minute = null
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Reminder", style = MaterialTheme.typography.titleMedium)
                    Text("One gentle nudge a day, at a time you pick.", color = muted, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = enabled, onCheckedChange = null)
            }
            if (enabled && timeLabel != null) {
                OutlinedButton(
                    onClick = { picking = true },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Reminder time, $timeLabel. Change time" },
                ) { Text(timeLabel) }
                if (!notificationsOn) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Notifications are off for Rabit, so this stays quiet.",
                            color = muted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Open notification settings", color = palette.accent) }
                    }
                }
            }
            Text("Saved on this phone only.", style = MaterialTheme.typography.labelSmall, color = muted)
        }
    }

    val current = minute
    if (picking && current != null) {
        val state =
            rememberTimePickerState(
                initialHour = current / 60,
                initialMinute = current % 60,
                is24Hour = DateFormat.is24HourFormat(context),
            )
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Reminder time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = state.hour * 60 + state.minute
                    HabitReminders.setReminder(context, habitUid, chosen)
                    minute = chosen
                    picking = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        )
    }
}
