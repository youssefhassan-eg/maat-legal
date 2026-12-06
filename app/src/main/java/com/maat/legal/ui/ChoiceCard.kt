package com.maat.legal.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.maat.legal.R
import com.maat.legal.util.AccessibilityHelper

/**
 * اختيار واحد في التمارين: حرف في دايرة على أول السطر (يمين في العربية)، ونص الاختيار،
 * وقفل بيظهر لما الإجابة تتقفل. المحدد بياخد حد ذهبي، والباقي حد رفيع بلون الفواصل.
 *
 * One exam option: a letter in a circle at the start of the row (the right, in Arabic), the
 * option's text, and a lock that appears once the answer is locked. The chosen one takes a gold
 * border; the rest keep a thin divider-coloured edge.
 */
class ChoiceCard(ctx: Context) : LinearLayout(ctx) {

    val letterView = TextView(ctx)
    val textView = TextView(ctx)
    val lockView = ImageView(ctx)
    private var chosen = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        minimumHeight = dp(56)
        setPadding(dp(12), dp(12), dp(12), dp(12))

        letterView.setTextSize(16f)
        letterView.setTypeface(letterView.typeface, Typeface.BOLD)
        letterView.gravity = Gravity.CENTER
        addView(letterView, LayoutParams(dp(34), dp(34)))

        textView.setTextSize(18f)
        textView.isFocusable = false
        val textParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        textParams.marginStart = dp(12)
        addView(textView, textParams)

        lockView.setImageResource(R.drawable.ic_lock)
        lockView.visibility = GONE
        lockView.isFocusable = false
        val lockParams = LayoutParams(dp(22), dp(22))
        lockParams.marginStart = dp(10)
        addView(lockView, lockParams)

        paint()
    }

    /** يملأ الحرف والنص، ويحط الوصف اللي قارئ الشاشة بيقوله. / Fills the letter and the text, and sets what a screen reader says. */
    fun bind(letter: String?, text: String, description: String) {
        letterView.text = letter.orEmpty()
        letterView.visibility = if (letter == null) GONE else VISIBLE
        textView.text = text
        contentDescription = description
    }

    /** الحالة بعد القفل: المحدد بحد ذهبي وقفل، والباقي مقفول من غير حد ذهبي. */
    /** The locked state: the chosen option takes the gold edge and the lock, the rest stay plain. */
    fun setChosen(isChosen: Boolean, locked: Boolean) {
        chosen = isChosen
        isEnabled = !locked
        isSelected = isChosen
        lockView.visibility = if (isChosen && locked) VISIBLE else GONE
        // الاختيارات اللي ما اتاختارتش بتبهت بعد الإجابة، زي الملف.
        // The options nobody chose fade once the answer is locked, as the file shows.
        alpha = if (locked && !isChosen) 0.55f else 1f
        if (isChosen && locked) lockView.contentDescription =context.getString(R.string.exam_locked_mark_desc)
        paint()
    }

    private fun paint() {
        val gold = Tiles.color(context, R.attr.maatHeading)
        val edge = Tiles.color(context, R.attr.maatStroke)
        val ink = Tiles.color(context, R.attr.maatText)
        val accent = Tiles.color(context, R.attr.maatAccent2)
        val card = Tiles.color(context, R.attr.maatCard)

        // بطاقة الاختيار: زوايا مدورة وحد رفيع، والحد الذهبي للمحدد بس.
        // The option card: rounded corners and a thin edge; the gold edge is for the chosen one only.
        background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(card)
            setStroke(dp(if (chosen) 2 else 1), if (chosen) gold else edge)
        }
        // الدايرة بتاعة الحرف: حد ذهبي للمحدد، وحد أزرق فاتح لغيره.
        // The letter's circle: gold for the chosen one, light blue for the others.
        letterView.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x00000000)
            setStroke(dp(if (chosen) 2 else 1), if (chosen) gold else accent)
        }
        letterView.setTextColor(if (chosen) gold else accent)
        textView.setTextColor(ink)
        lockView.imageTintList = android.content.res.ColorStateList.valueOf(gold)
    }
}
