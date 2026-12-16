package com.redwrite.paradox.home.blocker

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.ThumbUp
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
import com.redwrite.paradox.features_logic.settings.BlockerPreferences
import com.redwrite.paradox.features_logic.settings.ShortsBlockMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockerScreen(
    isAccessibilityEnabled: Boolean,
    onBack: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    val context = LocalContext.current

    var ytEnabled by remember { mutableStateOf(BlockerPreferences.isYoutubeShortsEnabled(context)) }
    var ytMode by remember { mutableStateOf(BlockerPreferences.getYoutubeShortsMode(context)) }
    
    var fbEnabled by remember { mutableStateOf(BlockerPreferences.isFacebookReelsEnabled(context)) }
    var fbMode by remember { mutableStateOf(BlockerPreferences.getFacebookReelsMode(context)) }

    BackHandler(enabled = true) { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Shorts & Reels Blocker", fontWeight = FontWeight.Bold) },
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
            if (!isAccessibilityEnabled) {
                item { WarningBanner(onOpenSettings = onOpenAccessibilitySettings) }
            }

            item {
                Text(
                    text = "Blockers",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            // YouTube Shorts Card
            item {
                BlockerCard(
                    icon = Icons.Default.PlayCircle,
                    iconTint = Color(0xFFE53935),
                    iconBg = Color(0xFFE53935).copy(alpha = 0.12f),
                    title = "YouTube Shorts",
                    enabled = ytEnabled,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    mode = ytMode,
                    onToggle = { enabled ->
                        ytEnabled = enabled
                        BlockerPreferences.setYoutubeShortsEnabled(context, enabled)
                    },
                    onModeChange = { mode ->
                        ytMode = mode
                        BlockerPreferences.setYoutubeShortsMode(context, mode)
                    }
                )
            }

            // Facebook Reels Card
            item {
                BlockerCard(
                    icon = Icons.Default.ThumbUp,
                    iconTint = Color(0xFF1565C0),
                    iconBg = Color(0xFF1565C0).copy(alpha = 0.12f),
                    title = "Facebook Reels",
                    enabled = fbEnabled,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    mode = fbMode,
                    onToggle = { enabled ->
                        fbEnabled = enabled
                        BlockerPreferences.setFacebookReelsEnabled(context, enabled)
                    },
                    onModeChange = { mode ->
                        fbMode = mode
                        BlockerPreferences.setFacebookReelsMode(context, mode)
                    }
                )
            }

            item {
                Text(
                    text = "Watch First mode allows you to watch the current video. When you scroll to the next one, it will auto-back.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun BlockerCard(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    enabled: Boolean,
    isAccessibilityEnabled: Boolean,
    mode: ShortsBlockMode,
    onToggle: (Boolean) -> Unit,
    onModeChange: (ShortsBlockMode) -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isAccessibilityEnabled) iconBg else Color.Gray.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isAccessibilityEnabled) iconTint else Color.Gray,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (isAccessibilityEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Text(
                        text = "Auto-close feed",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    enabled = isAccessibilityEnabled,
                )
            }

            if (enabled && isAccessibilityEnabled) {
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(Modifier.height(12.dp))
                
                Text(
                    text = "Blocking Mode",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == ShortsBlockMode.AGGRESSIVE,
                        onClick = { onModeChange(ShortsBlockMode.AGGRESSIVE) },
                        label = { Text("Aggressive", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = mode == ShortsBlockMode.WATCH_FIRST,
                        onClick = { onModeChange(ShortsBlockMode.WATCH_FIRST) },
                        label = { Text("Watch First", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun WarningBanner(onOpenSettings: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Warning, null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Accessibility service is OFF",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "The blocker cannot work without it. Enable accessibility to activate blocking.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onOpenSettings) {
                Text("Open Accessibility Settings", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}