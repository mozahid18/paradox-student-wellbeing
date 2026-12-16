package com.redwrite.paradox.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.redwrite.paradox.home.todo.TodoRepository

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        try {
            val tasks = TodoRepository.load(context)
            ReminderScheduler.rescheduleAll(context, tasks)
        } catch (e: Exception) {
            // Graceful failure — no crash on boot
        }
    }
}