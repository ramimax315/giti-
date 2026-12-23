package com.giti.assistant

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Performs a single, user-requested power action inside Smart Life or EWPE.
 * It only acts in the selected app and avoids guessing when the screen has
 * multiple possible switches.
 */
class GitiAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val prefs = getSharedPreferences("giti", MODE_PRIVATE)
        val target = prefs.getString("giti_target_package", null) ?: return
        val action = prefs.getString("giti_power_action", null) ?: return
        if (event.packageName?.toString() != target) return

        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != target) return

        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectSwitches(root, candidates)
        val desiredChecked = action == "on"

        val labeled = candidates.filter { node ->
            val label = listOf(node.text?.toString(), node.contentDescription?.toString())
                .filterNotNull().joinToString(" ").lowercase()
            listOf("power", "הפעלה", "כיבוי", "הדלק", "מזגן", "switch", "on/off")
                .any { label.contains(it) }
        }

        val selected = when {
            labeled.size == 1 -> labeled.first()
            candidates.size == 1 -> candidates.first()
            else -> null
        } ?: return

        if (selected.isChecked == desiredChecked) {
            prefs.edit().remove("giti_target_package").remove("giti_power_action").apply()
            return
        }

        if (selected.isClickable && selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            prefs.edit().remove("giti_target_package").remove("giti_power_action").apply()
        } else {
            var parent = selected.parent
            var clicked = false
            while (parent != null && !clicked) {
                if (parent.isClickable) clicked = parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                parent = parent.parent
            }
            if (clicked) prefs.edit().remove("giti_target_package").remove("giti_power_action").apply()
        }
    }

    private fun collectSwitches(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        val className = node.className?.toString().orEmpty()
        val isSwitch = node.isCheckable &&
            (className.contains("Switch") || className.contains("ToggleButton") ||
             className.contains("CompoundButton") || node.isClickable)
        if (isSwitch) out.add(node)
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { child -> collectSwitches(child, out) }
        }
    }

    override fun onInterrupt() = Unit
}
