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
 *
 * One exam option: a letter in a circle at the start of the row (the right, in Arabic) and the
 * option's text. The chosen one takes a gold edge, a cream fill and a filled gold circle with a
 * white letter; the rest keep a thin divider-coloured edge and stay selectable — the answer changes
 * until the reader moves on.
 */
class ChoiceCard(ctx: Context) : LinearLayout(ctx) {

    val letterView = TextView(ctx)
    val textView = TextView(ctx)
    private var chosen = false

    private companion object {
        /** التعبئة الكريمية للخيار المختار. / The cream fill of the chosen option. */
        const val CREAM = 0xFFFBF3DE.toInt()
        /** حبر غامق على الكريمي، في الوضعين. / Dark ink on the cream, in both themes. */
        const val INK_ON_CREAM = 0xFF241F16.toInt()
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
    /** The chosen state: the chosen option takes its gold edge and cream fill, the rest stay as they are and stay selectable. */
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

        // بطاقة الاختيار: المختار إطار ذهبي ٢ وتعبئة كريمي، وغيره حد رفيع بلون الفواصل.
        // The option card: the chosen one takes a 2dp gold edge and a cream fill; the others keep a
        // thin divider-coloured edge.
        background = GradientDrawable().apply {
            cornerRadius = context.dp(16).toFloat()
            setColor(if (chosen) CREAM else card)
            setStroke(context.dp(if (chosen) 2 else 1), if (chosen) gold else edge)
        }
        // الدايرة بتاعة الحرف: ذهبية ممتلئة وحرف أبيض للمختار، وحد أزرق فاتح لغيره.
        // The letter's circle: filled gold with a white letter for the chosen one, a light blue edge
        // for the others.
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
        letterView.setTextColor(if (chosen) android.graphics.Color.WHITE else accent)
        textView.setTextColor(if (chosen) INK_ON_CREAM else ink)
    }
}
