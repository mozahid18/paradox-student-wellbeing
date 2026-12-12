package com.redwrite.paradox

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.redwrite.paradox.debug.DebugConsoleScreen
import com.redwrite.paradox.home.HomeScreen
import com.redwrite.paradox.ui.theme.ComposeEmptyActivityTheme

class MainActivity : ComponentActivity() {

    private var isAccessibilityServiceEnabled by mutableStateOf(false)
    private var showDebugScreen by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ComposeEmptyActivityTheme {
                if (showDebugScreen) {
                    // Home-এ ফেরার জন্য BackHandler DebugConsoleScreen-এ আছে
                    DebugConsoleScreen(
                        onBack = { showDebugScreen = false }
                    )
                } else {
                    HomeScreen(
                        isAccessibilityEnabled = isAccessibilityServiceEnabled,
                        onRefreshStatus = { checkAccessibilityServiceStatus() },
                        onOpenDebugConsole = { showDebugScreen = true }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkAccessibilityServiceStatus()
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
}