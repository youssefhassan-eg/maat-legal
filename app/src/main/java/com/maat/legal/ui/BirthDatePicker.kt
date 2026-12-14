package com.maat.legal.ui

import android.app.DatePickerDialog
import androidx.appcompat.app.AppCompatActivity
import java.util.Calendar
import java.util.Locale

/**
 * منتقي تاريخ الميلاد: مكان واحد للشاشتين (التسجيل وتعديل الملف الشخصي)، فالصيغة واحدة
 * (`yyyy-MM-dd`) والأرقام لاتينية دايمًا، والحد الأقصى هو النهاردة.
 *
 * The birthdate picker: one place for both screens (registration and edit profile), so the format is
 * one (`yyyy-MM-dd`), the digits are always Latin, and the latest allowed date is today.
 *
 * التكرار كان هو اللي خلّى شاشة تعديل الملف الشخصي تكتب صيغة تانية في نفس الحقل.
 *
 * The duplication is what let the edit-profile screen write a different format into the same field.
 */
object BirthDatePicker {

    /** الصيغة اللي بتتخزن في فايرستور. / The format stored in Firestore. */
    private const val PATTERN = "%04d-%02d-%02d"

    fun show(activity: AppCompatActivity, onPick: (String) -> Unit) {
        val today = Calendar.getInstance()
        val picker = DatePickerDialog(activity, { _, y, m, d ->
            onPick(String.format(Locale.US, PATTERN, y, m + 1, d))
        }, 2000, 0, 1)
        picker.datePicker.maxDate = today.timeInMillis
        picker.show()
    }
}
