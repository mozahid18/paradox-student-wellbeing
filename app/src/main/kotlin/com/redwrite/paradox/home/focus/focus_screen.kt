package com.redwrite.paradox.home.focus

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

// ─────────────────────────────────────────────────────────────
// MODELS
// ─────────────────────────────────────────────────────────────

enum class FocusMode(
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
) {
    STUDY(
        label = "Study & Work",
        subtitle = "Classes, homework & projects",
        icon = Icons.Default.MenuBook,
    ),
    NAP(
        label = "Relax & Power nap",
        subtitle = "Recharge your mind and body",
        icon = Icons.Default.Bedtime,
    ),
}

fun FocusMode.recommendedNext(): FocusMode = when (this) {
    FocusMode.STUDY -> FocusMode.NAP
    FocusMode.NAP -> FocusMode.STUDY
}

enum class FocusSessionStatus { ACTIVE, AWAITING_REFLECTION }

data class ActiveFocusSession(
    val id: String = UUID.randomUUID().toString(),
    val mode: FocusMode = FocusMode.STUDY,
    val durationMinutes: Int = 30,
    val startTimeMillis: Long = System.currentTimeMillis(),
    val dndEnabled: Boolean = false,
    val previousInterruptionFilter: Int? = null,
    val status: FocusSessionStatus = FocusSessionStatus.ACTIVE,
)

data class FocusSessionRecord(
    val id: String,
    val mode: FocusMode,
    val durationMinutes: Int,
    val completedAtMillis: Long,
    val reflection: String,
    val checklist: List<String>,
)

data class FocusRecommendation(
    val lastMode: FocusMode,
    val lastDurationMinutes: Int,
    val recommendedMode: FocusMode,
)

// ─────────────────────────────────────────────────────────────
// REPOSITORY
// ─────────────────────────────────────────────────────────────

object FocusRepository {
    private const val PREFS = "paradox_focus_prefs"
    private const val KEY_ACTIVE = "active_session"
    private const val KEY_HISTORY = "history"

    fun loadActiveSession(context: Context): ActiveFocusSession? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_ACTIVE, null) ?: return null
        return try {
            val o = JSONObject(json)
            ActiveFocusSession(
                id = o.getString("id"),
                mode = try {
                    FocusMode.valueOf(o.getString("mode"))
                } catch (_: Exception) {
                    FocusMode.STUDY
                },
                durationMinutes = o.getInt("durationMinutes").coerceIn(1, 180),
                startTimeMillis = o.getLong("startTimeMillis"),
                dndEnabled = o.optBoolean("dndEnabled", false),
                previousInterruptionFilter =
                    if (o.has("previousInterruptionFilter") && !o.isNull("previousInterruptionFilter"))
                        o.getInt("previousInterruptionFilter") else null,
                status = try {
                    FocusSessionStatus.valueOf(o.optString("status", "ACTIVE"))
                } catch (_: Exception) {
                    FocusSessionStatus.ACTIVE
                },
            )
        } catch (e: Exception) {
            null
        }
    }

    fun saveActiveSession(context: Context, session: ActiveFocusSession?) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (session == null) {
            prefs.edit().remove(KEY_ACTIVE).apply()
            return
        }
        val o = JSONObject()
        o.put("id", session.id)
        o.put("mode", session.mode.name)
        o.put("durationMinutes", session.durationMinutes)
        o.put("startTimeMillis", session.startTimeMillis)
        o.put("dndEnabled", session.dndEnabled)
        if (session.previousInterruptionFilter != null) {
            o.put("previousInterruptionFilter", session.previousInterruptionFilter)
        } else {
            o.put("previousInterruptionFilter", JSONObject.NULL)
        }
        o.put("status", session.status.name)
        prefs.edit().putString(KEY_ACTIVE, o.toString()).apply()
    }

    fun loadHistory(context: Context): List<FocusSessionRecord> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        val arr = try {
            JSONArray(json)
        } catch (_: Exception) {
            return emptyList()
        }
        return (0 until arr.length()).mapNotNull { i ->
            try {
                val o = arr.getJSONObject(i)
                val checklist = o.optJSONArray("checklist")?.let { a ->
                    (0 until a.length()).mapNotNull { idx ->
                        try {
                            a.getString(idx)
                        } catch (_: Exception) {
                            null
                        }
                    }
                } ?: emptyList()
                FocusSessionRecord(
                    id = o.getString("id"),
                    mode = try {
                        FocusMode.valueOf(o.getString("mode"))
                    } catch (_: Exception) {
                        FocusMode.STUDY
                    },
                    durationMinutes = o.getInt("durationMinutes"),
                    completedAtMillis = o.getLong("completedAtMillis"),
                    reflection = o.optString("reflection", ""),
                    checklist = checklist,
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    /**
     * ID-based dedup — same session ID কখনো twice save হবে না।
     */
    fun appendHistory(context: Context, record: FocusSessionRecord) {
        val existing = loadHistory(context).toMutableList()
        existing.removeAll { it.id == record.id }
        existing.add(0, record)
        val trimmed = existing.take(50)
        val arr = JSONArray()
        trimmed.forEach { r ->
            val o = JSONObject()
            o.put("id", r.id)
            o.put("mode", r.mode.name)
            o.put("durationMinutes", r.durationMinutes)
            o.put("completedAtMillis", r.completedAtMillis)
            o.put("reflection", r.reflection)
            o.put("checklist", JSONArray(r.checklist))
            arr.put(o)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    /**
     * Returns the last CUSTOM duration (in minutes) the user entered
     * for the given mode, or null if the user has never entered a custom value.
     */
    fun getLastCustomMinutes(context: Context, mode: FocusMode): Int? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "last_custom_${mode.name}"
        if (!prefs.contains(key)) return null
        val value = prefs.getInt(key, 0)
        return if (value in 1..180) value else null
    }

    /**
     * Saves the last CUSTOM duration the user entered for the given mode.
     */
    fun saveLastCustomMinutes(context: Context, mode: FocusMode, minutes: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("last_custom_${mode.name}", minutes.coerceIn(1, 180))
            .apply()
    }
}

// ─────────────────────────────────────────────────────────────
// HELPERS
// ─────────────────────────────────────────────────────────────

private fun formatTimer(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(Locale.US, totalSeconds / 60, totalSeconds % 60)
}

private fun formatDuration(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes == 60 -> "1 hour"
    minutes % 60 == 0 -> "${minutes / 60} hours"
    else -> "${minutes / 60}h ${minutes % 60}m"
}

private fun presetsFor(mode: FocusMode): List<Int> = when (mode) {
    FocusMode.STUDY -> listOf(30, 45, 60)
    FocusMode.NAP -> listOf(10, 15, 30)
}

private fun initialSetupDuration(context: Context, mode: FocusMode): Int {
    return FocusRepository.getLastCustomMinutes(context, mode) ?: presetsFor(mode).first()
}

private fun initialRecommendationDuration(context: Context, mode: FocusMode): Int {
    return FocusRepository.getLastCustomMinutes(context, mode)
        ?: when (mode) {
            FocusMode.STUDY -> 45
            FocusMode.NAP -> 10
        }
}

// ─────────────────────────────────────────────────────────────
// TREE PALETTE
// ─────────────────────────────────────────────────────────────

private data class TreePalette(
    val trunk: Color,
    val ground: Color,
    val leafMain: Color,
    val leafTop: Color,
    val leafBack: Color,
    val sparkle: Color,
)

private fun paletteFor(mode: FocusMode): TreePalette = when (mode) {
    FocusMode.STUDY -> TreePalette(
        trunk = Color(0xFF6D4C41),
        ground = Color(0xFF8D6E63),
        leafMain = Color(0xFF4CAF50),
        leafTop = Color(0xFF43A047),
        leafBack = Color(0xFF388E3C),
        sparkle = Color(0xFFFFD54F),
    )
    FocusMode.NAP -> TreePalette(
        trunk = Color(0xFF6D4C41),
        ground = Color(0xFF8D6E63),
        leafMain = Color(0xFF9575CD),
        leafTop = Color(0xFF7E57C2),
        leafBack = Color(0xFF673AB7),
        sparkle = Color(0xFFB3E5FC),
    )
}

// ─────────────────────────────────────────────────────────────
// HOME CARD — "Focus Timer"
// ─────────────────────────────────────────────────────────────

@Composable
fun FocusTimerCard(
    activeSession: ActiveFocusSession?,
    onOpenFocus: () -> Unit,
) {
    val subtitle = when (activeSession?.status) {
        null -> "Stay focused. Grow a tree."
        FocusSessionStatus.ACTIVE -> "Focusing… tap to continue"
        FocusSessionStatus.AWAITING_REFLECTION -> "Session complete! Tap to reflect"
    }
    val accent = when (activeSession?.mode) {
        FocusMode.STUDY -> Color(0xFF43A047)
        FocusMode.NAP -> Color(0xFF7E57C2)
        null -> Color(0xFF43A047)
    }
    val icon = activeSession?.mode?.icon ?: Icons.Default.Park

    ElevatedCard(
        onClick = onOpenFocus,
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
                    .background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Focus Timer",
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

// ─────────────────────────────────────────────────────────────
// FOCUS SCREEN — Router
// ─────────────────────────────────────────────────────────────

@Composable
fun FocusScreen(
    activeSession: ActiveFocusSession?,
    recommendation: FocusRecommendation?,
    onBack: () -> Unit,
    onStartSession: (FocusMode, Int, Boolean) -> Unit,
    onCancelSession: () -> Unit,
    onSaveReflection: (String, List<String>) -> Unit,
    onDismissRecommendation: () -> Unit,
) {
    val session = activeSession

    when {
        session == null -> {
            FocusSetupScreen(
                onBack = onBack,
                onStartSession = onStartSession,
            )
            if (recommendation != null) {
                FocusRecommendationSheet(
                    recommendation = recommendation,
                    onStart = { duration ->
                        onStartSession(
                            recommendation.recommendedMode,
                            duration,
                            false,
                        )
                    },
                    onDismiss = onDismissRecommendation,
                )
            }
        }
        session.status == FocusSessionStatus.ACTIVE -> FocusActiveScreen(
            session = session,
            onCancel = onCancelSession,
        )
        else -> FocusReflectionScreen(
            session = session,
            onSave = onSaveReflection,
            onDiscard = onCancelSession,
        )
    }
}

// ─────────────────────────────────────────────────────────────
// STATE 1: SETUP
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FocusSetupScreen(
    onBack: () -> Unit,
    onStartSession: (FocusMode, Int, Boolean) -> Unit,
) {
    val context = LocalContext.current
    var selectedMode by remember { mutableStateOf(FocusMode.STUDY) }
    var durationMinutes by remember {
        mutableStateOf(initialSetupDuration(context, FocusMode.STUDY))
    }
    var dndEnabled by remember { mutableStateOf(false) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var dndAccessGranted by remember { mutableStateOf(DndHelper.isAccessGranted(context)) }

    LaunchedEffect(selectedMode) {
        durationMinutes = initialSetupDuration(context, selectedMode)
    }

    LaunchedEffect(Unit) {
        while (true) {
            dndAccessGranted = DndHelper.isAccessGranted(context)
            delay(2000)
        }
    }

    val presets = presetsFor(selectedMode)
    val customSelected = durationMinutes !in presets

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Focus Timer", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text(
                            "Focus. Grow. Reflect.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Mode",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FocusMode.values().forEach { mode ->
                    val selected = selectedMode == mode
                    Surface(
                        onClick = { selectedMode = mode },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = mode.icon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary
                                           else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = mode.subtitle,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "Duration",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { m ->
                    val selected = durationMinutes == m
                    Surface(
                        onClick = { durationMinutes = m },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${m}m",
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // ── Custom option — with pen icon when custom value is set
                Surface(
                    onClick = { showCustomDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    color = if (customSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (customSelected) "${durationMinutes}m" else "Custom",
                            fontSize = 14.sp,
                            fontWeight = if (customSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (customSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        if (customSelected) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit custom duration",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            Text(
                text = "Focus assist",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .clickable(enabled = !dndAccessGranted) {
                        DndHelper.openAccessSettings(context)
                    }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.DoNotDisturbOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Do Not Disturb",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = if (dndAccessGranted)
                            "Block notifications during focus"
                        else
                            "Tap to grant DND access",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (dndAccessGranted) {
                    Switch(
                        checked = dndEnabled,
                        onCheckedChange = { dndEnabled = it },
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = { onStartSession(selectedMode, durationMinutes, dndEnabled) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Start Session",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showCustomDialog) {
        CustomDurationDialog(
            initialMinutes = durationMinutes,
            onDismiss = { showCustomDialog = false },
            onConfirm = { newValue ->
                durationMinutes = newValue
                FocusRepository.saveLastCustomMinutes(context, selectedMode, newValue)
                showCustomDialog = false
            },
        )
    }
}

@Composable
private fun CustomDurationDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var input by remember { mutableStateOf(initialMinutes.toString()) }
    val value = input.toIntOrNull()
    val valid = value != null && value in 1..180

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Custom duration",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { newValue ->
                        if (newValue.length <= 3 && newValue.all { it.isDigit() }) {
                            input = newValue
                        }
                    },
                    label = { Text("Minutes (1–180)") },
                    singleLine = true,
                    isError = input.isNotBlank() && !valid,
                    supportingText = {
                        Text(if (valid) "Will run for $input min" else "Enter 1–180")
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { if (valid) onConfirm(value!!) },
                        enabled = valid,
                        shape = RoundedCornerShape(10.dp),
                    ) { Text("OK") }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// STATE 2: ACTIVE SESSION
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FocusActiveScreen(
    session: ActiveFocusSession,
    onCancel: () -> Unit,
) {
    val totalMs = session.durationMinutes * 60_000L
    var now by remember(session.id) { mutableStateOf(System.currentTimeMillis()) }
    var showCancelDialog by remember { mutableStateOf(false) }

    LaunchedEffect(session.id) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }

    val elapsed = (now - session.startTimeMillis).coerceAtLeast(0L)
    val remaining = (totalMs - elapsed).coerceAtLeast(0L)
    val progress = (elapsed.toFloat() / totalMs).coerceIn(0f, 1f)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = session.mode.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = session.mode.label,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { showCancelDialog = true }) {
                        Icon(Icons.Default.Close, contentDescription = "End session")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            GrowingTree(
                progress = progress,
                mode = session.mode,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp),
            )

            Spacer(Modifier.height(28.dp))

            Text(
                text = formatTimer(remaining),
                fontSize = 56.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "of ${formatDuration(session.durationMinutes)}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(24.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            )

            Spacer(Modifier.height(24.dp))

            if (session.dndEnabled) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.DoNotDisturbOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Do Not Disturb is active",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            TextButton(onClick = { showCancelDialog = true }) {
                Text(
                    text = "Give up",
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                )
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("End focus session?") },
            text = { Text("Your tree will not be saved. Continue?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        onCancel()
                    },
                ) {
                    Text("End session", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) { Text("Keep going") }
            },
        )
    }
}

// ─────────────────────────────────────────────────────────────
// GROWING TREE — Canvas drawing
// ─────────────────────────────────────────────────────────────

@Composable
private fun GrowingTree(
    progress: Float,
    mode: FocusMode,
    modifier: Modifier = Modifier,
) {
    val palette = paletteFor(mode)
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "tree_progress",
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val groundY = h * 0.88f
        val p = animatedProgress

        drawLine(
            color = palette.ground,
            start = Offset(w * 0.2f, groundY),
            end = Offset(w * 0.8f, groundY),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round,
        )

        val maxTrunkH = h * 0.5f
        val trunkH = maxTrunkH * (0.1f + 0.9f * p)
        val trunkW = 14.dp.toPx() * (0.7f + 0.3f * p)
        drawRoundRect(
            color = palette.trunk,
            topLeft = Offset(cx - trunkW / 2f, groundY - trunkH),
            size = Size(trunkW, trunkH),
            cornerRadius = CornerRadius(trunkW / 2f, trunkW / 2f),
        )

        if (p > 0.2f) {
            val fp = ((p - 0.2f) / 0.8f).coerceIn(0f, 1f)
            val trunkTopY = groundY - trunkH
            val mainR = 46.dp.toPx() * fp
            val foliageCy = trunkTopY - mainR * 0.55f

            drawCircle(
                palette.leafBack,
                mainR * 0.6f,
                Offset(cx - mainR * 0.7f, foliageCy + mainR * 0.3f),
            )
            drawCircle(
                palette.leafBack,
                mainR * 0.6f,
                Offset(cx + mainR * 0.7f, foliageCy + mainR * 0.3f),
            )
            drawCircle(
                palette.leafTop,
                mainR * 0.7f,
                Offset(cx, foliageCy - mainR * 0.4f),
            )
            drawCircle(palette.leafMain, mainR, Offset(cx, foliageCy))
        }

        if (p >= 0.97f) {
            val trunkTopY = groundY - trunkH
            listOf(
                Offset(cx - 55.dp.toPx(), trunkTopY - 30.dp.toPx()),
                Offset(cx + 65.dp.toPx(), trunkTopY - 55.dp.toPx()),
                Offset(cx - 30.dp.toPx(), trunkTopY - 75.dp.toPx()),
            ).forEach { offset ->
                drawCircle(palette.sparkle, 4.dp.toPx(), offset)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// STATE 3: REFLECTION
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FocusReflectionScreen(
    session: ActiveFocusSession,
    onSave: (String, List<String>) -> Unit,
    onDiscard: () -> Unit,
) {
    var reflection by remember(session.id) { mutableStateOf("") }
    val checklistItems = remember(session.mode) {
        when (session.mode) {
            FocusMode.STUDY -> listOf(
                "Achieved my goal",
                "Stayed focused throughout",
                "No distractions",
            )
            FocusMode.NAP -> listOf(
                "Rested well",
                "Feel refreshed",
                "Ready to continue",
            )
        }
    }
    val checked = remember(session.id) {
        mutableStateListOf<Boolean>().apply { repeat(3) { add(false) } }
    }

    val headline = when (session.mode) {
        FocusMode.STUDY -> "Great job! 🌳"
        FocusMode.NAP -> "Well rested! 🌙"
    }
    val placeholder = when (session.mode) {
        FocusMode.STUDY -> "What did you accomplish?"
        FocusMode.NAP -> "How do you feel now?"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Session Complete", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                },
                navigationIcon = {
                    IconButton(onClick = onDiscard) {
                        Icon(Icons.Default.Close, contentDescription = "Discard reflection")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GrowingTree(
                progress = 1f,
                mode = session.mode,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
            )

            Text(
                text = headline,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = session.mode.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${session.mode.label} · ${formatDuration(session.durationMinutes)}",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = "How did it go?",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
            OutlinedTextField(
                value = reflection,
                onValueChange = { if (it.length <= 300) reflection = it },
                placeholder = { Text(placeholder) },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Checklist",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                checklistItems.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .clickable { checked[idx] = !checked[idx] }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked[idx],
                            onCheckedChange = { checked[idx] = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = item,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = {
                    val completedItems = checklistItems.filterIndexed { i, _ -> checked[i] }
                    onSave(reflection.trim(), completedItems)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Save & Finish",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            TextButton(
                onClick = onDiscard,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Discard reflection", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ─────────────────────────────────────────────────────────────
// RECOMMENDATION BOTTOM SHEET
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FocusRecommendationSheet(
    recommendation: FocusRecommendation,
    onStart: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val durationState = remember(recommendation.recommendedMode) {
        mutableStateOf(initialRecommendationDuration(context, recommendation.recommendedMode))
    }
    val durationMinutes by durationState
    var showEditDialog by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = recommendation.recommendedMode.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp),
                )
            }

            Text(
                text = "Great work! 🎉",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.5.sp,
            )

            Text(
                text = "Ready for a ${recommendation.recommendedMode.label}?",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )

            Text(
                text = "You completed a ${recommendation.lastDurationMinutes}-minute " +
                        "${recommendation.lastMode.label} session. " +
                        "${recommendation.recommendedMode.subtitle}.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(4.dp))

            Surface(
                onClick = { showEditDialog = true },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "$durationMinutes minutes",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit duration",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = { onStart(durationMinutes) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Icon(
                    imageVector = recommendation.recommendedMode.icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Start ${recommendation.recommendedMode.label}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Not now")
            }
        }
    }

    if (showEditDialog) {
        CustomDurationDialog(
            initialMinutes = durationMinutes,
            onDismiss = { showEditDialog = false },
            onConfirm = { newValue ->
                durationState.value = newValue
                FocusRepository.saveLastCustomMinutes(
                    context,
                    recommendation.recommendedMode,
                    newValue,
                )
                showEditDialog = false
            },
        )
    }
}