package com.redwrite.paradox.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.redwrite.paradox.debug.DebugLogger
import com.redwrite.paradox.features_logic.youtube.ShortsBlocker

/**
 * Battery-optimized YouTube Shorts Blocker (প্রোডাকশন মোড)।
 *
 * কৌশল:
 *  1. YouTube foreground-এ থাকলে তবেই process — background-এ শূন্য CPU।
 *  2. User scroll/click করলে ৩ সেকেন্ড aggressive scan (৩০০ms gap)।
 *  3. নাহলে idle scan (১০০০ms gap) — কম CPU।
 *  4. Shorts match → Back → ১.৫ সেকেন্ড নীরব।
 */
class ParadoxAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    // ─── State ───
    @Volatile private var youtubeForeground: Boolean = false
    @Volatile private var lastBackTimestamp: Long = 0L
    @Volatile private var lastScanTimestamp: Long = 0L
    @Volatile private var lastMatchTimestamp: Long = 0L
    @Volatile private var lastInteractionTimestamp: Long = 0L
    @Volatile private var isChecking: Boolean = false
    private var retryCount: Int = 0

    // ─── Stats ───
    private var totalEvents: Long = 0
    private var youtubeEvents: Long = 0
    private var blockCount: Long = 0
    private var lastTreeDumpTimestamp: Long = 0L

    private val checkRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()

            // YouTube background-এ গেছে? স্ক্যান বন্ধ
            if (!youtubeForeground) {
                isChecking = false
                retryCount = 0
                return
            }

            // Back-এর পর grace period
            if (now - lastBackTimestamp < POST_BACK_GRACE_MS) {
                isChecking = false
                retryCount = 0
                return
            }

            val root: AccessibilityNodeInfo? = rootInActiveWindow
            if (root != null && ShortsBlocker.isShortsScreen(root)) {
                lastMatchTimestamp = now
                isChecking = false
                retryCount = 0
                triggerBack()
                return
            }

            if (retryCount < MAX_RETRIES) {
                retryCount++
                mainHandler.postDelayed(this, RETRY_DELAY_MS)
            } else {
                isChecking = false
                retryCount = 0
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (DEBUG) DebugLogger.i(TAG, "Service সংযুক্ত")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        totalEvents++

        val packageName = event.packageName?.toString() ?: return

        // ═══════ ১) অন্য অ্যাপ foreground এলে YouTube mode বন্ধ ═══════
        if (packageName != YOUTUBE_PACKAGE) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                youtubeForeground
            ) {
                youtubeForeground = false
                cancelPendingWork()
                if (DEBUG) DebugLogger.i(TAG, "YouTube background → IDLE")
            }
            return
        }

        // ═══════ ২) YouTube foreground এলে ACTIVE mode ═══════
        if (!youtubeForeground) {
            youtubeForeground = true
            lastInteractionTimestamp = System.currentTimeMillis()
            if (DEBUG) DebugLogger.i(TAG, "YouTube foreground → ACTIVE")
        }

        youtubeEvents++
        val now = System.currentTimeMillis()

        // Back-এর পর grace period
        if (now - lastBackTimestamp < POST_BACK_GRACE_MS) return

        val className = event.className?.toString()?.lowercase().orEmpty()

        // ═══════ ৩) className-এ reel/shorts থাকলে সাথে সাথে Back ═══════
        if (className.isNotEmpty() &&
            (className.contains("reel") || className.contains("shorts"))
        ) {
            if (DEBUG) DebugLogger.i(TAG, "className-এ Shorts")
            triggerBack()
            return
        }

        // ═══════ ৪) User interaction track ═══════
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED
        ) {
            lastInteractionTimestamp = now
        }

        // ═══════ ৫) Adaptive scan throttle ═══════
        if (!shouldScanNow(now)) return
        lastScanTimestamp = now

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                maybeDumpTree()
                scheduleShortsCheck()
            }
        }
    }

    /**
     * User recently interacted (3s) → aggressive interval (300ms)
     * Otherwise → idle interval (1000ms)
     */
    private fun shouldScanNow(now: Long): Boolean {
        val timeSinceLastScan = now - lastScanTimestamp
        val aggressive = (now - lastInteractionTimestamp) < AGGRESSIVE_WINDOW_MS
        val interval = if (aggressive) AGGRESSIVE_SCAN_INTERVAL_MS else IDLE_SCAN_INTERVAL_MS
        return timeSinceLastScan >= interval
    }

    private fun scheduleShortsCheck() {
        if (isChecking || !youtubeForeground) return
        isChecking = true
        retryCount = 0
        mainHandler.removeCallbacks(checkRunnable)
        mainHandler.post(checkRunnable)
    }

    private fun cancelPendingWork() {
        mainHandler.removeCallbacks(checkRunnable)
        isChecking = false
        retryCount = 0
    }

    private fun triggerBack() {
        val now = System.currentTimeMillis()
        if (now - lastBackTimestamp < BLOCK_COOLDOWN_MS) return
        lastBackTimestamp = now
        blockCount++
        val ok = performGlobalAction(GLOBAL_ACTION_BACK)
        if (DEBUG) DebugLogger.i(TAG, "Back #$blockCount | success=$ok")
    }

    private fun maybeDumpTree() {
        if (!DEBUG) return
        val now = System.currentTimeMillis()
        if (now - lastTreeDumpTimestamp < TREE_DUMP_INTERVAL_MS) return
        lastTreeDumpTimestamp = now
        val root = rootInActiveWindow ?: return
        ShortsBlocker.dumpTreeSummary(root)
    }

    override fun onInterrupt() {
        if (DEBUG) DebugLogger.w(TAG, "Service ইন্টারাপ্ট")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (DEBUG) DebugLogger.i(TAG, "Service unbind")
        cancelPendingWork()
        youtubeForeground = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cancelPendingWork()
        if (DEBUG) {
            DebugLogger.i(
                TAG,
                "Service ধ্বংস | total=$totalEvents | yt=$youtubeEvents | block=$blockCount"
            )
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ParadoxService"
        private const val DEBUG = false   // ⭐ প্রোডাকশন মোড

        private const val YOUTUBE_PACKAGE = "com.google.android.youtube"
        private const val BLOCK_COOLDOWN_MS = 800L
        private const val POST_BACK_GRACE_MS = 1500L
        private const val AGGRESSIVE_WINDOW_MS = 3000L
        private const val AGGRESSIVE_SCAN_INTERVAL_MS = 300L
        private const val IDLE_SCAN_INTERVAL_MS = 1000L
        private const val RETRY_DELAY_MS = 300L
        private const val MAX_RETRIES = 3
        private const val TREE_DUMP_INTERVAL_MS = 120_000L
    }
}