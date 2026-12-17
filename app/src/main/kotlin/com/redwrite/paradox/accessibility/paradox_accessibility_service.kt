package com.redwrite.paradox.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import com.redwrite.paradox.debug.DebugLogger
import com.redwrite.paradox.features_logic.facebook.ReelsBlocker
import com.redwrite.paradox.features_logic.settings.BlockerPreferences
import com.redwrite.paradox.features_logic.settings.ShortsBlockMode
import com.redwrite.paradox.features_logic.youtube.ShortsBlocker

class ParadoxAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var lastBackTimestamp: Long = 0L
    @Volatile private var lastScanTimestamp: Long = 0L
    @Volatile private var lastInteractionTimestamp: Long = 0L
    @Volatile private var isChecking: Boolean = false
    private var retryCount: Int = 0

    // YouTube State
    @Volatile private var currentYtSignature: String = ""
    @Volatile private var pendingYtSignature: String = ""
    @Volatile private var pendingYtSignatureStartTime: Long = 0L
    private var ytRetries = 0

    // Facebook State
    @Volatile private var currentFbSignature: String = ""
    @Volatile private var pendingFbSignature: String = ""
    @Volatile private var pendingFbSignatureStartTime: Long = 0L
    private var fbRetries = 0

    private val aggressiveCheckRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val root = rootInActiveWindow ?: return
            if (now - lastBackTimestamp < POST_BACK_GRACE_MS) return

            val pkg = root.packageName?.toString() ?: return
            val screenHeight = resources.displayMetrics.heightPixels

            if (pkg == YOUTUBE_PACKAGE && BlockerPreferences.isYoutubeShortsEnabled(this@ParadoxAccessibilityService) && ShortsBlocker.isShortsScreen(root)) {
                triggerBack("Aggressive (YT)")
                return
            }

            if (pkg.contains("facebook") && BlockerPreferences.isFacebookReelsEnabled(this@ParadoxAccessibilityService) && ReelsBlocker.isReelsScreen(root, screenHeight)) {
                triggerBack("Aggressive (FB)")
                return
            }

            if (retryCount < MAX_RETRIES) {
                retryCount++
                mainHandler.postDelayed(this, RETRY_DELAY_MS)
            } else {
                isChecking = false; retryCount = 0
            }
        }
    }

    private val ytWatchFirstCheckRunnable = object : Runnable {
        override fun run() {
            val root = rootInActiveWindow ?: return
            if (root.packageName?.toString() != YOUTUBE_PACKAGE) return
            if (BlockerPreferences.getYoutubeShortsMode(this@ParadoxAccessibilityService) != ShortsBlockMode.WATCH_FIRST) return

            if (!ShortsBlocker.isShortsScreen(root)) {
                currentYtSignature = ""; pendingYtSignature = ""; ytRetries = 0; return
            }

            val dm = resources.displayMetrics
            val sig = ShortsBlocker.getShortSignature(root, dm.widthPixels, dm.heightPixels)

            if (sig.isBlank() || sig == "|") {
                if (ytRetries < 5) {
                    ytRetries++
                    mainHandler.postDelayed(this, 400)
                } else {
                    ytRetries = 0
                }
                return
            }
            ytRetries = 0

            if (currentYtSignature.isEmpty()) {
                currentYtSignature = sig
                pendingYtSignature = ""
                if (DEBUG) DebugLogger.i(TAG, "SAVED FIRST YT SHORT: $sig")
            } else if (sig != currentYtSignature) {
                val currentHandle = currentYtSignature.substringBefore("|")
                val newHandle = sig.substringBefore("|")

                if (currentHandle != newHandle) {
                    if (pendingYtSignature != sig) {
                        pendingYtSignature = sig
                        pendingYtSignatureStartTime = System.currentTimeMillis()
                        mainHandler.postDelayed(this, 300)
                    } else {
                        if (System.currentTimeMillis() - pendingYtSignatureStartTime >= 250) {
                            triggerBack("Watch First (YT)")
                        } else {
                            mainHandler.postDelayed(this, 100)
                        }
                    }
                } else {
                    val currentTitle = currentYtSignature.substringAfter("|")
                    val newTitle = sig.substringAfter("|")
                    if (currentTitle.isBlank() && newTitle.isNotBlank()) {
                        currentYtSignature = sig; pendingYtSignature = ""
                    } else if (newTitle.isNotBlank() && currentTitle != newTitle) {
                        if (pendingYtSignature != sig) {
                            pendingYtSignature = sig
                            pendingYtSignatureStartTime = System.currentTimeMillis()
                            mainHandler.postDelayed(this, 500)
                        } else {
                            if (System.currentTimeMillis() - pendingYtSignatureStartTime >= 450) {
                                triggerBack("Watch First (YT)")
                            } else {
                                mainHandler.postDelayed(this, 100)
                            }
                        }
                    }
                }
            } else {
                pendingYtSignature = ""
            }
        }
    }

    private val fbWatchFirstCheckRunnable = object : Runnable {
        override fun run() {
            val root = rootInActiveWindow ?: return
            if (!root.packageName?.toString()?.contains("facebook")!!) return
            if (BlockerPreferences.getFacebookReelsMode(this@ParadoxAccessibilityService) != ShortsBlockMode.WATCH_FIRST) return

            val dm = resources.displayMetrics

            if (!ReelsBlocker.isReelsScreen(root, dm.heightPixels)) {
                currentFbSignature = ""; pendingFbSignature = ""; fbRetries = 0; return
            }

            val sig = ReelsBlocker.getReelSignature(root, dm.widthPixels, dm.heightPixels)

            if (sig.isBlank() || sig == "|") {
                if (fbRetries < 5) {
                    fbRetries++
                    if (DEBUG) DebugLogger.d(TAG, "FB Sig empty (Retry $fbRetries). Waiting 400ms...")
                    mainHandler.postDelayed(this, 400)
                } else {
                    fbRetries = 0
                }
                return
            }
            fbRetries = 0

            if (currentFbSignature.isEmpty()) {
                currentFbSignature = sig
                pendingFbSignature = ""
                if (DEBUG) DebugLogger.i(TAG, "SAVED FIRST FB REEL: $sig")
            } else if (sig != currentFbSignature) {
                val currentHandle = currentFbSignature.substringBefore("|")
                val newHandle = sig.substringBefore("|")

                if (currentHandle != newHandle) {
                    if (pendingFbSignature != sig) {
                        pendingFbSignature = sig
                        pendingFbSignatureStartTime = System.currentTimeMillis()
                        if (DEBUG) DebugLogger.d(TAG, "Different Handle Detected: $sig. Waiting 300ms...")
                        mainHandler.postDelayed(this, 300)
                    } else {
                        if (System.currentTimeMillis() - pendingFbSignatureStartTime >= 250) {
                            if (DEBUG) DebugLogger.w(TAG, "BLOCKING! (Different Handle) Old: $currentFbSignature | New: $sig")
                            triggerBack("Watch First (FB)")
                        } else {
                            mainHandler.postDelayed(this, 100)
                        }
                    }
                } else {
                    val currentTitle = currentFbSignature.substringAfter("|")
                    val newTitle = sig.substringAfter("|")
                    if (currentTitle.isBlank() && newTitle.isNotBlank()) {
                        currentFbSignature = sig; pendingFbSignature = ""
                    } else if (newTitle.isNotBlank() && currentTitle != newTitle) {
                        if (pendingFbSignature != sig) {
                            pendingFbSignature = sig
                            pendingFbSignatureStartTime = System.currentTimeMillis()
                            mainHandler.postDelayed(this, 500)
                        } else {
                            if (System.currentTimeMillis() - pendingFbSignatureStartTime >= 450) {
                                triggerBack("Watch First (FB)")
                            } else {
                                mainHandler.postDelayed(this, 100)
                            }
                        }
                    }
                }
            } else {
                pendingFbSignature = ""
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (DEBUG) DebugLogger.i(TAG, "Service সংযুক্ত")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // ═══════════════════════════════════════════════════════════
        // FAST PATH — NO IPC, NO HEAVY WORK
        // ═══════════════════════════════════════════════════════════
        val eventPkg = event.packageName?.toString() ?: return

        if (eventPkg == packageName) return

        val isYtPackage = eventPkg == YOUTUBE_PACKAGE
        val isFbPackage = eventPkg.contains("facebook")
        if (!isYtPackage && !isFbPackage) return

        val eventType = event.eventType
        val isRelevantType = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
                eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                eventType == AccessibilityEvent.TYPE_VIEW_CLICKED
        if (!isRelevantType) return

        val isYtEnabled = isYtPackage && BlockerPreferences.isYoutubeShortsEnabled(this)
        val isFbEnabled = isFbPackage && BlockerPreferences.isFacebookReelsEnabled(this)
        if (!isYtEnabled && !isFbEnabled) return

        val now = System.currentTimeMillis()
        if (now - lastBackTimestamp < POST_BACK_GRACE_MS) return

        if (eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            lastInteractionTimestamp = now
        }

        // ═══════════════════════════════════════════════════════════
        // SLOW PATH — only reached for YouTube/Facebook events
        // ═══════════════════════════════════════════════════════════
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return

        if (pkg == YOUTUBE_PACKAGE && BlockerPreferences.isYoutubeShortsEnabled(this)) {
            val mode = BlockerPreferences.getYoutubeShortsMode(this)
            if (mode == ShortsBlockMode.AGGRESSIVE) {
                if (shouldScanNow(now)) {
                    lastScanTimestamp = now
                    scheduleAggressiveCheck()
                }
            } else {
                if (eventType in listOf(
                        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                        AccessibilityEvent.TYPE_VIEW_SCROLLED,
                        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                        AccessibilityEvent.TYPE_VIEW_CLICKED,
                    )) {
                    if (pendingYtSignature.isEmpty()) {
                        ytRetries = 0
                        mainHandler.removeCallbacks(ytWatchFirstCheckRunnable)
                        mainHandler.postDelayed(ytWatchFirstCheckRunnable, 400)
                    }
                }
            }
        }

        if (pkg.contains("facebook") && BlockerPreferences.isFacebookReelsEnabled(this)) {
            val mode = BlockerPreferences.getFacebookReelsMode(this)
            if (mode == ShortsBlockMode.AGGRESSIVE) {
                if (shouldScanNow(now)) {
                    lastScanTimestamp = now
                    scheduleAggressiveCheck()
                }
            } else {
                if (eventType in listOf(
                        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                        AccessibilityEvent.TYPE_VIEW_SCROLLED,
                        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                        AccessibilityEvent.TYPE_VIEW_CLICKED,
                    )) {
                    if (pendingFbSignature.isEmpty()) {
                        fbRetries = 0
                        mainHandler.removeCallbacks(fbWatchFirstCheckRunnable)
                        mainHandler.postDelayed(fbWatchFirstCheckRunnable, 400)
                    }
                }
            }
        }
    }

    private fun shouldScanNow(now: Long): Boolean {
        val aggressive = (now - lastInteractionTimestamp) < AGGRESSIVE_WINDOW_MS
        val interval = if (aggressive) AGGRESSIVE_SCAN_INTERVAL_MS else IDLE_SCAN_INTERVAL_MS
        return (now - lastScanTimestamp) >= interval
    }

    private fun scheduleAggressiveCheck() {
        if (isChecking) return
        isChecking = true
        retryCount = 0
        mainHandler.removeCallbacks(aggressiveCheckRunnable)
        mainHandler.post(aggressiveCheckRunnable)
    }

    private fun triggerBack(reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastBackTimestamp < BLOCK_COOLDOWN_MS) return
        lastBackTimestamp = now

        currentYtSignature = ""; pendingYtSignature = ""; ytRetries = 0
        currentFbSignature = ""; pendingFbSignature = ""; fbRetries = 0
        isChecking = false; retryCount = 0
        mainHandler.removeCallbacks(ytWatchFirstCheckRunnable)
        mainHandler.removeCallbacks(fbWatchFirstCheckRunnable)

        performGlobalAction(GLOBAL_ACTION_BACK)
        if (DEBUG) DebugLogger.e(TAG, "⚠️ BACK TRIGGERED! Reason: $reason")
    }

    override fun onInterrupt() {}
    override fun onDestroy() { super.onDestroy() }

    companion object {
        private const val TAG = "ParadoxService"
        private const val DEBUG = false

        private const val YOUTUBE_PACKAGE = "com.google.android.youtube"

        private const val BLOCK_COOLDOWN_MS = 800L
        private const val POST_BACK_GRACE_MS = 1500L
        private const val AGGRESSIVE_WINDOW_MS = 3000L
        private const val AGGRESSIVE_SCAN_INTERVAL_MS = 300L
        private const val IDLE_SCAN_INTERVAL_MS = 1000L
        private const val RETRY_DELAY_MS = 300L
        private const val MAX_RETRIES = 3
    }
}