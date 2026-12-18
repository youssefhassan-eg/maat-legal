package com.maat.legal.lawyer.fees

import com.maat.legal.util.toArabicDigits

/**
 * كتابة المبالغ للشاشة: أرقام عربية، وفاصلة عشرية عربية، ومن غير كسور زايدة. الحساب نفسه بأرقام
 * عادية في [FeeCalculator]، والتحويل هنا عند العرض بس.
 *
 * Writing amounts for the screen: Arabic digits, an Arabic decimal separator, no trailing zeroes. The
 * arithmetic itself uses plain numbers in [FeeCalculator]; the conversion happens here, on display.
 */
object FeeText {

    /** «١٠٥٠»، و«١٣٧٫٥»، و«٠٫٢٥». / "1050", "137.5" and "0.25" in Arabic digits. */
    fun amount(value: Double): String {
        val rounded = Math.round(value * 100.0) / 100.0
        val whole = Math.floor(rounded).toLong()
        val cents = Math.round((rounded - whole) * 100.0).toInt()
        val wholeText = whole.toString().toArabicDigits()
        if (cents == 0) return wholeText
        val centsText = cents.toString().padStart(2, '0').trimEnd('0')
        return wholeText + "٫" + centsText.toArabicDigits()
    }

    /**
     * قيمة الدعوى كما كتبها المحامي، أو null لو مش رقم موجب. الأرقام العربية الهندية والفارسية
     * بتتقري، والفاصلة العشرية العربية كمان، والفاصلة العادية بتتشال لأنها فاصل آلاف.
     *
     * The claim's value as the lawyer typed it, or null when it is not a positive number. Arabic-Indic
     * and Persian digits are read, so is the Arabic decimal separator, and a plain comma is dropped
     * because it separates thousands.
     */
    fun parseValue(text: String): Double? {
        val clean = ArabicNumbers.toWestern(text).replace(",", "").trim()
        if (clean.isEmpty()) return null
        val value = clean.toDoubleOrNull() ?: return null
        return if (value.isFinite() && value > 0) value else null
    }
}

/** الأرقام العربية الهندية والفارسية ← لاتينية، والفاصلة العشرية العربية ← نقطة. */
/** Arabic-Indic and Persian digits to Western digits, and the Arabic decimal separator to a point. */
internal object ArabicNumbers {
    fun toWestern(text: String): String = text.map { c ->
        when (c) {
            in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
            in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
            '\u066B' -> '.'
            else -> c
        }
    }.joinToString("")
}
