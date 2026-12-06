package com.maat.legal.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.maat.legal.R
import com.maat.legal.util.AccessibilityHelper

/**
 * The tile ("قالب") building blocks shared by the screens that are built in code.
 * A tile is one rounded box with one thing in it, so TalkBack reads it as one item.
 */
object Tiles {
    enum class Tone(val bg: Int, val ink: Int) {
        PLAIN(R.drawable.bg_tile, R.attr.maatText),
        SOFT(R.drawable.bg_tile_gold, R.attr.maatText),
        STRONG(R.drawable.bg_tile_strong, R.attr.maatOnAccent)
    }

    fun dp(ctx: Context, v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    fun color(ctx: Context, attr: Int): Int {
        val a = ctx.theme.obtainStyledAttributes(intArrayOf(attr))
        val c = a.getColor(0, 0)
        a.recycle()
        return c
    }

    /** A tile with one text in it. [sizeSp] is the size of the text; [gold] colours it with the second accent. */
    fun tile(
        ctx: Context, text: CharSequence, tone: Tone = Tone.PLAIN, sizeSp: Float = 18f,
        bold: Boolean = false, gold: Boolean = false, tag: String? = null, focusable: Boolean = true
    ): TextView {
        val tv = TextView(ctx)
        tv.setTextAppearance(if (bold) R.style.Maat_Title else R.style.Maat_Body)
        tv.textSize = sizeSp
        if (bold) tv.setTypeface(tv.typeface, android.graphics.Typeface.BOLD)
        tv.text = text
        tv.background = ContextCompat.getDrawable(ctx, tone.bg)
        tv.setTextColor(color(ctx, if (gold) R.attr.maatAccent2 else tone.ink))
        tv.setPadding(dp(ctx, 18), dp(ctx, 14), dp(ctx, 18), dp(ctx, 14))
        tv.minHeight = dp(ctx, 56)
        tv.gravity = Gravity.CENTER_VERTICAL
        tv.isFocusable = focusable
        if (tag != null) tv.tag = tag
        return tv
    }

    /** A heading with a thin gold line under it. */
    fun heading(ctx: Context, text: CharSequence, sizeSp: Float = 24f, tag: String? = null):TextView {
        val tv = TextView(ctx)
        tv.setTextAppearance(R.style.Maat_Title)
        tv.textSize = sizeSp
        tv.setTypeface(tv.typeface, android.graphics.Typeface.BOLD)
        tv.text = text
        tv.background = ContextCompat.getDrawable(ctx, R.drawable.bg_nav_line)
        tv.setPadding(dp(ctx, 4), dp(ctx, 12), dp(ctx, 4), dp(ctx, 12))
        tv.minHeight = dp(ctx, 56)
        tv.gravity = Gravity.CENTER_VERTICAL
        tv.isFocusable = true
        AccessibilityHelper.markHeading(tv)
        if (tag != null) tv.tag = tag
        return tv
    }

    fun lp(ctx: Context, top: Int = 8): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .also { it.topMargin = dp(ctx, top) }

    fun asLink(tv: TextView, onClick: () -> Unit) {
        tv.isClickable = true
        tv.setOnClickListener { onClick() }
        tv.paintFlags = tv.paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
    }

    fun gone(v: View) { v.visibility = View.GONE }
}
