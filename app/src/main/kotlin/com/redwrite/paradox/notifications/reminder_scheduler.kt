package com.redwrite.paradox.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.redwrite.paradox.home.todo.TodoTask
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

object ReminderScheduler {
    const val ACTION_TASK_REMINDER = "com.redwrite.paradox.ACTION_TASK_REMINDER"

    fun scheduleTask(context: Context, task: TodoTask) {
        cancelTask(context, task.id)
        if (task.reminderMinutesBefore <= 0) return

        val triggerTime = if (task.isDaily) {
            computeNextDailyTrigger(task)
        } else {
            computeOneTimeTrigger(task)
        }

        if (triggerTime <= 0 || triggerTime <= System.currentTimeMillis()) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildPendingIntent(context, task)

        val canExact = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else true
        } catch (e: Exception) {
            false
        }

        try {
            when {
                canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent,
                    )
                }
                canExact -> {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent,
                    )
                }
                else -> {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent,
                    )
                }
            }
        } catch (e: SecurityException) {
            try {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            } catch (_: Exception) { /* ignore */ }
        }
    }

    fun cancelTask(context: Context, taskId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_TASK_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            taskId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun rescheduleAll(context: Context, tasks: List<TodoTask>) {
        tasks.forEach { scheduleTask(context, it) }
    }

    private fun buildPendingIntent(context: Context, task: TodoTask): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_TASK_REMINDER
            putExtra("task_id", task.id)
        }
        return PendingIntent.getBroadcast(
            context,
            task.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * FIXED: Loop ব্যবহার করে যেকোনো সংখ্যক দিন advance করে future time পাওয়া পর্যন্ত।
     * Cross-midnight + missed reminder case সঠিকভাবে handle করে।
     */
    private fun computeNextDailyTrigger(task: TodoTask): Long {
        val cal = Calendar.getInstance()
        var reminderMinutes = task.startMinutes - task.reminderMinutesBefore
        if (reminderMinutes < 0) reminderMinutes += 24 * 60

        cal.set(Calendar.HOUR_OF_DAY, reminderMinutes / 60)
        cal.set(Calendar.MINUTE, reminderMinutes % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        var safetyCounter = 0
        while (cal.timeInMillis <= System.currentTimeMillis() && safetyCounter < 8) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
            safetyCounter++
        }
        return cal.timeInMillis
    }

    private fun computeOneTimeTrigger(task: TodoTask): Long {
        if (task.oneDayDate.isBlank()) return 0
        return try {
            val date = LocalDate.parse(task.oneDayDate)
            val reminderMinutes = task.startMinutes - task.reminderMinutesBefore
            val dateTime = date.atStartOfDay().plusMinutes(reminderMinutes.toLong())
            dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (e: Exception) {
            0
        }
    }
}