package com.maat.legal.util

/**
 * عزل الاتجاه للأجزاء اللي اتجاهها غير اتجاه السطر، زي بريد إلكتروني جوه سطر عربي.
 *
 * Wrapping a run that reads left-to-right, such as an email address, inside an Arabic line, so the
 * line stays right to left and the address still reads the right way round. The two characters are
 * invisible; they only tell the text engine where the run starts and ends.
 */
object BidiText {

    /** بداية عزل من الشمال / left-to-right isolate start. */
    private const val LRI = "\u2066"

    /** نهاية العزل / pop directional isolate. */
    private const val PDI = "\u2069"

    /** نص لاتيني معزول في اتجاهه. / A left-to-right run isolated in its own direction. */
    fun ltr(text: String): String = LRI + text + PDI
}
