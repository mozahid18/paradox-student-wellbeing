package com.redwrite.paradox.features_logic.youtube

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.redwrite.paradox.debug.DebugLogger
import java.util.ArrayDeque

object ShortsBlocker {

    private const val TAG = "ShortsBlocker"
    private const val DEBUG = true 

    private const val MAX_DEPTH = 25
    private const val MAX_NODES = 400

    private val SHORTS_VIEW_IDS = listOf(
        "com.google.android.youtube:id/reel_watch_fragment_root",
        "com.google.android.youtube:id/reel_recycler",
        "com.google.android.youtube:id/reel_watch_fragment",
        "com.google.android.youtube:id/reel_player",
        "com.google.android.youtube:id/reel_player_view",
        "com.google.android.youtube:id/shorts_player",
        "com.google.android.youtube:id/shorts_container",
        "com.google.android.youtube:id/shorts_feed",
        "com.google.android.youtube:id/shorts_root"
    )

    private val SHORTS_DESCRIPTIONS = listOf(
        "shorts player", "audio used in this short", "remix this short", "shorts video"
    )

    fun isShortsScreen(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val queue = ArrayDeque<NodeDepth>()
        queue.add(NodeDepth(root, 0))
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val current = queue.removeFirst()
            visited++
            if (current.depth > MAX_DEPTH) continue

            val viewId = current.node.viewIdResourceName?.lowercase().orEmpty()
            if (viewId.isNotEmpty() && SHORTS_VIEW_IDS.any { viewId.contains(it.lowercase()) }) return true

            val desc = current.node.contentDescription?.toString()?.lowercase().orEmpty()
            if (desc.isNotEmpty() && SHORTS_DESCRIPTIONS.any { desc.contains(it) }) return true

            val className = current.node.className?.toString()?.lowercase().orEmpty()
            if (className.contains("reel") || className.contains("shorts")) return true

            for (i in 0 until current.node.childCount) {
                current.node.getChild(i)?.let { queue.add(NodeDepth(it, current.depth + 1)) }
            }
        }
        return false
    }

    fun getShortSignature(root: AccessibilityNodeInfo?, screenWidth: Int, screenHeight: Int): String {
        if (root == null) return ""
        val queue = ArrayDeque<NodeDepth>()
        queue.add(NodeDepth(root, 0))
        var visited = 0
        
        val visibleTexts = mutableListOf<Pair<String, Rect>>()

        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val current = queue.removeFirst()
            visited++
            if (current.depth > MAX_DEPTH) continue

            val node = current.node
            if (node.isVisibleToUser) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                
                if (bounds.top > screenHeight * 0.3 && bounds.top < screenHeight * 0.90 && bounds.centerX() < screenWidth * 0.85) {
                    val text = node.text?.toString()?.trim() ?: ""
                    val desc = node.contentDescription?.toString()?.trim() ?: ""
                    val candidate = if (text.isNotEmpty()) text else desc

                    if (candidate.isNotEmpty() && !candidate.contains("Subscribe to @", ignoreCase = true)) {
                        visibleTexts.add(Pair(candidate, bounds))
                    }
                }
            }
            
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(NodeDepth(it, current.depth + 1)) }
            }
        }
        
        val sortedTexts = visibleTexts.sortedBy { it.second.top }
        
        var bestHandle = ""
        var handleBounds: Rect? = null

        for ((text, bounds) in sortedTexts) {
            if (text.startsWith("@") && text.length > 1) {
                bestHandle = text.substring(1).trim()
                handleBounds = bounds
                if (DEBUG) DebugLogger.d(TAG, "FOUND HANDLE: '$bestHandle' | Y: ${bounds.top}-${bounds.bottom}")
                break
            }
        }

        var bestTitle = ""
        if (handleBounds != null) {
            for ((text, bounds) in sortedTexts) {
                if (bounds.top >= handleBounds.bottom - 20) {
                    if (isValidTitle(text)) {
                        bestTitle = text
                        if (DEBUG) DebugLogger.d(TAG, "FOUND TITLE: '$bestTitle' | Y: ${bounds.top}-${bounds.bottom}")
                        break
                    } else {
                        if (DEBUG) DebugLogger.d(TAG, "Ignored Node: '$text'")
                    }
                } else {
                    if (DEBUG) DebugLogger.d(TAG, "Ignored (Above Handle): '$text'")
                }
            }
        }
        
        // হ্যান্ডেল পেলেই সিগনেচার তৈরি হবে। টাইটেল না পেলে কোনো সমস্যা নেই।
        if (bestHandle.isNotEmpty()) {
            val sig = "$bestHandle|$bestTitle"
            if (DEBUG) DebugLogger.d(TAG, "FINAL SIGNATURE: $sig")
            return sig
        }
        
        return ""
    }
    
    private fun isValidTitle(str: String): Boolean {
        if (str.isEmpty() || str.startsWith("@") || str.length <= 2) return false
        val lower = str.lowercase()
        
        if (lower.contains("minutes") || lower.contains("seconds")) return false
        if (lower.contains("auto-dubbed") || lower.contains("please wait") || lower.contains("you're offline") || lower.contains("views")) return false
        
        if (Regex("^\\d+(\\.\\d+)?[KMB]?$").matches(str)) return false
        if (Regex("^\\d+:\\d+$").matches(str)) return false
        
        if (lower == "home" || lower == "shorts" || lower == "create" || lower == "library" || 
            lower == "profile" || lower == "share" || lower == "remix" || lower == "likes" || 
            lower == "dislikes" || lower == "comments" || lower == "subscribe" || lower == "subscribed") {
            return false
        }
        
        if (lower.startsWith("search ") || lower.startsWith("add ") || lower.startsWith("go to channel")) {
            return false
        }
        
        return true
    }

    private data class NodeDepth(val node: AccessibilityNodeInfo, val depth: Int)
}