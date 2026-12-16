package com.redwrite.paradox

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.redwrite.paradox.debug.DebugConsoleScreen
import com.redwrite.paradox.home.HomeScreen
import com.redwrite.paradox.home.blocker.BlockerScreen
import com.redwrite.paradox.home.permission.PermissionScreen
import com.redwrite.paradox.home.todo.TodoRepository
import com.redwrite.paradox.home.todo.TodoScreen
import com.redwrite.paradox.home.todo.TodoTask
import com.redwrite.paradox.home.todo.pruneHistory
import com.redwrite.paradox.home.todo.todayKey
import com.redwrite.paradox.notifications.ReminderScheduler
import com.redwrite.paradox.ui.theme.ComposeEmptyActivityTheme

class MainActivity : ComponentActivity() {

    private var isAccessibilityServiceEnabled by mutableStateOf(false)
    private var todoTasks by mutableStateOf<List<TodoTask>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestNotificationPermissionIfNeeded()

        todoTasks = TodoRepository.load(applicationContext)
        ReminderScheduler.rescheduleAll(applicationContext, todoTasks)

        setContent {
            ComposeEmptyActivityTheme {
                var currentScreen by rememberSaveable { mutableStateOf(AppScreen.HOME) }

                BackHandler(enabled = currentScreen != AppScreen.HOME) {
                    currentScreen = AppScreen.HOME
                }

                when (currentScreen) {
                    AppScreen.HOME -> HomeScreen(
                        isAccessibilityEnabled = isAccessibilityServiceEnabled,
                        tasks = todoTasks,
                        onToggleTask = { toggleTask(it) },
                        onOpenTodoScreen = { currentScreen = AppScreen.TODO },
                        onRefreshStatus = { checkAccessibilityServiceStatus() },
                        onOpenDebugConsole = { currentScreen = AppScreen.DEBUG },
                        onOpenBlocker = { currentScreen = AppScreen.BLOCKER },
                        onOpenPermissions = { currentScreen = AppScreen.PERMISSION },
                        onOpenAccessibilitySettings = { openAccessibilitySettings() },
                    )

                    AppScreen.TODO -> TodoScreen(
                        tasks = todoTasks,
                        onBack = { currentScreen = AppScreen.HOME },
                        onSaveTask = { saveTask(it) },
                        onDeleteTask = { deleteTask(it) },
                        onToggleTask = { toggleTask(it) },
                    )

                    AppScreen.BLOCKER -> BlockerScreen(
                        isAccessibilityEnabled = isAccessibilityServiceEnabled,
                        onBack = { currentScreen = AppScreen.HOME },
                        onOpenAccessibilitySettings = { openAccessibilitySettings() },
                    )

                    AppScreen.PERMISSION -> PermissionScreen(
                        isAccessibilityEnabled = isAccessibilityServiceEnabled,
                        onBack = { currentScreen = AppScreen.HOME },
                    )

                    AppScreen.DEBUG -> DebugConsoleScreen(
                        onBack = { currentScreen = AppScreen.HOME },
                    )
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQUEST_NOTIFICATION_PERMISSION,
                )
            }
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun saveTask(task: TodoTask) {
        val sanitized = task.copy(
            title = task.title.trim().take(80),
            completedDates = pruneHistory(task.completedDates),
        )
        todoTasks = if (todoTasks.any { it.id == sanitized.id }) {
            todoTasks.map { if (it.id == sanitized.id) sanitized else it }
        } else {
            todoTasks + sanitized
        }
        persist()

        ReminderScheduler.scheduleTask(applicationContext, sanitized)

        if (sanitized.reminderMinutesBefore > 0 && !hasNotificationPermission()) {
            Toast.makeText(
                this,
                "Enable notifications to receive task reminders",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun deleteTask(id: String) {
        todoTasks = todoTasks.filter { it.id != id }
        persist()
        ReminderScheduler.cancelTask(applicationContext, id)
    }

    private fun toggleTask(task: TodoTask) {
        val today = todayKey()
        val newDates = if (today in task.completedDates) {
            task.completedDates - today
        } else {
            task.completedDates + today
        }
        val updated = task.copy(completedDates = pruneHistory(newDates))
        todoTasks = todoTasks.map { if (it.id == task.id) updated else it }
        persist()
    }

    private fun persist() {
        TodoRepository.save(applicationContext, todoTasks)
    }

    override fun onResume() {
        super.onResume()
        checkAccessibilityServiceStatus()
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun checkAccessibilityServiceStatus() {
        val accessibilityManager =
            getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = accessibilityManager
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)

        isAccessibilityServiceEnabled = enabledServices.any { service ->
            service.resolveInfo.serviceInfo.packageName == packageName
        }
    }

    companion object {
        private const val REQUEST_NOTIFICATION_PERMISSION = 2001
    }
}

private enum class AppScreen { HOME, TODO, BLOCKER, PERMISSION, DEBUG }