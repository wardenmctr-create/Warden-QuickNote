package com.warden.quicknotes.domain

import com.warden.quicknotes.data.TaskEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object Dates {
    private val tr = Locale("tr", "TR")

    fun dayKey(millis: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    fun dayKey(c: Calendar): Int = dayKey(c.timeInMillis)

    fun today(): Int = dayKey(System.currentTimeMillis())

    fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun dayKeyToMillis(key: Int): Long = Calendar.getInstance().apply {
        clear()
        set(key / 10000, (key / 100) % 100 - 1, key % 100)
    }.timeInMillis

    fun addDays(key: Int, days: Int): Int = dayKey(Calendar.getInstance().apply {
        timeInMillis = dayKeyToMillis(key); add(Calendar.DAY_OF_MONTH, days)
    })

    fun nextOccurrence(millis: Long, rule: String): Long {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        val now = System.currentTimeMillis()
        do {
            when (rule) {
                TaskEntity.REPEAT_DAILY -> c.add(Calendar.DAY_OF_MONTH, 1)
                TaskEntity.REPEAT_WEEKLY -> c.add(Calendar.WEEK_OF_YEAR, 1)
                TaskEntity.REPEAT_MONTHLY -> c.add(Calendar.MONTH, 1)
                else -> return millis
            }
        } while (c.timeInMillis < now)
        return c.timeInMillis
    }

    fun repeatLabel(rule: String) = when (rule) {
        TaskEntity.REPEAT_DAILY -> "Her gün"
        TaskEntity.REPEAT_WEEKLY -> "Her hafta"
        TaskEntity.REPEAT_MONTHLY -> "Her ay"
        else -> "Tekrar yok"
    }

    fun formatDate(millis: Long): String = SimpleDateFormat("d MMM yyyy", tr).format(millis)
    fun formatDateTime(millis: Long): String = SimpleDateFormat("d MMM yyyy HH:mm", tr).format(millis)
    fun formatTime(millis: Long): String = SimpleDateFormat("HH:mm", tr).format(millis)
    fun formatMonth(millis: Long): String = SimpleDateFormat("LLLL yyyy", tr).format(millis).replaceFirstChar { it.titlecase(tr) }
    fun formatWeekday(millis: Long): String = SimpleDateFormat("EEEE, d MMMM", tr).format(millis).replaceFirstChar { it.titlecase(tr) }
    fun shortWeekday(millis: Long): String = SimpleDateFormat("EEE", tr).format(millis)

    /** Listelerde kısa göreli tarih. */
    fun relative(millis: Long, now: Long = System.currentTimeMillis()): String {
        val diff = now - millis
        return when {
            diff < 60_000 -> "Az önce"
            diff < 3600_000 -> "${diff / 60_000} dk önce"
            dayKey(millis) == dayKey(now) -> "Bugün ${formatTime(millis)}"
            dayKey(millis) == addDays(dayKey(now), -1) -> "Dün ${formatTime(millis)}"
            else -> formatDate(millis)
        }
    }

    fun priorityLabel(p: Int) = when (p) {
        3 -> "Yüksek"
        2 -> "Orta"
        1 -> "Düşük"
        else -> "Yok"
    }
}
