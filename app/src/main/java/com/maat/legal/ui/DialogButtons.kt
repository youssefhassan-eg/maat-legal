package com.maat.legal.ui

import android.content.Context
import android.content.res.ColorStateList
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.maat.legal.R

/**
 * أزرار النوافذ: تعبئتها ونصها من ستايل الزر اللي بيتطبق وقت الإنشاء، فييجوا ذهب التطبيق ونص
 * غامق مقروء.
 *
 * أزرار النوافذ كانت بتطلع رمادية بنص فاتح: الزر بيتعمل بسياق الشاشة، فتعبئته بتيجي من ستايل
 * Material الافتراضي، واللون اللي بيتحط في الكود بيتمسح لما الستايل بيتطبق بعد الإنشاء. الستايل
 * بيتطبق آخر حاجة، فمحدش بيلغيه.
 *
 * The dialog buttons: their fill and text come from the button style applied at construction, so they
 * come out in the app's gold with dark, readable text.
 *
 * The dialog buttons came out grey with light text: a button built with the screen's context took its
 * fill from Material's default style, and a colour set in code was overwritten when the style was
 * applied after construction. The style is applied last, so nothing overrides it.
 */
object DialogButtons {

    /** لون التعبئة الذهبي في السياق الحالي. / The gold fill colour in the current context. */
    fun gold(ctx: Context): ColorStateList = ColorStateList.valueOf(Tiles.color(ctx, R.attr.maatAccent))

    /** زر نافذة بتعبئة ذهب التطبيق. / A dialog button filled with the app's gold. */
    fun button(ctx: Context): Button {
        // اللون بييجي من ستايل الزر نفسه (defStyleRes)، مش من setTextColor: الستايل بيتطبق بعد
        // الإنشاء، فالكود اللي بيحط اللون كان بيتمسح والزر بيرجع لنص الشاشة الفاتح على الذهب.
        // The colour comes from the button's own style (defStyleRes), not setTextColor: the style is
        // applied after construction, so setting the colour in code was overwritten and the button fell
        // back to the screen's light text on gold.
        val style = if (com.maat.legal.util.ThemeManager.isDark(ctx)) R.style.Maat_Dialog_Button_Dark
        else R.style.Maat_Dialog_Button_Light
        // defStyleAttr = 0 عشان الستايل اللي بنمرّره هو اللي يتطبق: لو مرّرنا buttonStyle، السمة
        // بتحلّه لستايل الشاشة والستايل بتاعنا بيتجاهل.
        // defStyleAttr = 0 so the style we pass is the one applied: with buttonStyle the theme
        // resolves it to the screen's style and ours is ignored.
        return Button(ctx, null, 0, style).apply {
            // التعبئة من دروابل ذهبي لونه من السمة وزواياه ١٦: الزر العادي مش MaterialButton،
            // فتلوين الستايل مش بيوصله، ولما الستايل بقى يتطبق خلفيته بقت فاضية والتعبئة اختفت.
            // The fill is a gold drawable whose colour comes from the theme, with 16dp corners: a plain
            // Button is not a MaterialButton, so the style's tinting never reaches it, and once the
            // style applied, its background became empty and the fill disappeared.
            // الدروابل بيتلف في InsetDrawable بحشو 6dp فوق وتحت: ده كان بييجي من خلفية الزر
            // الافتراضية، ولما الخلفية بقت شكل عادي الأزرار لزقت في بعضها وبقت أطول.
            // The drawable is wrapped in an InsetDrawable with a 6dp inset top and bottom: the default
            // button background used to carry that, and with a plain shape the buttons touched each
            // other and grew taller.
            val inset = (6 * ctx.resources.displayMetrics.density).toInt()
            background = android.graphics.drawable.InsetDrawable(
                ContextCompat.getDrawable(ctx, R.drawable.bg_gold_button)!!, 0, inset, 0, inset
            )
            backgroundTintList = null
        }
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
