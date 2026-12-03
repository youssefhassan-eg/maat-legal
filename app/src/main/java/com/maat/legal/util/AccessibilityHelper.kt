package com.maat.legal.util

import android.view.View
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.ViewCompat

/** Small TalkBack helpers shared by every screen. */
object AccessibilityHelper {

    /** Hides a whole subtree from TalkBack (hidden fragments) or restores it. */
    fun setSubtreeVisibleToScreenReader(root: View?, visible: Boolean) {
        root ?: return
        root.importantForAccessibility = if (visible) {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
    }

    fun markHeading(view: View) {
        ViewCompat.setAccessibilityHeading(view, true)
    }

    /** Moves TalkBack focus to [target], for example the heading after a tab switch. */
    fun focusFor(target: View?) {
        target ?: return
        target.post {
            target.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED)
            target.performAccessibilityAction(
                android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null
            )
        }
    }
}
