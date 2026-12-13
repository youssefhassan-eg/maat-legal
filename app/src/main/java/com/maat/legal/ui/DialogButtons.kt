package com.maat.legal.ui

import android.content.Context
import android.content.res.ColorStateList
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import com.maat.legal.R

/**
 * أزرار النوافذ: تعبئتها ذهب التطبيق صريح، مش متروكة لستايل الزر.
 *
 * أزرار النوافذ كانت بتطلع رمادية: الزر بيتعمل بسياق الشاشة، فتعبئته بتيجي من ستايل Material
 * الافتراضي مش من ستايل أزرار التطبيق. التلوين هنا بيتحط على الزر نفسه، فما بيعتمدش على أي ستايل
 * ولا على سياق، وبيشتغل في كل نوافذ التطبيق بنفس الشكل.
 *
 * The dialog buttons: their fill is the app's gold, set explicitly rather than left to the button
 * style.
 *
 * The dialog buttons came out grey: a button built with the screen's context took its fill from
 * Material's default style instead of the app's button style. Tinting here is set on the button
 * itself, so it depends on no style and no context, and every dialog in the app comes out the same.
 */
object DialogButtons {

    /** لون التعبئة الذهبي في السياق الحالي. / The gold fill colour in the current context. */
    fun gold(ctx: Context): ColorStateList = ColorStateList.valueOf(Tiles.color(ctx, R.attr.maatAccent))

    /** زر نافذة بتعبئة ذهب التطبيق. / A dialog button filled with the app's gold. */
    fun button(ctx: Context): Button = Button(ctx).apply {
        backgroundTintList = gold(ctx)
        // النص الغامق على الذهب ٦.٧:١، والنص الفاتح عليه ١.٦:١ ومش بيتقري.
        // Dark ink on the gold is 6.7:1; light text on it is 1.6:1 and cannot be read.
        setTextColor(Tiles.color(ctx, R.attr.maatOnAccent))
    }

    /**
     * أزرار النافذة اللي جاية من AlertDialog نفسها (موافق، إلغاء، محايد) بتاخد نفس الذهب.
     * The window's own AlertDialog buttons (positive, negative, neutral) take the same gold.
     */
    fun tint(dialog: AlertDialog, ctx: Context) {
        val tint = gold(ctx)
        intArrayOf(
            android.app.AlertDialog.BUTTON_POSITIVE,
            android.app.AlertDialog.BUTTON_NEGATIVE,
            android.app.AlertDialog.BUTTON_NEUTRAL
        ).forEach { which ->
            val b = runCatching { dialog.getButton(which) }.getOrNull() ?: return@forEach
            b.backgroundTintList = tint
        }
    }
}
