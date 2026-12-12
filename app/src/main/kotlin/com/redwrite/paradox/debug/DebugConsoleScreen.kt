package com.redwrite.paradox.debug

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugConsoleScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current

    // সিস্টেম Back বাটন → onBack()
    BackHandler(enabled = true) { onBack() }

    var logText by remember { mutableStateOf("") }
    var autoScroll by remember { mutableStateOf(true) }

    val listState = rememberLazyListState()

    // শুধু শেষ ৫০০ লাইন দেখানো হয় (performance-এর জন্য)
    val lines = remember(logText) {
        val all = logText.split('\n').filter { it.isNotEmpty() }
        if (all.size > 500) all.takeLast(500) else all
    }

    // প্রতি ২ সেকেন্ডে লগ রিফ্রেশ
    LaunchedEffect(Unit) {
        while (true) {
            logText = DebugLogger.readAll()
            delay(2000)
        }
    }

    // অটো-স্ক্রল
    LaunchedEffect(lines.size, autoScroll) {
        if (autoScroll && lines.isNotEmpty()) {
            listState.animateScrollToItem(lines.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Debug Console", fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(12.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        DebugLogger.clear()
                        logText = DebugLogger.readAll()
                        Toast.makeText(context, "লগ মুছে ফেলা হয়েছে", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) { Text("Clear", fontSize = 12.sp) }

                Button(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Paradox Log", logText))
                        Toast.makeText(context, "লগ কপি হয়েছে", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Copy", fontSize = 12.sp) }

                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Paradox Debug Log")
                            putExtra(Intent.EXTRA_TEXT, logText)
                        }
                        context.startActivity(Intent.createChooser(intent, "লগ শেয়ার"))
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Share", fontSize = 12.sp) }
            }

            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = autoScroll,
                    onCheckedChange = { autoScroll = it }
                )
                Text("Auto-scroll", fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    "লাইন: ${lines.size}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(
                        Color(0xFF0A0E12),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(8.dp)
            ) {
                if (lines.size <= 1) {
                    Column {
                        Text(
                            "(এখনো উল্লেখযোগ্য লগ নেই)\n\nYouTube খুলে Shorts-এ যান,\nতারপর এখানে ফিরে আসুন।\n",
                            color = Color.Gray,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        lines.forEach { line ->
                            Text(
                                text = line,
                                color = colorForLine(line),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                } else {
                    LazyColumn(state = listState) {
                        items(lines.size) { index ->
                            val line = lines[index]
                            Text(
                                text = line,
                                color = colorForLine(line),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun colorForLine(line: String): Color = when {
    line.contains("[E]") -> Color(0xFFFF6E6E)
    line.contains("[W]") -> Color(0xFFFFD54F)
    line.contains("[I]") -> Color(0xFF81D4FA)
    line.contains("✅") || line.contains("MATCH") -> Color(0xFF3DDC84)
    line.contains("🔙") -> Color(0xFFFFAB40)
    line.contains("📥") -> Color(0xFFB0BEC5)
    else -> Color(0xFFE0E0E0)
}