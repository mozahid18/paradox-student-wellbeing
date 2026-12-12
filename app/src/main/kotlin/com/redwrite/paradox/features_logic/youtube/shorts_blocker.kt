package com.redwrite.paradox.features_logic.youtube

import android.view.accessibility.AccessibilityNodeInfo
import com.redwrite.paradox.debug.DebugLogger
import java.util.ArrayDeque

object ShortsBlocker {

    private const val TAG = "ShortsBlocker"
    private const val DEBUG = false   // প্রোডাকশন মোড

    private const val MAX_DEPTH = 25
    private const val MAX_NODES = 400

    // নির্ভরযোগ্য ভিউ আইডি (reel_time_bar বাদ — এটা home feed-এও থাকে)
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
        "shorts player",
        "audio used in this short",
        "remix this short",
        "shorts video"
    )

    private val SHORTS_CLASS_KEYWORDS = listOf(
        "reel",
        "shorts"
    )

    fun isShortsScreen(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false

        val queue = ArrayDeque<NodeDepth>()
        queue.add(NodeDepth(root, 0))
        var visited = 0
        var matched = false

        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val current = queue.removeFirst()
            visited++
            if (current.depth > MAX_DEPTH) continue

            if (isShortsNode(current.node)) {
                matched = true
                break
            }

            for (i in 0 until current.node.childCount) {
                val child = current.node.getChild(i) ?: continue
                queue.add(NodeDepth(child, current.depth + 1))
            }
        }

        if (matched && DEBUG) {
            DebugLogger.d(TAG, "isShortsScreen: matched (visited=$visited)")
        }
        return matched
    }

    private fun isShortsNode(node: AccessibilityNodeInfo): Boolean {
        val viewId = node.viewIdResourceName?.lowercase().orEmpty()
        if (viewId.isNotEmpty()) {
            val hit = SHORTS_VIEW_IDS.firstOrNull { viewId.contains(it.lowercase()) }
            if (hit != null) {
                if (DEBUG) DebugLogger.d(TAG, "MATCH (viewId): '$viewId'")
                return true
            }
        }

        val description = node.contentDescription?.toString()?.lowercase().orEmpty()
        if (description.isNotEmpty()) {
            val hit = SHORTS_DESCRIPTIONS.firstOrNull { description.contains(it) }
            if (hit != null) {
                if (DEBUG) DebugLogger.d(TAG, "MATCH (desc): '$description'")
                return true
            }
        }

        val className = node.className?.toString()?.lowercase().orEmpty()
        if (className.isNotEmpty()) {
            val hit = SHORTS_CLASS_KEYWORDS.firstOrNull { className.contains(it) }
            if (hit != null) {
                if (DEBUG) DebugLogger.d(TAG, "MATCH (className): '$className'")
                return true
            }
        }

        return false
    }

    /**
     * নোড ট্রির সারসংক্ষেপ লগে প্রিন্ট করে।
     * DEBUG = false হলে কিছুই করবে না।
     */
    fun dumpTreeSummary(root: AccessibilityNodeInfo?) {
        if (!DEBUG || root == null) return

        val queue = ArrayDeque<NodeDepth>()
        queue.add(NodeDepth(root, 0))
        var visited = 0
        val sb = StringBuilder()
        sb.append("===== Node Tree Dump =====\n")

        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val current = queue.removeFirst()
            visited++
            if (current.depth > MAX_DEPTH) continue

            val node = current.node
            val indent = "  ".repeat(current.depth)
            sb.append(indent)
                .append("class=").append(node.className?.toString()?.substringAfterLast('.') ?: "-")
                .append(", id=").append(node.viewIdResourceName?.substringAfterLast('/') ?: "-")

            val desc = node.contentDescription?.toString()
            if (!desc.isNullOrEmpty()) sb.append(", desc=").append(desc.take(50))

            val text = node.text?.toString()
            if (!text.isNullOrEmpty()) sb.append(", text=").append(text.take(50))

            sb.append('\n')

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(NodeDepth(child, current.depth + 1))
            }
        }

        sb.append("===== End Dump (visited=$visited) =====")
        DebugLogger.d(TAG, sb.toString())
    }

    private data class NodeDepth(
        val node: AccessibilityNodeInfo,
        val depth: Int
    )
}