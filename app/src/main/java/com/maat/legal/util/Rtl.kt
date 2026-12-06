package com.maat.legal.util

import android.content.Context
import android.view.View
import com.maat.legal.R

/**
 * سهم «قدام» في صفوف القوايم. في العربي بيتكتب على الشمال، وفي الإنجليزي على اليمين.
 * The "forward" chevron in list rows. It points left in Arabic and right in English.
 */
object Rtl {
    fun isRtl(c: Context): Boolean = c.resources.configuration.layoutDirection ==View.LAYOUT_DIRECTION_RTL

    fun chevron(c: Context): Int =
        if (isRtl(c)) R.drawable.ic_chevron_left else R.drawable.ic_chevron_right
}
