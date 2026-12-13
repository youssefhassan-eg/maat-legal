package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.maat.legal.R
import com.maat.legal.model.CassationRuling
import com.maat.legal.model.CassationSummary
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.toArabicDigits

/**
 * ورقة الحكم: رقم الطعن والسنة والتاريخ والتصنيف، ونص الحكم كامل زي ما هو منشور، ورابط صفحته على
 * المصدر. لو الحكم اتنشر تحت أكتر من طعن بنفس النص، الورقة بتقول كده بأرقام الطعون التانية بدل ما
 * تدّعي إنهم أحكام مختلفة.
 *
 * The ruling sheet: appeal number, year, date and classification; the full ruling text exactly as
 * published; and the link to its page at the source. When the source published the same text under
 * more than one appeal, the sheet says so with the other appeal numbers instead of presenting them
 * as separate judgments.
 */
object CassationSheet {

    fun show(ctx: Context, ruling: CassationRuling, siblings: List<CassationSummary>): BottomSheetDialog {
        val dialog = BottomSheetDialog(ctx)
        val dp = { v: Int -> Tiles.dp(ctx, v) }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(20))
        }
        val scroll = ScrollView(ctx)
        scroll.isFillViewport = true

        // زرار قفل مسمّى فوق الورقة، زي ورقة السوابق الدستورية: المستخدم مش محتاج يعرف إن الضغط
        // برّه بيقفلها، وقارئ الشاشة بيلاقي زرار اسمه «إغلاق».
        // A named close button at the top of the sheet, as the constitutional-case sheet has: the
        // person need not know that tapping outside closes it, and the screen reader finds a button
        // called "close".
        val close = android.widget.ImageButton(ctx).apply {
            setImageResource(R.drawable.ic_close)
            imageTintList = android.content.res.ColorStateList.valueOf(Tiles.color(ctx, R.attr.maatAccent2))
            background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_person_circle)
            contentDescription = ctx.getString(R.string.sheet_close_desc)
            tag = "ruling_close"
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(close, Tiles.lp(ctx, 4))

        val number = ctx.getString(
            R.string.ruling_sheet_number,
            ruling.appealNumber.toArabicDigits(),
            ruling.judicialYear.toArabicDigits()
        )
        val heading = Tiles.heading(ctx, number, 24f, tag = "ruling_number")
        root.addView(heading, Tiles.lp(ctx, 4))

        root.addView(
            Tiles.tile(ctx, ctx.getString(R.string.ruling_sheet_date, ruling.issueDate.toArabicDigits()), Tiles.Tone.PLAIN, 16f, tag = "ruling_date"),
            Tiles.lp(ctx, 10)
        )

        // التصنيف زي ما المصدر سجّله؛ الحكم اللي مالوش تصنيف في المصدر بيتقال كده صريح.
        // The classification as the source recorded it; a ruling with none at the source says so.
        val classification = if (ruling.classifications.isEmpty()) {
            ctx.getString(R.string.ruling_no_classification)
        } else {
            ruling.classifications.joinToString("، ")
        }
        root.addView(
            Tiles.tile(ctx, ctx.getString(R.string.ruling_sheet_classification, classification), Tiles.Tone.PLAIN, 16f, tag = "ruling_classification"),
            Tiles.lp(ctx, 8)
        )

        if (ruling.jointGroup != null) {
            val others = siblings.joinToString("، ") {
                ctx.getString(R.string.ruling_sheet_number, it.appealNumber.toArabicDigits(), it.judicialYear.toArabicDigits())
            }
            val note = if (others.isEmpty()) {
                ctx.getString(R.string.ruling_joint_note)
            } else {
                ctx.getString(R.string.ruling_joint_note) + " " + ctx.getString(R.string.ruling_joint_siblings, others)
            }
            root.addView(Tiles.tile(ctx, note, Tiles.Tone.SOFT, 15f, tag = "ruling_joint"), Tiles.lp(ctx, 8))
        }

        val textHeading = Tiles.tile(ctx, ctx.getString(R.string.ruling_sheet_text_h), Tiles.Tone.PLAIN, 15f, bold = true, gold = true, tag = "ruling_text_h")
        AccessibilityHelper.markHeading(textHeading)
        root.addView(textHeading, Tiles.lp(ctx, 12))

        // النص حرفي: من غير أي تعديل ولا تلخيص ولا تصحيح.
        // The text is verbatim: no editing, no summary, no correction.
        root.addView(Tiles.tile(ctx, ruling.text, Tiles.Tone.STRONG, 17f, tag = "ruling_text"), Tiles.lp(ctx, 6))

        // رابط الحكم على المصدر في سطر لوحده، وبيتقرا إنه زرار بيفتح الرابط.
        // The ruling's page at the source as its own line, read as a button that opens the link.
        val source = Tiles.tile(ctx, ruling.sourceUrl, Tiles.Tone.PLAIN, 15f, gold = true, tag = "ruling_source")
        source.contentDescription = ctx.getString(R.string.ruling_sheet_source_desc)
        source.setOnClickListener {
            try {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ruling.sourceUrl)))
            } catch (e: Exception) {
                // مفيش متصفح على الجهاز: الرابط ظاهر ومقروء، والمستخدم يقدر يفتحه من مكان تاني.
                // No browser on the device: the link is on screen and readable, and can be opened elsewhere.
                android.util.Log.w("MaatCassationSheet", "no browser for " + ruling.sourceUrl, e)
            }
        }
        root.addView(source, Tiles.lp(ctx, 10))

        // سطر الإسناد الحرفي اللي طلبه المصدر، جوه الحكم نفسه كمان.
        // The exact attribution line the source asked for, inside the ruling sheet too.
        root.addView(Tiles.tile(ctx, ctx.getString(R.string.rulings_source_line), Tiles.Tone.PLAIN, 15f, tag = "ruling_attribution"), Tiles.lp(ctx, 8))

        scroll.addView(root)
        dialog.setContentView(scroll)
        dialog.show()
        return dialog
    }
}
