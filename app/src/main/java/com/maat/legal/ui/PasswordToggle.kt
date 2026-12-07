package com.maat.legal.ui

import android.text.InputType
import android.widget.Button
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity
import com.maat.legal.R

/**
 * زرار إظهار وإخفاء كلمة المرور: الحالة الافتراضية مخفية، والزرار بيبدّل، ووصفه بيتغير مع الحالة عشان
 * قارئ الشاشة يقول اللي هيحصل. الحالة محفوظة بره الشاشة، فلو الشاشة اتبنت تاني بترجع زي ما كانت.
 *
 * The show/hide password button: hidden by default, the button flips it, and its description follows
 * the state so the screen reader says what will happen. The state lives outside the screen, so a screen
 * that is built again comes back the way it was.
 */
internal object PasswordToggle {

    @Volatile private var visible = false

    fun state(): Boolean = visible

    fun set(on: Boolean) { visible = on }

    /** بيركّب الزرار على الخانة ويرسم الحالة الحالية. / Attaches the button to the field and draws the current state. */
    fun attach(activity: AppCompatActivity, pass: EditText, toggle: Button) {
        fun render() {
            val on = visible
            pass.inputType = InputType.TYPE_CLASS_TEXT or
                (if (on) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD)
            val label = activity.getString(if (on) R.string.auth_hide_password else R.string.auth_show_password)
            toggle.text = label
            toggle.contentDescription = label
            // تبديل النوع بيرجّع المؤشر لأول النص، فبنرجّعه لآخره.
            // Switching the type moves the cursor to the start, so it is put back at the end.
            try { pass.setSelection(pass.text.length) } catch (e: Throwable) { }
        }
        render()
        toggle.setOnClickListener {
            visible = !visible
            render()
        }
    }
}
