package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.maat.legal.R
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.dp

/**
 * The bar at the top of every screen except the home screen.
 * On the right (the start, in Arabic) is a back arrow that is always there, then the screen's name
 * as a large title. On the left are the account button and the menu button.
 */
class ScreenBar @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) :LinearLayout(ctx, attrs) {

    val backButton = ImageButton(ctx)
    val titleView = TextView(ctx)
    val avatarButton = ImageButton(ctx)
    val menuButton = ImageButton(ctx)

    var text: CharSequence?
        get() = titleView.text
        set(v) { titleView.text = v }

    fun setText(res: Int) { titleView.setText(res) }

    /** The account button is hidden unless a screen asks for it; the profile opens from home.*/
    var showAvatar: Boolean
        get() = avatarButton.visibility == android.view.View.VISIBLE
        set(v) { avatarButton.visibility = if (v) android.view.View.VISIBLE else android.view.View.GONE }

    private fun attr(a: Int): Int {
        val t = context.theme.obtainStyledAttributes(intArrayOf(a))
        val c = t.getColor(0, 0)
        t.recycle()
        return c
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))

        backButton.id = R.id.topBack
        backButton.setImageResource(R.drawable.ic_back)
        backButton.imageTintList = ColorStateList.valueOf(attr(R.attr.maatAccent2))
        backButton.background = null
        backButton.contentDescription = context.getString(R.string.back_desc)
        backButton.setPadding(context.dp(12), context.dp(12), context.dp(12), context.dp(12))
        backButton.setOnClickListener { activity()?.onBackPressedDispatcher?.onBackPressed() }
        addView(backButton, LayoutParams(context.dp(56), context.dp(56)))

        titleView.id = R.id.topTitle
        titleView.setTextAppearance(R.style.Maat_Display)
        titleView.textSize = 28f
        titleView.setTypeface(titleView.typeface, android.graphics.Typeface.BOLD)
        titleView.isFocusable = true
        titleView.maxLines = 2
        AccessibilityHelper.markHeading(titleView)
        addView(titleView, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { it.marginStart = context.dp(4); it.marginEnd = context.dp(8) })

        avatarButton.id = R.id.topAvatar
        avatarButton.setImageResource(R.drawable.ic_person)
        avatarButton.imageTintList = ColorStateList.valueOf(attr(R.attr.maatAccent2))
        avatarButton.background = ContextCompat.getDrawable(context, R.drawable.bg_person_circle)
        avatarButton.contentDescription = context.getString(R.string.bar_account_desc)
        avatarButton.setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
        avatarButton.setOnClickListener {
            val a = activity() ?: return@setOnClickListener
            if (a !is ProfileActivity) a.startActivity(Intent(a, ProfileActivity::class.java))
        }
        addView(avatarButton, LayoutParams(context.dp(48), context.dp(48)).also { it.marginEnd = context.dp(8) })
        // The account opens from the home screen; the avatar stays out of the top bar so a
        // screen that has nothing to do with the account does not offer it. It keeps its
        // TalkBack label ("حسابي") for any screen that turns it back on with showAvatar.
        avatarButton.visibility = android.view.View.GONE

        menuButton.id = R.id.topMenu
        menuButton.setImageResource(R.drawable.ic_menu)
        menuButton.imageTintList = ColorStateList.valueOf(attr(R.attr.maatAccent2))
        menuButton.background = null
        menuButton.contentDescription = context.getString(R.string.menu_desc)
        menuButton.setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
        menuButton.setOnClickListener {
            val a = activity() ?: return@setOnClickListener
            if (a is com.maat.legal.MainActivity) a.openMenu()
            else a.startActivity(
                Intent(a, com.maat.legal.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(com.maat.legal.MainActivity.EXTRA_OPEN_MENU, true)
            )
        }
        addView(menuButton, LayoutParams(context.dp(48), context.dp(48)))

        if (attrs != null) {
            val a = ctx.obtainStyledAttributes(attrs, R.styleable.ScreenBar)
            a.getText(R.styleable.ScreenBar_barText)?.let { titleView.text = it }
            a.recycle()
        }
    }

    private fun activity(): androidx.appcompat.app.AppCompatActivity? {
        var c: Context? = context
        while (c is android.content.ContextWrapper) {
            if (c is androidx.appcompat.app.AppCompatActivity) return c
            c = c.baseContext
        }
        return null
    }
}
