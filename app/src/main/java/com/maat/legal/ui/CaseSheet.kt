package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.maat.legal.R
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.toArabicDigits

/**
 * A case opens as a page that rises from the bottom and fills about half the screen. The screen
 * behind it stays visible, like a notebook page laid on top. The X is on the left.
 * Inside: the case number in large type; the court, number and session in one tile; the ruling
 * exactly as published in a strong gold tile; the explanation in its own tile; and the source link
 * in a tile of its own that opens the link when pressed.
 */
object CaseSheet {

    class Data(
        val title: String, val court: String, val number: String, val year: String, val session: String,
        val ruling: String, val correction: String?, val explanation: String?, val sourceUrl:String, val sourceLabel: String,
        val mksegyptUrl: String
    )

    /** عنوان قسم صغير ذهبي جوه الورقة، بيتقري كعنوان. / A small gold section title inside the sheet, read as a heading. */
    private fun goldHeading(ctx: Context, text: String, tag: String): TextView {
        val tv = TextView(ctx)
        tv.setTextAppearance(R.style.Maat_Secondary)
        tv.textSize = 15f
        tv.setTypeface(tv.typeface, android.graphics.Typeface.BOLD)
        tv.text = text
        tv.setTextColor(Tiles.color(ctx, R.attr.maatAccent2))
        tv.isFocusable = true
        tv.tag = tag
        AccessibilityHelper.markHeading(tv)
        return tv
    }

    fun show(ctx: Context, d: Data): BottomSheetDialog {
        val dialog = BottomSheetDialog(ctx)
        val dp = { v: Int -> Tiles.dp(ctx, v) }

        val root = LinearLayout(ctx)
        root.orientation = LinearLayout.VERTICAL
        root.background = ContextCompat.getDrawable(ctx, R.drawable.bg_sheet)

        // زر الإغلاق في اليمين زي الملف، في أي اتجاه للكتابة.
        // The close button on the physical right, as the design file says, whatever the layout direction.
        val top = FrameLayout(ctx)
        val close = ImageButton(ctx)
        close.id = R.id.sheetClose
        close.setImageResource(R.drawable.ic_close)
        close.imageTintList = android.content.res.ColorStateList.valueOf(Tiles.color(ctx, R.attr.maatAccent2))
        close.background = ContextCompat.getDrawable(ctx, R.drawable.bg_person_circle)
        close.contentDescription = ctx.getString(R.string.sheet_close_desc)
        close.setPadding(dp(12), dp(12), dp(12), dp(12))
        close.setOnClickListener { dialog.dismiss() }
        top.addView(close, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.RIGHT or Gravity.CENTER_VERTICAL))
        // رقم القضية في سطر لوحده تحت المقبض وزر الإغلاق، عشان ميزاحمش الزر ولا يتقطع.
        // The case number on a line of its own under the handle and the close button, so it never
        // crowds the button or breaks in two.
        val numberText = ctx.getString(R.string.case_sheet_number, d.number.toArabicDigits(), d.year.toArabicDigits())
        val big = TextView(ctx)
        big.tag = "case_big_number"
        big.setTextAppearance(R.style.Maat_Display)
        big.textSize = 24f
        big.setTypeface(big.typeface, android.graphics.Typeface.BOLD)
        big.text = numberText
        big.isFocusable = true
        AccessibilityHelper.markHeading(big)
        // مقبض صغير فوق، زي الملف.
        // The small handle above, as the design file has it.
        val handle = View(ctx)
        handle.background = ContextCompat.getDrawable(ctx, R.drawable.bg_nav_line)
        root.addView(handle, LinearLayout.LayoutParams(dp(44), dp(4)).also {
            it.gravity = Gravity.CENTER_HORIZONTAL; it.topMargin = dp(10)
        })
        root.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).also { it.setMargins(dp(12), dp(4), dp(12), 0) })

        val body = LinearLayout(ctx)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(dp(16), dp(4), dp(16), dp(24))
        body.addView(big, Tiles.lp(ctx, 0))
        // العنوان بيتحط بس لو بيقول حاجة زيادة على رقم القضية، عشان ميتكررش مرتين فوق بعض.
        // The title goes in only when it says more than the case number, so it is not said twice.
        val titleText = d.title.toArabicDigits()
        val repeatsNumber = titleText.contains(d.number) && titleText.contains(d.year)
        if (titleText.isNotBlank() && !repeatsNumber && !titleText.startsWith("القضية رقم")) {
            body.addView(Tiles.heading(ctx, titleText, 20f, "case_title"), Tiles.lp(ctx, 4))
        }

        // Court, number, session: one tile, three lines.
        // «المحكمة الدستورية العليا» بتتكتب مرة واحدة، مش «المحكمة: المحكمة الدستورية العليا».
        // The court is written once, never "the court: the Supreme Constitutional Court".
        val courtLine = if (d.court.contains("المحكمة")) d.court else ctx.getString(R.string.case_court, d.court)
        val info = listOf(
            courtLine,
            ctx.getString(R.string.case_session_line, d.session.toArabicDigits())
        ).joinToString("\n")
        body.addView(Tiles.tile(ctx, info, Tiles.Tone.PLAIN, 17f, tag = "case_info"), Tiles.lp(ctx, 12))

        // المنطوق: عنوان صغير ذهبي، وبعده النص زي ما هو منشور.
        // The ruling: a small gold heading, then the text exactly as published.
        body.addView(goldHeading(ctx, ctx.getString(R.string.case_ruling_heading), "case_ruling_heading"), Tiles.lp(ctx, 16))
        val ruling = Tiles.tile(ctx, d.ruling, Tiles.Tone.PLAIN, 17f, tag = "case_ruling")
        body.addView(ruling, Tiles.lp(ctx, 6))

        d.correction?.let {
            body.addView(Tiles.tile(ctx, ctx.getString(R.string.case_correction_heading) +":\n" + it, Tiles.Tone.PLAIN, 16f, tag = "case_correction"), Tiles.lp(ctx, 12))
        }
        d.explanation?.let {
            body.addView(goldHeading(ctx, ctx.getString(R.string.case_explanation_heading), "case_explanation_heading"), Tiles.lp(ctx, 16))
            body.addView(Tiles.tile(ctx, it, Tiles.Tone.PLAIN, 17f, tag = "case_explanation"), Tiles.lp(ctx, 6))
        }
        // بطاقة المصدر: دبوس 18 جنب سطر المصدر، والنطاق 11 تحته، وأيقونة الرابط 18 في أقصى اليسار،
        // وحشوة 14 أفقيًا و11 رأسيًا. البطاقة كلها بتفتح الرابط.
        // The source card: an 18dp pin beside the source line, the 11dp domain under it, an 18dp
        // link icon at the far left, and 14dp horizontal / 11dp vertical padding. The card opens the link.
        val card = LinearLayout(ctx)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        card.setPadding(dp(14), dp(11), dp(14), dp(11))
        card.tag = "case_source_link"
        card.background = ContextCompat.getDrawable(ctx, R.drawable.bg_tile_gold_ripple)
        card.contentDescription = ctx.getString(R.string.case_source_desc, d.sourceLabel)

        val words = LinearLayout(ctx)
        words.orientation = LinearLayout.VERTICAL
        val line = LinearLayout(ctx)
        line.orientation = LinearLayout.HORIZONTAL
        line.gravity = Gravity.CENTER_VERTICAL
        val pin = ImageView(ctx)
        pin.setImageResource(R.drawable.ic_pin)
        pin.setColorFilter(Tiles.color(ctx, R.attr.maatAccent2))
        line.addView(pin, LinearLayout.LayoutParams(dp(18), dp(18)).also { it.marginEnd = dp(8) })
        val label = TextView(ctx)
        label.text = ctx.getString(R.string.case_source_line, d.sourceLabel)
        label.textSize = 12.5f
        label.typeface = android.graphics.Typeface.create(label.typeface, android.graphics.Typeface.BOLD)
        // لون سطر المصدر من ملف التصميم في الثيم الفاتح (#4A473F)، والكحلي بيفضل بلون نصه.
        // The source line's colour is the design file's in the light theme (#4A473F); navy keeps its
        // own text colour.
        label.setTextColor(
            if (com.maat.legal.util.ThemeManager.isDark(ctx)) Tiles.color(ctx, R.attr.maatText)
            else 0xFF4A473F.toInt()
        )
        line.addView(label)
        words.addView(line)
        // النطاق من رابط المصدر نفسه، مش مكتوب بإيدينا. / The domain comes from the link itself.
        val host = Uri.parse(d.sourceUrl).host.orEmpty().removePrefix("www.")
        if (host.isNotBlank()) {
            val domain = TextView(ctx)
            domain.text = host
            domain.textSize = 11f
            // النطاق رمادي فاتح (#A9A395) في الفاتح، ولون النص الثانوي في الكحلي.
            // The domain is the pale grey (#A9A395) in the light theme, and the secondary text colour
            // in navy.
            domain.setTextColor(
                if (com.maat.legal.util.ThemeManager.isDark(ctx)) Tiles.color(ctx, R.attr.maatTextSecondary)
                else 0xFFA9A395.toInt()
            )
            words.addView(domain)
        }
        card.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val arrow = ImageView(ctx)
        arrow.setImageResource(R.drawable.ic_link)
        arrow.setColorFilter(Tiles.color(ctx, R.attr.maatAccent2))
        card.addView(arrow, LinearLayout.LayoutParams(dp(18), dp(18)))

        // مساحة اللمس 48 على الأقل، والشكل زي ما هو. / A 48dp touch area at least, the visual as it is.
        card.minimumHeight = dp(48)
        card.isClickable = true
        card.isFocusable = true
        card.setOnClickListener {
            try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(d.sourceUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (e: Exception) { Toast.makeText(ctx, R.string.link_failed, Toast.LENGTH_SHORT).show() }
        }
        body.addView(card, Tiles.lp(ctx, 12))

        // مصدر الحكم على موقع مركز الذاكرة والمعرفة: لو السجل معاه رابط صفحته، بيظهر سطر ذهبي بيفتح؛
        // ولو مش معاه، بيظهر السطر العام في مكانه، مش كأن فيه حاجة ناقصة.
        // The ruling's page on the Knowledge and Memory Centre site: when the record carries its own link
        // a gold row opens it; when it does not, the general line stands in its place without looking
        // like something is missing.
        val mk = d.mksegyptUrl.trim()
        if (mk.startsWith("http")) {
            val mkTile = Tiles.tile(ctx, ctx.getString(R.string.case_mksegypt_line), Tiles.Tone.SOFT, 18f, gold = true, bold = true, tag = "case_source_mksegypt")
            mkTile.contentDescription = ctx.getString(R.string.case_mksegypt_desc)
            Tiles.asLink(mkTile) {
                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mk)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                catch (e: Exception) { Toast.makeText(ctx, R.string.link_failed, Toast.LENGTH_SHORT).show() }
            }
            mkTile.background = ContextCompat.getDrawable(ctx, R.drawable.bg_tile_gold_ripple)
            body.addView(mkTile, Tiles.lp(ctx, 12))
        } else {
            body.addView(Tiles.tile(ctx, ctx.getString(R.string.rulings_source_line), Tiles.Tone.PLAIN, 17f, tag = "case_source_note"), Tiles.lp(ctx, 12))
        }

        val scroll = NestedScrollView(ctx)
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        dialog.setContentView(root)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View> (com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            val half = ctx.resources.displayMetrics.heightPixels / 2
            sheet?.layoutParams?.height = (ctx.resources.displayMetrics.heightPixels * 0.9).toInt()
            val b = BottomSheetBehavior.from(sheet ?: return@setOnShowListener)
            b.peekHeight = half
            b.isFitToContents = true
            b.skipCollapsed = false
            b.state = BottomSheetBehavior.STATE_COLLAPSED
            AccessibilityHelper.focusFor(big)
        }
        dialog.show()
        return dialog
    }
}
