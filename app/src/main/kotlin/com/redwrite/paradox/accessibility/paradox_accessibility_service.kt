package com.redwrite.paradox.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import com.redwrite.paradox.debug.DebugLogger
import com.redwrite.paradox.features_logic.settings.BlockerPreferences
import com.redwrite.paradox.features_logic.settings.ShortsBlockMode
import com.redwrite.paradox.features_logic.youtube.ShortsBlocker

class ParadoxAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var youtubeForeground: Boolean = false
    @Volatile private var lastBackTimestamp: Long = 0L
    @Volatile private var lastScanTimestamp: Long = 0L
    @Volatile private var lastInteractionTimestamp: Long = 0L
    @Volatile private var isChecking: Boolean = false
    private var retryCount: Int = 0

    @Volatile private var currentShortSignature: String = ""
    @Volatile private var pendingSignature: String = ""
    @Volatile private var pendingSignatureStartTime: Long = 0L
    private var watchFirstRetries = 0

    private val aggressiveCheckRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (!youtubeForeground || !BlockerPreferences.isYoutubeShortsEnabled(this@ParadoxAccessibilityService)) {
                isChecking = false; retryCount = 0; return
            }
            if (now - lastBackTimestamp < POST_BACK_GRACE_MS) {
                isChecking = false; retryCount = 0; return
            }

            val root = rootInActiveWindow
            if (root != null && ShortsBlocker.isShortsScreen(root)) {
                isChecking = false; retryCount = 0
                triggerBack("Aggressive Mode")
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

    private val watchFirstCheckRunnable = object : Runnable {
        override fun run() {
            if (!youtubeForeground) return
            if (BlockerPreferences.getYoutubeShortsMode(this@ParadoxAccessibilityService) != ShortsBlockMode.WATCH_FIRST) return

            val root = rootInActiveWindow ?: return
            
            if (!ShortsBlocker.isShortsScreen(root)) {
                currentShortSignature = ""
                pendingSignature = ""
                watchFirstRetries = 0
                return
            }

            val dm = resources.displayMetrics
            val sig = ShortsBlocker.getShortSignature(root, dm.widthPixels, dm.heightPixels)
            
            // হ্যান্ডেলই না পাওয়া গেলে রিট্রাই করবে (যাতে UI লোড হতে সময় পায়)
            if (sig.isBlank() || sig == "|") {
                if (watchFirstRetries < 5) {
                    watchFirstRetries++
                    mainHandler.postDelayed(this, 400)
                }
                return
            }
            watchFirstRetries = 0 

            if (currentShortSignature.isEmpty()) {
                // প্রথম ভিডিও সেভ হবে
                currentShortSignature = sig
                pendingSignature = ""
                if (DEBUG) DebugLogger.i(TAG, "SAVED FIRST SHORT: $sig")
            } else {
                val currentHandle = currentShortSignature.substringBefore("|")
                val newHandle = sig.substringBefore("|")

                // ⭐ সবচেয়ে সহজ লজিক: যদি হ্যান্ডেল আলাদা হয়, তবে কোনো দেরি নেই। সরাসরি ৩০০ms পর ব্যাক!
                if (currentHandle != newHandle) {
                    if (pendingSignature != sig) {
                        pendingSignature = sig
                        pendingSignatureStartTime = System.currentTimeMillis()
                        if (DEBUG) DebugLogger.d(TAG, "Different Handle Detected: $sig. Waiting 300ms...")
                        mainHandler.postDelayed(this, 300)
                    } else {
                        if (System.currentTimeMillis() - pendingSignatureStartTime >= 250) {
                            if (DEBUG) DebugLogger.w(TAG, "BLOCKING! (Different Handle) Old: $currentShortSignature | New: $sig")
                            triggerBack("Watch First Mode")
                        } else {
                            mainHandler.postDelayed(this, 100)
                        }
                    }
                } 
                // যদি হ্যান্ডেল একই থাকে (একই চ্যানেলের ভিডিও), তবে টাইটেল চেক করবে
                else if (sig != currentShortSignature) {
                    val currentTitle = currentShortSignature.substringAfter("|")
                    val newTitle = sig.substringAfter("|")

                    if (currentTitle.isBlank() && newTitle.isNotBlank()) {
                        // প্রথম ভিডিওর টাইটেল দেরিতে লোড হলে সেটা আপডেট করে নিবে
                        currentShortSignature = sig
                        pendingSignature = ""
                    } else if (newTitle.isNotBlank() && currentTitle != newTitle) {
                        // একই চ্যানেলের নতুন ভিডিও, ৫০০ms অপেক্ষা করবে
                        if (pendingSignature != sig) {
                            pendingSignature = sig
                            pendingSignatureStartTime = System.currentTimeMillis()
                            mainHandler.postDelayed(this, 500)
                        } else {
                            if (System.currentTimeMillis() - pendingSignatureStartTime >= 450) {
                                if (DEBUG) DebugLogger.w(TAG, "BLOCKING! (Same Handle, New Title) Old: $currentShortSignature | New: $sig")
                                triggerBack("Watch First Mode")
                            } else {
                                mainHandler.postDelayed(this, 100)
                            }
                        }
                    }
                } else {
                    pendingSignature = ""
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (DEBUG) DebugLogger.i(TAG, "Service সংযুক্ত")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val packageName = event.packageName?.toString() ?: return

        if (packageName != YOUTUBE_PACKAGE && packageName != "com.android.systemui") {
            if (youtubeForeground) {
                youtubeForeground = false
                currentShortSignature = "" 
                cancelPendingWork()
            }
            return
        }

        if (packageName == YOUTUBE_PACKAGE && !youtubeForeground) {
            youtubeForeground = true
            lastInteractionTimestamp = System.currentTimeMillis()
        }

        if (packageName != YOUTUBE_PACKAGE) return 

        if (!BlockerPreferences.isYoutubeShortsEnabled(this)) {
            if (youtubeForeground) {
                youtubeForeground = false
                currentShortSignature = ""
                cancelPendingWork()
            }
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastBackTimestamp < POST_BACK_GRACE_MS) return

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED || event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            lastInteractionTimestamp = now
        }

        val mode = BlockerPreferences.getYoutubeShortsMode(this)

        if (mode == ShortsBlockMode.AGGRESSIVE) {
            val className = event.className?.toString()?.lowercase().orEmpty()
            if (className.isNotEmpty() && (className.contains("reel") || className.contains("shorts"))) {
                triggerBack("Aggressive Classname Match")
                return
            }

            if (!shouldScanNow(now)) return
            lastScanTimestamp = now

            when (event.eventType) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                    scheduleAggressiveCheck()
                }
            }
        } 
        else {
            when (event.eventType) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                AccessibilityEvent.TYPE_VIEW_SCROLLED,
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                    mainHandler.removeCallbacks(watchFirstCheckRunnable)
                    mainHandler.postDelayed(watchFirstCheckRunnable, 400)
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
        if (isChecking || !youtubeForeground) return
        isChecking = true
        retryCount = 0
        mainHandler.removeCallbacks(aggressiveCheckRunnable)
        mainHandler.post(aggressiveCheckRunnable)
    }

    private fun cancelPendingWork() {
        mainHandler.removeCallbacks(aggressiveCheckRunnable)
        mainHandler.removeCallbacks(watchFirstCheckRunnable)
        isChecking = false
        retryCount = 0
        pendingSignature = ""
        watchFirstRetries = 0
    }

    private fun triggerBack(reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastBackTimestamp < BLOCK_COOLDOWN_MS) return
        lastBackTimestamp = now
        
        currentShortSignature = ""
        pendingSignature = ""
        watchFirstRetries = 0
        
        performGlobalAction(GLOBAL_ACTION_BACK)
        if (DEBUG) DebugLogger.e(TAG, "⚠️ BACK TRIGGERED! Reason: $reason")
    }

    override fun onInterrupt() {
        cancelPendingWork()
    }

    override fun onDestroy() {
        cancelPendingWork()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ParadoxService"
        private const val DEBUG = true 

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