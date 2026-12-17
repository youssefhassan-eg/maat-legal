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
    /**
     * يعلن نص للمستخدم على طول، من غير ما يحتاج عنصر على الشاشة يتغيّر.
     * Announces text at once, without needing a view on the screen to change.
     */
    fun announce(activity: android.app.Activity, text: String) {
        try {
            val am = activity.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE)
                as? android.view.accessibility.AccessibilityManager ?: return
            if (!am.isEnabled) return
            val ev = android.view.accessibility.AccessibilityEvent.obtain(
                android.view.accessibility.AccessibilityEvent.TYPE_ANNOUNCEMENT
            )
            ev.text.add(text)
            ev.className = "android.widget.TextView"
            ev.packageName = activity.packageName
            am.sendAccessibilityEvent(ev)
        } catch (e: Throwable) {
            com.maat.legal.util.ErrorLog.record(activity, "a11y_announce", e)
        }
    }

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
