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
        /** حبر غامق على الذهبي، لو السمة مالهاش onaccent. / Dark ink on the gold, when the theme has no onaccent. */
        const val INK_ON_GOLD = 0xFF2B2410.toInt()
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
        // الذهبي هو ذهب التطبيق نفسه في النسختين، فالخيار المحدد بيبقى ذهبي في الكحلي وفي الأبيض
        // والذهبي، ومفيش بني في الاختيار (سميرة، الجولة التالتة، البند ٤).
        // The gold is the app's own gold in both versions, so the chosen option is gold in navy and in
        // gold-and-white, and nothing brown is left in the choice (Samira, round three, item 4).
        val gold = Tiles.color(context, R.attr.maatAccent)
        val onGold = Tiles.color(context, R.attr.maatOnAccent).let { if (it == 0) INK_ON_GOLD else it }
        val edge = Tiles.color(context, R.attr.maatStroke)
        val ink = Tiles.color(context, R.attr.maatText)
        val accent = Tiles.color(context, R.attr.maatAccent2)
        val card = Tiles.color(context, R.attr.maatCard)

        val fill = if (!chosen) card else gold
        val onFill = if (chosen) onGold else ink
        val letterInk = if (chosen) onGold else accent

        // بطاقة الاختيار: المختار ذهبي بتعبئة ذهبية وإطار ذهبي ٢، وغيره حد رفيع بلون الفواصل.
        // The option card: the chosen one is gold, with a gold fill and a 2dp gold edge; the others
        // keep a thin divider-coloured edge.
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
        letterView.setTextColor(letterInk)
        textView.setTextColor(onFill)
    }
}
