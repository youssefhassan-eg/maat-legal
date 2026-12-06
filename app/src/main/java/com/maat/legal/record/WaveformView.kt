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
 */
class WaveformView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val bars = FloatArray(BARS) { 0f }
    private var next = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Feed one peak level, 0..32767. */
    fun push(amplitude: Int) {
        val level = (amplitude / 32767f).coerceIn(0f, 1f)
        bars[next] = level
        next = (next + 1) % BARS
        invalidate()
    }

    fun clear() {
        for (i in bars.indices) bars[i] = 0f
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
        for (i in 0 until BARS) {
            val index = (next + i) % BARS
            val h = (bars[index] * (height - 8)).coerceAtLeast(6f)
            val left = width - (i + 1) * w + 3f
            canvas.drawRoundRect(left, mid - h / 2f, left + w - 6f, mid + h / 2f, 4f, 4f, paint)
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
        const val BARS = 48
    }
}
