package com.redwrite.paradox.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.redwrite.paradox.home.todo.TodoRepository
import com.redwrite.paradox.home.todo.todayKey

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_TASK_REMINDER) return

        val taskId = intent.getStringExtra("task_id") ?: return

        // FIXED: DB থেকে fresh task load — deletion/completion check
        val tasks = TodoRepository.load(context)
        val task = tasks.find { it.id == taskId } ?: return  // deleted → skip

        val today = todayKey()
        if (task.isCompletedOn(today)) {
            // Completed → notification skip, তবে daily হলে পরের দিনের alarm schedule
            if (task.isDaily) {
                ReminderScheduler.scheduleTask(context, task)
            }
            return
        }

        NotificationHelper.showTaskReminder(context, task)

        // Daily task → reschedule for next day
        if (task.isDaily) {
            ReminderScheduler.scheduleTask(context, task)
        }
    }
}