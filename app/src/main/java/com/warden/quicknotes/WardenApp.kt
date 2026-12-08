package com.warden.quicknotes

import android.app.Application
import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.warden.quicknotes.backup.BackupManager
import com.warden.quicknotes.backup.Exporter
import com.warden.quicknotes.data.AppDatabase
import com.warden.quicknotes.data.DraftStore
import com.warden.quicknotes.data.NoteRepository
import com.warden.quicknotes.data.SettingsStore
import com.warden.quicknotes.data.TaskRepository
import com.warden.quicknotes.reminders.ReminderScheduler
import com.warden.quicknotes.security.AppLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Basit elle bağımlılık kurulumu: tek veri tabanı, tek depo; tüm ekranlar bunu paylaşır. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = AppDatabase.build(context)
    val settings = SettingsStore(context)
    val drafts = DraftStore(context)
    val notes = NoteRepository(context, db)
    val reminders = ReminderScheduler(context)
    val tasks = TaskRepository(db, reminders)
    val backup = BackupManager(context, db, notes)
    val exporter = Exporter(context, notes)
    val lock = AppLock(settings)
}

class WardenApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderScheduler.ensureChannel(this)
        container.appScope.launch {
            val s = container.settings.current()
            BackupManager.schedule(this@WardenApp, s.autoBackup)
            container.notes.purgeTrash(s.trashDays)
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) = container.lock.onBackground()
            override fun onStart(owner: LifecycleOwner) {
                container.appScope.launch { container.lock.onForeground() }
            }
        })
    }
}

val Context.container: AppContainer get() = (applicationContext as WardenApp).container
