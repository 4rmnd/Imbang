package com.armdoni.spike.dump

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * THROWAWAY SPIKE SERVICE — not production code.
 *
 * Purpose: answer one question — can we tell, from the Accessibility node
 * tree alone, when the user is on Instagram's Reels tab / TikTok's Home
 * (For You) tab / YouTube's Shorts tab, versus any other screen in that
 * app? This dumps the tree to Logcat (tag SPIKE_DUMP) so a human can diff
 * "Reels tab" dumps against "other tab" dumps and spot a consistent
 * signature (a resource-id, a content-description, a class pattern, etc).
 *
 * No blocking/locking logic here on purpose — that comes later, once a
 * signature is actually found. See README-SPIKE.md.
 */
class DumpAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SPIKE_DUMP"
        private const val MAX_DEPTH = 40
        private const val MAX_NODES_PER_DUMP = 600
    }

    private var nodesLoggedThisDump = 0

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        val eventTypeName = AccessibilityEvent.eventTypeToString(event.eventType)

        Log.d(TAG, "===== EVENT pkg=$pkg type=$eventTypeName class=${event.className} =====")

        val root = rootInActiveWindow ?: run {
            Log.d(TAG, "(no active window root available for this event)")
            return
        }

        nodesLoggedThisDump = 0
        dumpNode(root, depth = 0)
        Log.d(TAG, "===== END DUMP ($nodesLoggedThisDump nodes) =====\n")
    }

    private fun dumpNode(node: AccessibilityNodeInfo, depth: Int) {
        if (depth > MAX_DEPTH || nodesLoggedThisDump > MAX_NODES_PER_DUMP) return
        nodesLoggedThisDump++

        val indent = "  ".repeat(depth)
        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        val line = buildString {
            append(indent)
            append("class=").append(node.className)
            append(" id=").append(node.viewIdResourceName ?: "-")
            node.text?.let { if (it.isNotBlank()) append(" text=\"").append(truncate(it.toString())).append("\"") }
            node.contentDescription?.let {
                if (it.isNotBlank()) append(" desc=\"").append(truncate(it.toString())).append("\"")
            }
            append(" clickable=").append(node.isClickable)
            append(" bounds=").append(bounds.toShortString())
        }
        Log.d(TAG, line)

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            dumpNode(child, depth + 1)
            child.recycle()
        }
    }

    private fun truncate(s: String, max: Int = 60): String =
        if (s.length <= max) s else s.substring(0, max) + "…"

    override fun onInterrupt() {
        Log.d(TAG, "onInterrupt")
    }
}
