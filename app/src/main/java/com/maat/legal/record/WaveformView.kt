package com.maat.legal.record

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/**
 * A live level meter for the recorder: one bar per sample, newest on the left in Arabic reading
 * order. It is a picture of the sound, nothing more, so it is hidden from TalkBack; the seconds
 * counter beside it is what gets spoken.
 *
 * القمم حادة ومتغيرة زي سرعة الكلام الطبيعي: كل عمود بياخد قمة الصوت بسرعة وبينزل بسرعة، ومعاها
 * نقشة ثابتة غير متساوية بتخلي الأعمدة اللي جنب بعض مختلفة الطول — مش تمويج ناعم متساوي
 * (سميرة، الجولة التانية، البند ٦).
 * The peaks are sharp and changing, the way natural speech is: every bar takes the sound's peak at
 * once and drops quickly, and a fixed uneven pattern makes neighbouring bars different heights — not
 * one smooth even ripple (Samira, round two, item 6).
 */
class WaveformView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val bars = FloatArray(BARS) { 0f }
    private var next = 0
    /** آخر قمة اتحطت، عشان القمة تنزل بالتدريج بدل ما تقع فجأة لصفر. */
    /** The last peak placed, so a peak falls away instead of dropping straight to zero. */
    private var held = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Feed one peak level, 0..32767. */
    fun push(amplitude: Int) {
        val level = (amplitude / 32767f).coerceIn(0f, 1f)
        held = maxOf(level, held * DECAY)
        bars[next] = held
        next = (next + 1) % BARS
        invalidate()
    }

    fun clear() {
        for (i in bars.indices) bars[i] = 0f
        held = 0f
        next = 0
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint.color = accentColor()
        val w = width.toFloat() / BARS
        val mid = height / 2f
        // قبل التسجيل كل المستويات صفر، فالأعمدة القصيرة كانت بتطلع خط متقطع مش مفهوم.
        // خط رفيع متصل بيقول «مفيش صوت لسه» بدل النقط.
        // Before recording every level is zero, and the short bars drew a dashed line nobody could
        // read; one continuous hairline says "nothing yet" instead of dots.
        if (bars.all { it == 0f }) {
            val edge = dividerColor()
            paint.color = edge
            canvas.drawRoundRect(0f, mid - 1.5f, width.toFloat(), mid + 1.5f, 3f, 3f, paint)
            return
        }
        val gap = (w * 0.3f).coerceAtLeast(1f)
        val barWidth = (w - gap).coerceAtLeast(1f)
        for (i in 0 until BARS) {
            val index = (next + i) % BARS
            // نقشة ثابتة غير متساوية على عرض الشاشة: العمود بيرتفع بنسبتها من قمته، فالأعمدة
            // المتجاورة مختلفة الطول وبتطلع قمم حادة مش قوس ناعم.
            // A fixed uneven pattern across the width: each column rises by its share of the peak, so
            // neighbouring columns differ and the row reads as sharp peaks, not a soft arc.
            val shape = 0.45f + 0.55f * PEAKS[i % PEAKS.size]
            val h = (bars[index] * shape * (height - 6f)).coerceAtLeast(3f)
            val left = width - (i + 1) * w + gap / 2f
            canvas.drawRoundRect(left, mid - h / 2f, left + barWidth, mid + h / 2f, 1.5f, 1.5f, paint)
        }
    }

    /** لون الفواصل في الثيم، للخط اللي بيبان وقت السكون. / The theme's divider colour, for the idle line.*/
    private fun dividerColor(): Int {
        val a =context.theme.obtainStyledAttributes(intArrayOf(com.maat.legal.R.attr.maatStroke))
        val c = a.getColor(0, 0xFF33517E.toInt())
        a.recycle()
        return c
    }

    private fun accentColor(): Int {
        val a =context.theme.obtainStyledAttributes(intArrayOf(com.maat.legal.R.attr.maatAccent2))
        val c = a.getColor(0, 0xFF8A5A00.toInt())
        a.recycle()
        return c
    }

    private companion object {
        /** عدد الأعمدة: أقل من الأول، فالموجة بتمشي أسرع على العرض. */
        /** The number of bars: fewer than before, so the wave crosses the width faster. */
        const val BARS = 36

        /** نسبة القمة اللي بتفضل بعد كل خطوة: نزول سريع، فالقمم بتبان منفصلة. */
        /** The share of a peak left after each step: a quick drop, so peaks read as separate. */
        const val DECAY = 0.7f

        /** نقشة ثابتة غير متساوية، بتدور على الأعمدة. / A fixed uneven pattern, cycled over the bars. */
        val PEAKS = floatArrayOf(
            0.95f, 0.18f, 0.72f, 0.10f, 0.88f, 0.40f, 1f, 0.26f, 0.60f, 0.14f,
            0.92f, 0.48f, 0.76f, 0.06f, 0.82f, 0.32f, 0.66f, 0.52f, 0.98f, 0.22f
        )
    }
}
