package com.redwrite.paradox.features_logic.facebook

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.redwrite.paradox.debug.DebugLogger
import java.util.ArrayDeque

object ReelsBlocker {

    private const val TAG = "ReelsBlocker"
    private const val DEBUG = true

    // ফেসবুকের UI বড় হওয়ায় লিমিট বাড়ানো হয়েছে
    private const val MAX_DEPTH = 40
    private const val MAX_NODES = 1000

    fun isReelsScreen(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val queue = ArrayDeque<NodeDepth>()
        queue.add(NodeDepth(root, 0))
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val current = queue.removeFirst()
            visited++
            if (current.depth > MAX_DEPTH) continue

            val className = current.node.className?.toString()?.lowercase().orEmpty()
            val viewId = current.node.viewIdResourceName?.lowercase().orEmpty()
            val text = current.node.text?.toString()?.lowercase().orEmpty()
            val desc = current.node.contentDescription?.toString()?.lowercase().orEmpty()

            if (className.contains("reel") || className.contains("clips") || viewId.contains("reels")) return true
            if (text.contains("add a comment") || desc.contains("add a comment")) return true

            for (i in 0 until current.node.childCount) {
                current.node.getChild(i)?.let { queue.add(NodeDepth(it, current.depth + 1)) }
            }
        }
        return false
    }

    fun getReelSignature(root: AccessibilityNodeInfo?, screenWidth: Int, screenHeight: Int): String {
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

                // স্ক্রিনের নিচের বাম দিকের অংশ (যেখানে প্রোফাইল ও ক্যাপশন থাকে)
                if (bounds.top > screenHeight * 0.4 && bounds.top < screenHeight * 0.95 && bounds.centerX() < screenWidth * 0.85) {
                    val text = node.text?.toString()?.trim() ?: ""
                    val desc = node.contentDescription?.toString()?.trim() ?: ""
                    val candidate = if (text.isNotEmpty()) text else desc

                    if (candidate.isNotEmpty()) {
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
            if (isValidHandle(text)) {
                bestHandle = cleanHandle(text)
                handleBounds = bounds
                if (DEBUG) DebugLogger.d(TAG, "FOUND HANDLE: '$bestHandle' | Y: ${bounds.top}-${bounds.bottom}")
                break
            }
        }

        var bestTitle = ""
        if (handleBounds != null) {
            for ((text, bounds) in sortedTexts) {
                if (bounds.top >= handleBounds.bottom - 10) {
                    if (isValidTitle(text)) {
                        bestTitle = text
                        if (DEBUG) DebugLogger.d(TAG, "FOUND TITLE: '$bestTitle' | Y: ${bounds.top}-${bounds.bottom}")
                        break
                    } else {
                        if (DEBUG) DebugLogger.d(TAG, "Ignored Node: '$text'")
                    }
                }
            }
        }

        if (bestHandle.isNotEmpty()) {
            val sig = "$bestHandle|$bestTitle"
            if (DEBUG) DebugLogger.d(TAG, "FINAL SIGNATURE: $sig")
            return sig
        }

        return ""
    }

    private fun cleanHandle(text: String): String {
        var cleaned = text
        if (cleaned.contains("privacy setting", ignoreCase = true)) {
            cleaned = cleaned.split(",").firstOrNull()?.trim() ?: text
        }
        return cleaned
    }

    private fun isValidHandle(str: String): Boolean {
        if (str.isEmpty() || str.length <= 1) return false
        val lower = str.lowercase()
        
        // মিউজিক বা অডিও টেক্সট হ্যান্ডেল হিসেবে ধরা বন্ধ
        if (lower.contains("·") || lower.contains("original audio") || lower.contains("music") || lower.contains("audio")) return false
        
        if (lower == "follow" || lower == "following" || lower == "like" || 
            lower == "comment" || lower == "share" || lower == "save" ||
            lower.contains("add a comment") || lower.contains("suggested for you") ||
            lower.contains("enter full-screen") || lower.contains("landscape mode") ||
            lower.contains("view profile")) {
            return false
        }
        
        if (Regex("^\\d+(\\.\\d+)?[KMB]?$").matches(str)) return false
        return true
    }

    private fun isValidTitle(str: String): Boolean {
        if (str.isEmpty() || str.length <= 2) return false
        val lower = str.lowercase()

        if (lower.contains("·") || lower.contains("original audio") || lower.contains("♪")) return false

        if (lower.contains("minutes") || lower.contains("seconds") || lower.contains("views")) return false
        if (lower.contains("follow") || lower.contains("add a comment")) return false
        if (lower.startsWith("search ") || lower.contains("suggested for you")) return false
        
        if (Regex("^\\d+(\\.\\d+)?[KMB]?$").matches(str)) return false
        if (Regex("^\\d+:\\d+$").matches(str)) return false
        
        return true
    }

    private data class NodeDepth(val node: AccessibilityNodeInfo, val depth: Int)
}