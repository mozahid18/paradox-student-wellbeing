package com.redwrite.paradox.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.redwrite.paradox.R
import com.redwrite.paradox.home.todo.TodoTask
import com.redwrite.paradox.home.todo.formatMinutes

object NotificationHelper {
    const val CHANNEL_ID = "task_reminders"
    private const val CHANNEL_NAME = "Task Reminders"
    private const val CHANNEL_DESC = "Reminders for scheduled tasks"

    private val MOTIVATIONAL_TEXTS = listOf(
        "Time to focus! You've got this.",
        "Ready to make progress? Let's go!",
        "Small steps lead to big results.",
        "This is your moment — make it count.",
        "Your future self will thank you.",
        "Stay consistent, stay strong.",
        "One task at a time.",
        "Momentum starts now!",
        "Show up for yourself today.",
        "You've got what it takes.",
    )

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = CHANNEL_DESC
                enableVibration(true)
            }
            context.getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(channel)
        }
    }

    fun showTaskReminder(context: Context, task: TodoTask) {
        ensureChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val timeRange = "${formatMinutes(task.startMinutes)} – ${formatMinutes(task.endMinutes)}"
        val motivational = MOTIVATIONAL_TEXTS.random()

        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                task.id.hashCode(),
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentText("$timeRange · $motivational")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("⏰ $timeRange\n\n$motivational")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context)
                .notify(task.id.hashCode(), notification)
        } catch (e: SecurityException) {
            // Permission revoked at fire time — silently skip
        }
    }
}