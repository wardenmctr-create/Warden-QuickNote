package com.warden.quicknotes.data

import com.warden.quicknotes.domain.Dates
import com.warden.quicknotes.reminders.ReminderScheduler
import kotlinx.coroutines.flow.Flow

class TaskRepository(private val db: AppDatabase, private val scheduler: ReminderScheduler) {
    private val tasks = db.tasks()
    private val habits = db.habits()

    fun observeAll(): Flow<List<TaskEntity>> = tasks.observeAll()
    fun observeForNote(noteId: String) = tasks.observeForNote(noteId)
    fun observeOpenCounts() = tasks.observeOpenCounts()

    suspend fun get(id: String) = tasks.get(id)

    suspend fun upsert(task: TaskEntity) {
        tasks.upsert(task)
        if (task.reminderAt != null && !task.completed) scheduler.schedule(task) else scheduler.cancel(task.id)
    }

    suspend fun setStatus(task: TaskEntity, status: String) {
        if (status == TaskEntity.STATUS_DONE && task.repeatRule != TaskEntity.REPEAT_NONE && task.dueAt != null) {
            // Tekrarlanan görev: geçmişe tamamlanmış kopya yazılır, görev bir sonraki tarihe taşınır.
            tasks.upsert(task.copy(id = newId(), status = TaskEntity.STATUS_DONE, completedAt = System.currentTimeMillis(), reminderAt = null, repeatRule = TaskEntity.REPEAT_NONE))
            val nextDue = Dates.nextOccurrence(task.dueAt, task.repeatRule)
            val nextReminder = task.reminderAt?.let { Dates.nextOccurrence(it, task.repeatRule) }
            upsert(task.copy(dueAt = nextDue, reminderAt = nextReminder, status = TaskEntity.STATUS_TODO, completedAt = null))
            return
        }
        upsert(task.copy(status = status, completedAt = if (status == TaskEntity.STATUS_DONE) System.currentTimeMillis() else null))
    }

    suspend fun delete(id: String) {
        scheduler.cancel(id)
        tasks.delete(id)
    }

    suspend fun rescheduleAll() {
        tasks.withPendingReminders().forEach { scheduler.schedule(it) }
    }

    // --- Alışkanlıklar ---
    fun observeHabits() = habits.observeHabits()
    fun observeHabitChecks(fromDay: Int) = habits.observeChecks(fromDay)
    suspend fun addHabit(name: String) = habits.upsertHabit(HabitEntity(name = name.trim()))
    suspend fun deleteHabit(id: String) {
        habits.deleteChecksFor(id)
        habits.deleteHabit(id)
    }

    suspend fun toggleHabit(habitId: String, day: Int, checked: Boolean) {
        if (checked) habits.insertChecks(listOf(HabitCheckEntity(habitId, day))) else habits.uncheck(habitId, day)
    }
}
