package com.redwrite.paradox.home.permission

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.redwrite.paradox.home.focus.DndHelper
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionScreen(
    isAccessibilityEnabled: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var notificationsEnabled by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var dndAccessGranted by remember { mutableStateOf(DndHelper.isAccessGranted(context)) }

    // Poll every 2s — user may toggle these from Settings and return.
    // Cancelled automatically when the screen leaves composition.
    LaunchedEffect(Unit) {
        while (true) {
            notificationsEnabled =
                NotificationManagerCompat.from(context).areNotificationsEnabled()
            dndAccessGranted = DndHelper.isAccessGranted(context)
            delay(2000)
        }
    }

    // NOTE: System back is handled by MainActivity's top-level BackHandler.
    // No local BackHandler is needed here — avoids redundancy and keeps
    // animation behavior consistent.

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Permissions", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = "App Permissions",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                )
            }

            item {
                PermissionRow(
                    icon = Icons.Default.Accessibility,
                    iconTint = Color(0xFF1E88E5),
                    iconBg = Color(0xFF1E88E5).copy(alpha = 0.12f),
                    title = "Accessibility Service",
                    subtitle = if (isAccessibilityEnabled)
                        "Granted — required for blocker"
                    else
                        "Required for Shorts blocker",
                    granted = isAccessibilityEnabled,
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                )
            }

            item {
                PermissionRow(
                    icon = Icons.Default.Notifications,
                    iconTint = Color(0xFF8E24AA),
                    iconBg = Color(0xFF8E24AA).copy(alpha = 0.12f),
                    title = "Notifications",
                    subtitle = if (notificationsEnabled)
                        "Granted — used for reminders"
                    else
                        "Used for task reminders",
                    granted = notificationsEnabled,
                    onClick = { openAppNotificationSettings(context) },
                )
            }

            item {
                PermissionRow(
                    icon = Icons.Default.DoNotDisturbOn,
                    iconTint = Color(0xFF43A047),
                    iconBg = Color(0xFF43A047).copy(alpha = 0.12f),
                    title = "Do Not Disturb access",
                    subtitle = if (dndAccessGranted)
                        "Granted — used for Focus Timer"
                    else
                        "Required for Focus Timer DND",
                    granted = dndAccessGranted,
                    onClick = { DndHelper.openAccessSettings(context) },
                )
            }

            item {
                Text(
                    text = "Permissions are managed by Android. Tap any row to open the relevant system settings page.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                )
            }
        }
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    context.startActivity(intent)
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (granted) Color(0xFF2E7D32) else Color(0xFFEF6C00),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}