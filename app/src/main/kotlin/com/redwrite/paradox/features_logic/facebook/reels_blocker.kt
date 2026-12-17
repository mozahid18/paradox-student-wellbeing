package com.redwrite.paradox.features_logic.facebook

import android.content.res.Resources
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

    private val BOTTOM_NAV_LABELS = setOf(
        "home", "reels", "friends", "notifications", "profile",
        "menu", "watch", "groups", "marketplace", "search",
        "more", "inbox", "videos", "gaming"
    )

    fun isReelsScreen(
        root: AccessibilityNodeInfo?,
        screenHeight: Int = Resources.getSystem().displayMetrics.heightPixels
    ): Boolean {
        if (root == null) return false
        val queue = ArrayDeque<NodeDepth>()
        queue.add(NodeDepth(root, 0))
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val current = queue.removeFirst()
            visited++
            if (current.depth > MAX_DEPTH) continue

            val node = current.node
            val className = node.className?.toString()?.lowercase().orEmpty()
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val text = node.text?.toString()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()

            // 1. Bottom Nav Bar-এর Reels ট্যাব সিলেক্টেড কি না চেক
            if (isSelectedReelsTab(node, screenHeight)) return true

            // 2. 기존 Reels শনাক্তকরণ লজিক
            if (className.contains("reel") || className.contains("clips") || viewId.contains("reels")) return true
            if (text.contains("add a comment") || desc.contains("add a comment")) return true

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(NodeDepth(it, current.depth + 1)) }
            }
        }
        return false
    }

    private fun isSelectedReelsTab(node: AccessibilityNodeInfo, screenHeight: Int): Boolean {
        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()

        // TalkBack অনুযায়ী "Reels, selected" বা অনুরূপ থাকলে
        if ((desc.contains("reel") || text.contains("reel")) &&
            (desc.contains("selected") || text.contains("selected"))
        ) {
            return true
        }

        // নোড নিজে selected/checked হলে তার ভেতর বা প্যারেন্টে "reel" আছে কি না দেখি
        if (node.isSelected || node.isChecked) {
            if (hasReelKeyword(node)) return true

            // Child (depth 1-2) চেক: অনেক সময় Tab container selected থাকে, ভেতরে TextView "Reels" থাকে
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                if (hasReelKeyword(child)) return true
                for (j in 0 until child.childCount) {
                    val grandChild = child.getChild(j) ?: continue
                    if (hasReelKeyword(grandChild)) return true
                }
            }

            // Parent চেক
            val parent = node.parent
            if (parent != null && hasReelKeyword(parent)) return true
        }

        // নোডে "reel" কীওয়ার্ড থাকলে এবং এটি bottom area-তে হলে প্যারেন্ট selected কি না চেক
        if (hasReelKeyword(node)) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.top > screenHeight * 0.70) {
                val parent = node.parent
                if (parent?.isSelected == true || parent?.isChecked == true) return true
                val grandParent = parent?.parent
                if (grandParent?.isSelected == true || grandParent?.isChecked == true) return true
            }
        }

        return false
    }

    private fun hasReelKeyword(node: AccessibilityNodeInfo): Boolean {
        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        val viewId = node.viewIdResourceName?.lowercase().orEmpty()
        val cls = node.className?.toString()?.lowercase().orEmpty()
        return text.contains("reel") ||
                desc.contains("reel") ||
                viewId.contains("reel") ||
                cls.contains("reel") ||
                cls.contains("clips")
    }

    fun getReelSignature(root: AccessibilityNodeInfo?, screenWidth: Int, screenHeight: Int): String {
        if (root == null) return ""
        val queue = ArrayDeque<NodeDepth>()
        queue.add(NodeDepth(root, 0))
        var visited = 0

        val visibleTexts = mutableListOf<Pair<String, Rect>>()

        // Bottom nav bar বাদ দেওয়ার জন্য 0.90H ব্যবহার করা হয়েছে
        val topLimit = screenHeight * 0.4
        val bottomLimit = screenHeight * 0.90

        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val current = queue.removeFirst()
            visited++
            if (current.depth > MAX_DEPTH) continue

            val node = current.node
            if (node.isVisibleToUser) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)

                // স্ক্রিনের নিচের বাম দিকের অংশ (যেখানে প্রোফাইল ও ক্যাপশন থাকে), কিন্তু Bottom Nav Bar-এর উপরে
                if (bounds.top > topLimit && bounds.top < bottomLimit && bounds.centerX() < screenWidth * 0.85) {
                    val text = node.text?.toString()?.trim() ?: ""
                    val desc = node.contentDescription?.toString()?.trim() ?: ""
                    val candidate = if (text.isNotEmpty()) text else desc

                    if (candidate.isNotEmpty()) {
                        // নিচের দিকে bottom nav label হলে বাদ দিই
                        if (bounds.top > screenHeight * 0.85 && isBottomNavLabel(candidate)) {
                            // ignore
                        } else {
                            visibleTexts.add(Pair(candidate, bounds))
                        }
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

        // Fallback: হ্যান্ডেল না পাওয়া গেলে রিলের দৃশ্যমান টেক্সট দিয়ে সিগনেচার তৈরি
        val fallbackText = sortedTexts.firstOrNull { isValidTitle(it.first) }?.first ?: ""
        if (fallbackText.isNotEmpty()) {
            val sig = "__fallback__|$fallbackText"
            if (DEBUG) DebugLogger.d(TAG, "FALLBACK SIGNATURE: $sig")
            return sig
        }

        return ""
    }

    private fun isBottomNavLabel(str: String): Boolean {
        return BOTTOM_NAV_LABELS.contains(str.lowercase().trim())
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

        if (isBottomNavLabel(lower)) return false

        // মিউজিক বা অডিও টেক্সট হ্যান্ডেল হিসেবে ধরা বন্ধ
        if (lower.contains("·") || lower.contains("original audio") || lower.contains("music") || lower.contains("audio")) return false

        if (lower == "follow" || lower == "following" || lower == "like" ||
            lower == "comment" || lower == "share" || lower == "save" ||
            lower.contains("add a comment") || lower.contains("suggested for you") ||
            lower.contains("enter full-screen") || lower.contains("landscape mode") ||
            lower.contains("view profile")
        ) {
            return false
        }

        if (Regex("^\\d+(\\.\\d+)?[KMB]?$").matches(str)) return false
        return true
    }

    private fun isValidTitle(str: String): Boolean {
        if (str.isEmpty() || str.length <= 2) return false
        val lower = str.lowercase()

        if (isBottomNavLabel(lower)) return false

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