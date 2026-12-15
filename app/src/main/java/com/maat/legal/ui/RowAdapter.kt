package com.maat.legal.ui

import android.content.res.ColorStateList
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.maat.legal.R
import com.maat.legal.databinding.ItemRowBinding
import com.maat.legal.databinding.ItemSquareBinding
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.TextLocale

/**
 * The row types of the design system, plus the section header.
 * A card is only ever drawn around something that opens or does something, so a header or a
 * sentence never looks like a button to the eye.
 */
enum class RowKind {
    /** A section title: larger type with a thin line under it, no box. */
    HEADER,
    /** Something that opens: the card. */
    PRIMARY,
    /** A fact or an empty-state sentence: plain text, no box, nothing to press. */
    SECONDARY,
    /** A control written as a row: the second accent colour, bold. */
    ACTION,
    /** A list entry: the title in large type, a thin line under it and an arrow on the left.*/
    NAV,
    /** A big square card with the title in large type and a mark underneath. */
    SQUARE,
    /** A tile: [Row.tone] picks plain, soft gold or strong gold. */
    TILE
}

/** One line item. [onClick] null means a non-interactive row such as a section header. */data class Row(
    val text: String,
    val description: String = text,
    val isHeader: Boolean = false,
    val onClick: (() -> Unit)? = null,
    val kind: RowKind = RowKind.PRIMARY,
    /** A drawable resource shown with the row: the arrow replacement on a tile, the mark under a square. */
    val icon: Int = 0,
    /** For TILE: 0 plain, 1 soft gold, 2 strong gold. */
    val tone: Int = 0
)

class RowAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var rows: List<Row> = emptyList()

    fun submit(newRows: List<Row>) {
        rows = newRows
        notifyDataSetChanged()
    }

    /** A two-column grid for squares; everything else spans the full width. */
    fun gridManager(ctx: android.content.Context): GridLayoutManager =
        GridLayoutManager(ctx, 2).also { lm ->
            lm.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int) =
                    if (rows.getOrNull(position)?.kind == RowKind.SQUARE) 1 else 2
            }
        }

    override fun getItemViewType(position: Int): Int = if (rows[position].kind ==RowKind.SQUARE) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return if (viewType == 1) SquareHolder(ItemSquareBinding.inflate(inf, parent, false))
        else Holder(ItemRowBinding.inflate(inf, parent, false))
    }

    override fun getItemCount(): Int = rows.size

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val row = rows[position]
        if (holder is SquareHolder) { bindSquare(holder, row); return }
        holder as Holder
        val tv = holder.binding.rowText
        val kind = if (row.isHeader) RowKind.HEADER else row.kind
        val ctx = tv.context
        val dp = ctx.resources.displayMetrics.density
        tv.contentDescription = row.description
        tv.setTextAppearance(
            when (kind) {
                RowKind.HEADER -> R.style.Maat_Title
                RowKind.PRIMARY -> R.style.Maat_Row_Primary
                RowKind.SECONDARY -> R.style.Maat_Row_Secondary
                RowKind.ACTION -> R.style.Maat_Row_Action
                RowKind.NAV -> R.style.Maat_Row_Primary
                RowKind.TILE -> R.style.Maat_Row_Primary
                RowKind.SQUARE -> R.style.Maat_Row_Primary
            }
        )
        tv.setCompoundDrawablesRelative(null, null, null, null)
        tv.text = row.text
        // الصف الإنجليزي بيتقرا بصوت إنجليزي زي شاشة القراءة: الطالب الكفيف بيسمع الصف مش بيفتحه.
        // An English row is read with an English voice like the reading screen: a blind student hears
        // the row without opening it.
        // الصف الإنجليزي بس بيتعلَّم إنجليزي؛ أي صف تاني بيرجع للغة السياق، عشان الصفوف
        // المعاد استخدامها ما تفضلش على إنجليزي من صف سابق.
        // Only an English row is marked English; every other row goes back to the context
        // language, so a recycled row cannot keep English from an earlier row.
        tv.textLocale = TextLocale.forText(row.text) ?: tv.context.resources.configuration.locales[0]
        val boxed = kind == RowKind.PRIMARY || kind == RowKind.ACTION
        tv.background = when {
            kind == RowKind.NAV -> ContextCompat.getDrawable(ctx, R.drawable.bg_nav_line)
            kind == RowKind.HEADER -> ContextCompat.getDrawable(ctx, R.drawable.bg_nav_line)
            kind == RowKind.TILE -> ContextCompat.getDrawable(
                ctx, when (row.tone) { 2 -> R.drawable.bg_tile_strong_ripple; 1 -> R.drawable.bg_tile_gold_ripple; else -> R.drawable.bg_tile_ripple }
            )
            boxed -> ContextCompat.getDrawable(ctx, R.drawable.bg_tile_ripple)
            else -> null
        }
        var padH = ((if (boxed || kind == RowKind.TILE) 18 else 4) * dp).toInt()
        var padV = ((if (boxed || kind == RowKind.TILE) 16 else 6) * dp).toInt()
        tv.minHeight = ((if (kind == RowKind.SECONDARY) 48 else 56) * dp).toInt()
        if (kind == RowKind.NAV) {
            padH = (4 * dp).toInt(); padV = (14 * dp).toInt()
            tv.minHeight = (64 * dp).toInt()
            val (first, rest) = split(row.text)
            val s = SpannableString(row.text)
            s.setSpan(AbsoluteSizeSpan(22, true), 0, first.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (rest.isNotEmpty()) {
                val from = row.text.length - rest.length
                s.setSpan(AbsoluteSizeSpan(15, true), from, row.text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                s.setSpan(ForegroundColorSpan(attr(tv, R.attr.maatTextSecondary)), from, row.text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            tv.text = s
            arrow(tv, com.maat.legal.util.Rtl.chevron(tv.context), 28)
        } else if (kind == RowKind.HEADER) {
            tv.textSize = 24f
            padH = (4 * dp).toInt(); padV = (12 * dp).toInt()
        } else if (kind == RowKind.TILE) {
            val (first, rest) = split(row.text)
            val s = SpannableString(row.text)
            s.setSpan(AbsoluteSizeSpan(20, true), 0, first.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (rest.isNotEmpty()) s.setSpan(AbsoluteSizeSpan(15, true), row.text.length -rest.length, row.text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            tv.text = s
            tv.setTextColor(attr(tv, if (row.tone == 2) R.attr.maatOnAccent else R.attr.maatText))
            if (row.icon != 0) arrow(tv, row.icon, 36, when (row.tone) { 2 -> R.attr.maatOnAccent; 0 -> R.attr.maatText; else -> R.attr.maatAccent2 })
            tv.compoundDrawablePadding = (12 * dp).toInt()
        }
        tv.setPadding(padH, padV, padH, padV)
        if (kind == RowKind.HEADER) AccessibilityHelper.markHeading(tv)
        if (row.onClick != null) {
            tv.setOnClickListener { row.onClick.invoke() }
            tv.isClickable = true
        } else {
            // Clear the listener first and the flag last, so a row with no action is never left
            // announcing itself as a button.
            tv.setOnClickListener(null)
            tv.isClickable = false
        }
    }

    private fun bindSquare(h: SquareHolder, row: Row) {
        val tv = h.binding.rowText
        tv.text = row.text
        // الصف الإنجليزي بس بيتعلَّم إنجليزي؛ أي صف تاني بيرجع للغة السياق، عشان الصفوف
        // المعاد استخدامها ما تفضلش على إنجليزي من صف سابق.
        // Only an English row is marked English; every other row goes back to the context
        // language, so a recycled row cannot keep English from an earlier row.
        tv.textLocale = TextLocale.forText(row.text) ?: tv.context.resources.configuration.locales[0]
        tv.contentDescription = row.description
        if (row.icon != 0) h.binding.squareIcon.setImageResource(row.icon)
        tv.setOnClickListener { row.onClick?.invoke() }
        tv.isClickable = row.onClick != null
        // The box is the touch target; TalkBack lands on the text, which carries the description.
        h.binding.squareBox.setOnClickListener { row.onClick?.invoke() }
    }

    private fun split(t: String): Pair<String, String> {
        val i = t.indexOf('\n')
        return if (i < 0) t to "" else t.substring(0, i) to t.substring(i + 1)
    }

    private fun attr(v: android.view.View, a: Int): Int {
        val ta = v.context.theme.obtainStyledAttributes(intArrayOf(a))
        val c = ta.getColor(0, 0)
        ta.recycle()
        return c
    }

    private fun arrow(tv: android.widget.TextView, res: Int, sizeDp: Int, colorAttr: Int =R.attr.maatAccent2) {
        val d = ContextCompat.getDrawable(tv.context, res)?.mutate() ?: return
        val px = (sizeDp * tv.context.resources.displayMetrics.density).toInt()
        d.setBounds(0, 0, px, px)
        d.setTintList(ColorStateList.valueOf(attr(tv, colorAttr)))
        tv.setCompoundDrawablesRelative(null, null, d, null)
    }

    class Holder(val binding: ItemRowBinding) : RecyclerView.ViewHolder(binding.root)
    class SquareHolder(val binding: ItemSquareBinding) : RecyclerView.ViewHolder(binding.root) }
