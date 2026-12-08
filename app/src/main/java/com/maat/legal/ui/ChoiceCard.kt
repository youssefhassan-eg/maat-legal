package com.maat.legal.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.maat.legal.R
import com.maat.legal.util.dp

/**
 * اختيار واحد في التمارين: حرف في دايرة على أول السطر (يمين في العربية)، ونص الاختيار. المحدد
 * بياخد إطار ذهبي وتعبئة كريمي ودائرة ذهبية ممتلئة بحرف أبيض، والباقي حد رفيع بلون الفواصل
 * ويفضل قابل للاختيار — الإجابة بتتغير لحد ما المستخدم ينتقل.
 */
class ChoiceCard(ctx: Context) : LinearLayout(ctx) {

    val letterView = TextView(ctx)
    val textView = TextView(ctx)
    private var chosen = false

    private companion object {
        /** التعبئة الكريمية للخيار المختار في الوضع الفاتح. / The cream fill of the chosen option in the light mode. */
        const val CREAM = 0xFFFBF3DE.toInt()
        /** تعبئة داكنة دافئة للخيار المختار في الكحلي، بدل الكريمي اللي بيضرب العين. */
        /** A dark warm fill for the chosen option in navy, instead of the cream that glares. */
        const val CHOSEN_DARK = 0xFF3A2F14.toInt()
        /** حبر غامق على الكريمي، في الوضعين. / Dark ink on the cream. */
        const val INK_ON_CREAM = 0xFF241F16.toInt()
        /** حبر غامق على الذهبي في الكحلي. / Dark ink on the gold in navy. */
        const val INK_ON_GOLD = 0xFF1A1400.toInt()
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        minimumHeight = context.dp(56)
        setPadding(context.dp(12), context.dp(12), context.dp(12), context.dp(12))

        letterView.setTextSize(16f)
        letterView.setTypeface(letterView.typeface, Typeface.BOLD)
        letterView.gravity = Gravity.CENTER
        addView(letterView, LayoutParams(context.dp(34), context.dp(34)))

        textView.setTextSize(18f)
        textView.isFocusable = false
        val textParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        textParams.marginStart = context.dp(12)
        addView(textView, textParams)

        paint()
    }

    /** يملأ الحرف والنص، ويحط الوصف اللي قارئ الشاشة بيقوله. / Fills the letter and the text, and sets what a screen reader says. */
    fun bind(letter: String?, text: String, description: String) {
        letterView.text = letter.orEmpty()
        letterView.visibility = if (letter == null) GONE else VISIBLE
        textView.text = text
        contentDescription = description
    }

    /** الحالة بعد الاختيار: المحدد بإطاره الذهبي وتعبئته الكريمية، والباقي زي ما هو وقابل للاختيار. */
    fun setChosen(isChosen: Boolean) {
        chosen = isChosen
        isEnabled = true
        isSelected = isChosen
        alpha = 1f
        paint()
    }

    private fun paint() {
        val gold = Tiles.color(context, R.attr.maatHeading)
        val edge = Tiles.color(context, R.attr.maatStroke)
        val ink = Tiles.color(context, R.attr.maatText)
        val accent = Tiles.color(context, R.attr.maatAccent2)
        val card = Tiles.color(context, R.attr.maatCard)

        // الكحلي مالوش كريمي: الخيار المختار بياخد تعبئة داكنة دافئة والنص بيفضل فاتح، عشان يبقى
        // أريح للعين من الكريمي الساطع (سميرة، الجولة التانية، البند ٧). التباين في الكحلي: النص
        // ٩.٩٨:١ والنص الثانوي ٦.١:١ والحرف الغامق على الذهبي ١٠.٨٨:١.
        // Navy has no cream: the chosen option takes a dark warm fill and the text stays light, which
        // is easier on the eye than the bright cream (Samira, round two, item 7). Contrast in navy:
        // the text 9.98:1, the secondary text 6.1:1, and the dark letter on the gold 10.88:1.
        val dark = com.maat.legal.util.ThemeManager.isDark(context)
        val fill = if (!chosen) card else if (dark) CHOSEN_DARK else CREAM
        val onFill = if (dark) ink else INK_ON_CREAM
        val letterInk = if (dark) INK_ON_GOLD else android.graphics.Color.WHITE

        // بطاقة الاختيار: المختار إطار ذهبي ٢ وتعبئة كريمي في الفاتح وداكنة في الكحلي، وغيره حد
        // رفيع بلون الفواصل.
        // The option card: the chosen one takes a 2dp gold edge and a fill that is cream in the light
        // mode and dark in navy; the others keep a thin divider-coloured edge.
        background = GradientDrawable().apply {
            cornerRadius = context.dp(16).toFloat()
            setColor(fill)
            setStroke(context.dp(if (chosen) 2 else 1), if (chosen) gold else edge)
        }
        // الدايرة بتاعة الحرف: ذهبية ممتلئة للمختار، وحد أزرق فاتح لغيره.
        // The letter's circle: filled gold for the chosen one, a light blue edge for the others.
        letterView.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (chosen) {
                setColor(gold)
                setStroke(0, gold)
            } else {
                setColor(0x00000000)
                setStroke(context.dp(1), accent)
            }
        }
        letterView.setTextColor(if (chosen) letterInk else accent)
        textView.setTextColor(if (chosen) onFill else ink)
    }
}
