package com.maat.legal.ui

import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.maat.legal.databinding.ItemRowBinding
import com.maat.legal.util.AccessibilityHelper

/** One line item. [onClick] null means a non-interactive row such as a section header. */
data class Row(
    val text: String,
    val description: String = text,
    val isHeader: Boolean = false,
    val onClick: (() -> Unit)? = null
)

class RowAdapter : RecyclerView.Adapter<RowAdapter.Holder>() {

    private var rows: List<Row> = emptyList()

    fun submit(newRows: List<Row>) {
        rows = newRows
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = rows.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        val tv = holder.binding.rowText
        tv.text = row.text
        tv.contentDescription = row.description
        tv.setTypeface(null, if (row.isHeader) Typeface.BOLD else Typeface.NORMAL)
        if (row.isHeader) AccessibilityHelper.markHeading(tv)
        if (row.onClick != null) {
            tv.isClickable = true
            tv.setOnClickListener { row.onClick.invoke() }
        } else {
            tv.isClickable = false
            tv.setOnClickListener(null)
        }
    }

    class Holder(val binding: ItemRowBinding) : RecyclerView.ViewHolder(binding.root)
}
