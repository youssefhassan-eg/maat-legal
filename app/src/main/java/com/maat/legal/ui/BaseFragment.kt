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

    /**
     * العنوان اللي بيتعلّم كعنوان وبيلفّه التركيز: نص الشريط لو الشريط موجود، وإلا العرض نفسه.
     * استخراجه في مكان واحد يمنع الاتنين إنهم يختلفوا بعد أي تعديل في الشريط.
     *
     * The view that is marked as a heading and gets focus: the bar's own title when the heading is a
     * [ScreenBar], otherwise the heading view itself. Reading it in one place keeps the two uses from
     * drifting apart when the bar changes.
     */
    private val effectiveHeadingView: View?
        get() = (headingView as? ScreenBar)?.titleView ?: headingView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        effectiveHeadingView?.let { AccessibilityHelper.markHeading(it) }
        AccessibilityHelper.setSubtreeVisibleToScreenReader(view, !isHidden)
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        AccessibilityHelper.setSubtreeVisibleToScreenReader(view, !hidden)
        if (!hidden) {
            onShown()
            AccessibilityHelper.focusFor(effectiveHeadingView)
        }
    }

    /** Called when the tab becomes visible; reload data here. */
    protected open fun onShown() {}
}
