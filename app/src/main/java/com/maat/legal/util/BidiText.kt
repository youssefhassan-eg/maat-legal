package com.maat.legal.util

/**
 * عزل الاتجاه للأجزاء اللي اتجاهها غير اتجاه السطر، زي بريد إلكتروني جوه سطر عربي.
 */
object BidiText {

    /** بداية عزل من الشمال / left-to-right isolate start. */
    private const val LRI = "\u2066"

    /** نهاية العزل / pop directional isolate. */
    private const val PDI = "\u2069"

    /** نص لاتيني معزول في اتجاهه. / A left-to-right run isolated in its own direction. */
    fun ltr(text: String): String = LRI + text + PDI
}
