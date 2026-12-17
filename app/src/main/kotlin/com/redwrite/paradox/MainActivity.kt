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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.redwrite.paradox.debug.DebugConsoleScreen
import com.redwrite.paradox.home.HomeScreen
import com.redwrite.paradox.home.blocker.BlockerScreen
import com.redwrite.paradox.home.focus.ActiveFocusSession
import com.redwrite.paradox.home.focus.DndHelper
import com.redwrite.paradox.home.focus.FocusMode
import com.redwrite.paradox.home.focus.FocusRecommendation
import com.redwrite.paradox.home.focus.FocusRepository
import com.redwrite.paradox.home.focus.FocusScreen
import com.redwrite.paradox.home.focus.FocusSessionRecord
import com.redwrite.paradox.home.focus.FocusSessionStatus
import com.redwrite.paradox.home.focus.recommendedNext
import com.redwrite.paradox.home.permission.PermissionScreen
import com.redwrite.paradox.home.todo.TodoRepository
import com.redwrite.paradox.home.todo.TodoScreen
import com.redwrite.paradox.home.todo.TodoTask
import com.redwrite.paradox.home.todo.pruneHistory
import com.redwrite.paradox.home.todo.todayKey
import com.redwrite.paradox.notifications.ReminderScheduler
import com.redwrite.paradox.ui.theme.ComposeEmptyActivityTheme
import kotlinx.coroutines.delay
import java.util.Calendar

class MainActivity : ComponentActivity() {

    private var isAccessibilityServiceEnabled by mutableStateOf(false)
    private var todoTasks by mutableStateOf<List<TodoTask>>(emptyList())
    private var activeFocusSession by mutableStateOf<ActiveFocusSession?>(null)
    private var focusRecommendation by mutableStateOf<FocusRecommendation?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestNotificationPermissionIfNeeded()

        todoTasks = TodoRepository.load(applicationContext)
        ReminderScheduler.rescheduleAll(applicationContext, todoTasks)

        activeFocusSession = FocusRepository.loadActiveSession(applicationContext)
        activeFocusSession?.let { session ->
            if (session.status == FocusSessionStatus.ACTIVE) {
                val elapsed = System.currentTimeMillis() - session.startTimeMillis
                val total = session.durationMinutes * 60_000L
                if (elapsed >= total) {
                    createFocusTask(session)
                    var updated = session.copy(status = FocusSessionStatus.AWAITING_REFLECTION)
                    if (session.dndEnabled && session.previousInterruptionFilter != null) {
                        DndHelper.restoreDnd(this, session.previousInterruptionFilter)
                        updated = updated.copy(
                            dndEnabled = false,
                            previousInterruptionFilter = null,
                        )
                    }
                    activeFocusSession = updated
                    FocusRepository.saveActiveSession(applicationContext, updated)
                }
            }
        }

        setContent {
            ComposeEmptyActivityTheme {
                var currentScreen by rememberSaveable { mutableStateOf(AppScreen.HOME) }

                // Global timer watcher
                val currentSession = activeFocusSession
                LaunchedEffect(currentSession?.id, currentSession?.status) {
                    if (currentSession != null && currentSession.status == FocusSessionStatus.ACTIVE) {
                        val total = currentSession.durationMinutes * 60_000L
                        while (true) {
                            val elapsed = System.currentTimeMillis() - currentSession.startTimeMillis
                            if (elapsed >= total) {
                                completeFocusTimer()
                                break
                            }
                            delay(500)
                        }
                    }
                }

                BackHandler(enabled = currentScreen != AppScreen.HOME) {
                    currentScreen = AppScreen.HOME
                }

                // ── Animated screen switcher
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        val fromDepth = screenDepth[initialState] ?: 0
                        val toDepth = screenDepth[targetState] ?: 0
                        val isForward = toDepth >= fromDepth

                        val enter = if (isForward) {
                            slideInHorizontally(
                                initialOffsetX = { it },
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                            ) + fadeIn(tween(300, easing = FastOutSlowInEasing))
                        } else {
                            slideInHorizontally(
                                initialOffsetX = { -it / 4 },
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                            ) + fadeIn(tween(300, easing = FastOutSlowInEasing))
                        }

                        val exit = if (isForward) {
                            slideOutHorizontally(
                                targetOffsetX = { -it / 4 },
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                            ) + fadeOut(tween(300, easing = FastOutSlowInEasing))
                        } else {
                            slideOutHorizontally(
                                targetOffsetX = { it },
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                            ) + fadeOut(tween(300, easing = FastOutSlowInEasing))
                        }

                        (enter togetherWith exit).using(SizeTransform(clip = false))
                    },
                    // KEY FIX: Theme-aware background.
                    // During the fade transition, both screens are semi-transparent.
                    // This modifier paints the container with MaterialTheme's
                    // background color → correct in BOTH light and dark mode.
                    // Previously the underlying Android window background (always
                    // white) bled through, causing a white flash in dark mode.
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    label = "screen_transition",
                ) { screen ->
                    when (screen) {
                        AppScreen.HOME -> HomeScreen(
                            isAccessibilityEnabled = isAccessibilityServiceEnabled,
                            tasks = todoTasks,
                            activeFocusSession = activeFocusSession,
                            onToggleTask = { toggleTask(it) },
                            onOpenTodoScreen = { currentScreen = AppScreen.TODO },
                            onOpenFocusScreen = { currentScreen = AppScreen.FOCUS },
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

                        AppScreen.FOCUS -> FocusScreen(
                            activeSession = activeFocusSession,
                            recommendation = focusRecommendation,
                            onBack = { currentScreen = AppScreen.HOME },
                            onStartSession = { mode, duration, dnd ->
                                startFocusSession(mode, duration, dnd)
                            },
                            onCancelSession = { cancelFocusSession() },
                            onSaveReflection = { reflection, checklist ->
                                saveReflectionAndClear(reflection, checklist)
                            },
                            onDismissRecommendation = { focusRecommendation = null },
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
    }

    // ── Focus session handlers

    private fun startFocusSession(mode: FocusMode, durationMinutes: Int, dndEnabled: Boolean) {
        focusRecommendation = null

        var previousFilter: Int? = null
        var dndActuallyEnabled = false
        if (dndEnabled && DndHelper.isAccessGranted(this)) {
            previousFilter = DndHelper.enableDnd(this)
            dndActuallyEnabled = previousFilter != null
        }
        val session = ActiveFocusSession(
            mode = mode,
            durationMinutes = durationMinutes,
            startTimeMillis = System.currentTimeMillis(),
            dndEnabled = dndActuallyEnabled,
            previousInterruptionFilter = previousFilter,
            status = FocusSessionStatus.ACTIVE,
        )
        activeFocusSession = session
        FocusRepository.saveActiveSession(applicationContext, session)
    }

    private fun completeFocusTimer() {
        val session = activeFocusSession ?: return
        if (session.status != FocusSessionStatus.ACTIVE) return

        createFocusTask(session)

        var updated = session.copy(status = FocusSessionStatus.AWAITING_REFLECTION)
        if (session.dndEnabled && session.previousInterruptionFilter != null) {
            DndHelper.restoreDnd(this, session.previousInterruptionFilter)
            updated = updated.copy(dndEnabled = false, previousInterruptionFilter = null)
        }
        activeFocusSession = updated
        FocusRepository.saveActiveSession(applicationContext, updated)
    }

    private fun cancelFocusSession() {
        val session = activeFocusSession ?: return
        if (session.dndEnabled && session.previousInterruptionFilter != null) {
            DndHelper.restoreDnd(this, session.previousInterruptionFilter)
        }
        if (session.status == FocusSessionStatus.AWAITING_REFLECTION) {
            val record = FocusSessionRecord(
                id = session.id,
                mode = session.mode,
                durationMinutes = session.durationMinutes,
                completedAtMillis = System.currentTimeMillis(),
                reflection = "",
                checklist = emptyList(),
            )
            FocusRepository.appendHistory(applicationContext, record)

            focusRecommendation = FocusRecommendation(
                lastMode = session.mode,
                lastDurationMinutes = session.durationMinutes,
                recommendedMode = session.mode.recommendedNext(),
            )
        }
        activeFocusSession = null
        FocusRepository.saveActiveSession(applicationContext, null)
    }

    private fun saveReflectionAndClear(reflection: String, checklist: List<String>) {
        val session = activeFocusSession ?: return

        val record = FocusSessionRecord(
            id = session.id,
            mode = session.mode,
            durationMinutes = session.durationMinutes,
            completedAtMillis = System.currentTimeMillis(),
            reflection = reflection,
            checklist = checklist,
        )
        FocusRepository.appendHistory(applicationContext, record)

        focusRecommendation = FocusRecommendation(
            lastMode = session.mode,
            lastDurationMinutes = session.durationMinutes,
            recommendedMode = session.mode.recommendedNext(),
        )

        activeFocusSession = null
        FocusRepository.saveActiveSession(applicationContext, null)
    }

    private fun createFocusTask(session: ActiveFocusSession) {
        try {
            val cal = Calendar.getInstance().apply { timeInMillis = session.startTimeMillis }
            val rawStart = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val startMin = rawStart.coerceIn(0, 1438)
            val endMin = (rawStart + session.durationMinutes).coerceIn(startMin + 1, 1439)
            val today = todayKey()
            val title = "${session.mode.label} · ${session.durationMinutes}m focus"

            val exists = todoTasks.any {
                it.title == title &&
                it.oneDayDate == today &&
                it.startMinutes == startMin &&
                it.endMinutes == endMin &&
                it.isCompletedOn(today)
            }
            if (exists) return

            val task = TodoTask(
                title = title,
                startMinutes = startMin,
                endMinutes = endMin,
                isDaily = false,
                oneDayDate = today,
                completedDates = listOf(today),
                reminderMinutesBefore = 0,
            )
            todoTasks = todoTasks + task
            TodoRepository.save(applicationContext, todoTasks)
        } catch (e: Exception) {
            // Graceful failure — no crash
        }
    }

    // ── Notification permission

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

    // ── Todo handlers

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

private enum class AppScreen { HOME, TODO, FOCUS, BLOCKER, PERMISSION, DEBUG }

private val screenDepth: Map<AppScreen, Int> = mapOf(
    AppScreen.HOME to 0,
    AppScreen.TODO to 1,
    AppScreen.FOCUS to 1,
    AppScreen.BLOCKER to 1,
    AppScreen.PERMISSION to 1,
    AppScreen.DEBUG to 1,
)