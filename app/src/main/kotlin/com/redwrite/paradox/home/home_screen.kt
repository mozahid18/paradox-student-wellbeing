package com.redwrite.paradox.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redwrite.paradox.home.focus.ActiveFocusSession
import com.redwrite.paradox.home.focus.FocusTimerCard
import com.redwrite.paradox.home.todo.TodayTasksCard
import com.redwrite.paradox.home.todo.TodoTask

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    isAccessibilityEnabled: Boolean,
    tasks: List<TodoTask>,
    activeFocusSession: ActiveFocusSession?,
    onToggleTask: (TodoTask) -> Unit,
    onOpenTodoScreen: () -> Unit,
    onOpenFocusScreen: () -> Unit,
    onRefreshStatus: () -> Unit,
    onOpenDebugConsole: () -> Unit,
    onOpenBlocker: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Paradox",
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                        )
                        Text(
                            text = "Student Wellbeing",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenDebugConsole) {
                        Icon(
                            imageVector = Icons.Default.BugReport,
                            contentDescription = "Debug Console",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!isAccessibilityEnabled) {
                item {
                    StatusBanner(
                        isActive = false,
                        onRefreshStatus = onRefreshStatus,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    )
                }
            }

            item {
                TodayTasksCard(
                    tasks = tasks,
                    onToggleTask = onToggleTask,
                    onOpenTodo = onOpenTodoScreen,
                )
            }

            item {
                Text(
                    text = "Features",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp),
                )
            }

            // Focus Timer — Features list-এর প্রথম card
            item {
                FocusTimerCard(
                    activeSession = activeFocusSession,
                    onOpenFocus = onOpenFocusScreen,
                )
            }

            item {
                FeatureCard(
                    icon = Icons.Default.PlayCircle,
                    iconTint = Color(0xFFE53935),
                    iconBg = Color(0xFFE53935).copy(alpha = 0.12f),
                    title = "Focus Mode",
                    subtitle = "Block YouTube Shorts & Facebook Reels",
                    onClick = onOpenBlocker,
                )
            }

            item {
                FeatureCard(
                    icon = Icons.Default.Security,
                    iconTint = Color(0xFF1E88E5),
                    iconBg = Color(0xFF1E88E5).copy(alpha = 0.12f),
                    title = "Permissions",
                    subtitle = "Manage accessibility & other permissions",
                    onClick = onOpenPermissions,
                )
            }

            item {
                Text(
                    text = "More wellbeing features coming soon: streak tracking, DND mode, focus timer.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun StatusBanner(
    isActive: Boolean,
    onRefreshStatus: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    val bg = if (isActive)
        MaterialTheme.colorScheme.tertiaryContainer
    else
        MaterialTheme.colorScheme.errorContainer
    val fg = if (isActive)
        MaterialTheme.colorScheme.onTertiaryContainer
    else
        MaterialTheme.colorScheme.onErrorContainer

    Surface(
        onClick = {
            if (isActive) onRefreshStatus() else onOpenAccessibilitySettings()
        },
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isActive) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isActive) "Service Active" else "Service Inactive",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = fg,
                )
                Text(
                    text = if (isActive)
                        "Tap to refresh status"
                    else
                        "Tap to enable accessibility",
                    fontSize = 12.sp,
                    color = fg.copy(alpha = 0.75f),
                )
            }
        }
    }
}

@Composable
private fun FeatureCard(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}