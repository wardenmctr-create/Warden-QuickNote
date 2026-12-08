package com.warden.quicknotes.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.warden.quicknotes.R
import com.warden.quicknotes.WardenApp
import com.warden.quicknotes.data.TaskEntity
import com.warden.quicknotes.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Kesin saatli hatırlatıcılar AlarmManager ile kurulur. Kesin alarm izni yoksa Android'in
 * izin verdiği esnek alarm kullanılır (birkaç dakika gecikebilir).
 */
class ReminderScheduler(private val context: Context) {
    private val alarm = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()

    fun schedule(task: TaskEntity) {
        val at = task.reminderAt ?: return
        if (at < System.currentTimeMillis() - 60_000) return
        val pi = pendingIntent(task.id)
        if (canScheduleExact()) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(taskId: String) {
        alarm.cancel(pendingIntent(taskId))
    }

    private fun pendingIntent(taskId: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_TASK, taskId)
        return PendingIntent.getBroadcast(context, taskId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val ACTION_FIRE = "com.warden.quicknotes.REMINDER"
        const val ACTION_DONE = "com.warden.quicknotes.REMINDER_DONE"
        const val EXTRA_TASK = "taskId"
        const val CHANNEL = "reminders"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Hatırlatıcılar", NotificationManager.IMPORTANCE_HIGH))
            }
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(ReminderScheduler.EXTRA_TASK) ?: return
        val app = context.applicationContext as WardenApp
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val task = app.container.tasks.get(taskId) ?: return@launch
                when (intent.action) {
                    ReminderScheduler.ACTION_DONE -> {
                        app.container.tasks.setStatus(task, TaskEntity.STATUS_DONE)
                        NotificationManagerCompat.from(context).cancel(taskId.hashCode())
                    }
                    else -> {
                        if (task.completed) return@launch
                        // Kilitli nota bağlı görevin başlığı bildirimde gösterilmez.
                        val note = task.noteId?.let { app.container.notes.get(it) }
                        val title = if (note?.locked == true) "Hatırlatıcı" else task.title
                        show(context, task, title)
                        // Tekrarlanan görevler tamamlandığında bir sonraki tarihe taşınır ve yeniden kurulur.
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun show(context: Context, task: TaskEntity, title: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ReminderScheduler.ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, task.id.hashCode(),
            Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_TASKS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val done = PendingIntent.getBroadcast(
            context, task.id.hashCode() + 1,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderScheduler.ACTION_DONE).putExtra(ReminderScheduler.EXTRA_TASK, task.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText("Warden Quick_Notes hatırlatıcısı")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Tamamlandı", done)
            .build()
        NotificationManagerCompat.from(context).notify(task.id.hashCode(), n)
    }
}

/** Cihaz yeniden başladığında alarmlar silinir; burada yeniden kurulur. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != "android.intent.action.MY_PACKAGE_REPLACED") return
        val app = context.applicationContext as WardenApp
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { app.container.tasks.rescheduleAll() } finally { pending.finish() }
        }
    }
}
