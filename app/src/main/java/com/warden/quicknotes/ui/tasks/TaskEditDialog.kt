package com.warden.quicknotes.ui.tasks

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.warden.quicknotes.container
import com.warden.quicknotes.data.TaskEntity
import com.warden.quicknotes.domain.Dates
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditDialog(
    initial: TaskEntity?,
    noteId: String? = null,
    parentId: String? = null,
    defaultDue: Long? = null,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (TaskEntity) -> Unit,
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var details by remember { mutableStateOf(initial?.details ?: "") }
    var priority by remember { mutableStateOf(initial?.priority ?: 0) }
    var due by remember { mutableStateOf(initial?.dueAt ?: defaultDue) }
    var reminder by remember { mutableStateOf(initial?.reminderAt != null) }
    var repeat by remember { mutableStateOf(initial?.repeatRule ?: TaskEntity.REPEAT_NONE) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(context, "Bildirim izni olmadan hatırlatıcı gösterilemez. Görev yine kaydedilir.", Toast.LENGTH_LONG).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) (if (parentId != null) "Alt görev" else "Yeni görev") else "Görevi düzenle") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Görev") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(details, { details = it }, label = { Text("Ayrıntı (isteğe bağlı)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Text("Öncelik", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..3).forEach { p -> FilterChip(priority == p, { priority = p }, { Text(Dates.priorityLabel(p)) }) }
                }
                Text("Son tarih", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickDate = true }) { Text(due?.let { Dates.formatDate(it) } ?: "Tarih seç") }
                    OutlinedButton(onClick = { pickTime = true }, enabled = due != null) { Text(due?.let { Dates.formatTime(it) } ?: "Saat") }
                    if (due != null) TextButton(onClick = { due = null; reminder = false }) { Text("Kaldır") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bu saatte hatırlat", modifier = Modifier.weight(1f))
                    Switch(checked = reminder, onCheckedChange = {
                        reminder = it
                        if (it && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }, enabled = due != null)
                }
                if (reminder && !context.container.reminders.canScheduleExact()) {
                    Text("Kesin saatli alarm izni kapalı; hatırlatıcı birkaç dakika gecikebilir.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { openExactAlarmSettings(context) }) { Text("İzni aç") }
                }
                Text("Tekrar", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(TaskEntity.REPEAT_NONE, TaskEntity.REPEAT_DAILY, TaskEntity.REPEAT_WEEKLY, TaskEntity.REPEAT_MONTHLY).forEach { r ->
                        FilterChip(repeat == r, { repeat = r }, { Text(Dates.repeatLabel(r)) }, enabled = due != null || r == TaskEntity.REPEAT_NONE)
                    }
                }
                if (due != null && title.isNotBlank()) {
                    TextButton(onClick = { addToSystemCalendar(context, title, details, due!!) }) { Text("Cihaz takvimine ekle") }
                }
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Görevi sil", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                val base = initial ?: TaskEntity(title = title, noteId = noteId, parentId = parentId)
                onSave(
                    base.copy(
                        title = title.trim(), details = details.trim(), priority = priority, dueAt = due,
                        reminderAt = if (reminder && due != null) due else null,
                        repeatRule = if (due == null) TaskEntity.REPEAT_NONE else repeat,
                    )
                )
            }) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = due?.let { toUtcDate(it) } ?: toUtcDate(System.currentTimeMillis()))
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { utc ->
                        val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
                        val c = Calendar.getInstance().apply {
                            timeInMillis = due ?: System.currentTimeMillis()
                            if (due == null) { set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0) }
                            set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH))
                            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                        }
                        due = c.timeInMillis
                    }
                    pickDate = false
                }) { Text("Tamam") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Vazgeç") } },
        ) { DatePicker(state) }
    }
    if (pickTime) {
        val c = Calendar.getInstance().apply { timeInMillis = due ?: System.currentTimeMillis() }
        val state = rememberTimePickerState(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    c.set(Calendar.HOUR_OF_DAY, state.hour); c.set(Calendar.MINUTE, state.minute); c.set(Calendar.SECOND, 0)
                    due = c.timeInMillis
                    pickTime = false
                }) { Text("Tamam") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Vazgeç") } },
        )
    }
}

private fun toUtcDate(local: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = local }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear(); set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= 31) {
        try {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Ayar ekranı açılamadı", Toast.LENGTH_SHORT).show()
        }
    }
}

/** Takvim entegrasyonu: izin istemeden cihaz takvim uygulamasının etkinlik ekranını açar. */
fun addToSystemCalendar(context: Context, title: String, details: String, start: Long) {
    val intent = Intent(Intent.ACTION_INSERT)
        .setData(CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.Events.TITLE, title)
        .putExtra(CalendarContract.Events.DESCRIPTION, details)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 3600_000L)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Takvim uygulaması bulunamadı", Toast.LENGTH_SHORT).show()
    }
}
