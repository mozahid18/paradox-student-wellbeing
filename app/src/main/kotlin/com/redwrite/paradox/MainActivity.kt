package com.redwrite.paradox

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.redwrite.paradox.debug.DebugConsoleScreen
import com.redwrite.paradox.home.HomeScreen
import com.redwrite.paradox.home.blocker.BlockerScreen
import com.redwrite.paradox.home.permission.PermissionScreen
import com.redwrite.paradox.ui.theme.ComposeEmptyActivityTheme

class MainActivity : ComponentActivity() {

    private var isAccessibilityServiceEnabled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ComposeEmptyActivityTheme {
                // rememberSaveable — rotation / process recreation-এ screen ধরে রাখে
                var currentScreen by rememberSaveable { mutableStateOf(AppScreen.HOME) }

                when (currentScreen) {
                    AppScreen.HOME -> HomeScreen(
                        isAccessibilityEnabled = isAccessibilityServiceEnabled,
                        onRefreshStatus = { checkAccessibilityServiceStatus() },
                        onOpenDebugConsole = { currentScreen = AppScreen.DEBUG },
                        onOpenBlocker = { currentScreen = AppScreen.BLOCKER },
                        onOpenPermissions = { currentScreen = AppScreen.PERMISSION },
                        onOpenAccessibilitySettings = { openAccessibilitySettings() },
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
}

private enum class AppScreen { HOME, BLOCKER, PERMISSION, DEBUG }