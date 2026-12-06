package com.maat.legal.ui

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.maat.legal.util.AccessibilityHelper

/**
 * All four screens extend this. A fragment hidden with hide() keeps its views
 * attached, so TalkBack would still land on them. The root of a hidden fragment
 * is therefore marked NO_HIDE_DESCENDANTS and restored when it is shown again.
 */
abstract class BaseFragment : Fragment() {

    protected abstract val headingView: View?

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (headingView as? ScreenBar)?.let { it.titleView.let { t -> AccessibilityHelper.markHeading(t) } } ?: headingView?.let { AccessibilityHelper.markHeading(it) }
        AccessibilityHelper.setSubtreeVisibleToScreenReader(view, !isHidden)
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        AccessibilityHelper.setSubtreeVisibleToScreenReader(view, !hidden)
        if (!hidden) {
            onShown()
            AccessibilityHelper.focusFor((headingView as? ScreenBar)?.titleView ?:headingView)
        }
    }

    /** Called when the tab becomes visible; reload data here. */
    protected open fun onShown() {}
}
