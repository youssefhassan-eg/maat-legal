package com.maat.legal.model

/**
 * اللافتة اللي بتتكتب قبل اسم القانون عشان المستخدم يعرف حالته قبل ما يفتح حاجة.
 *
 * قانون لسه ما بدأش سريانه ليه لافتته، والقانون الساري اللي نصه مش مقابَل ليه لافتة تانية. الحالتين
 * مختلفين في المعنى، فمينفعش ياخدوا نفس الكلمة. وسطر الحالة اللي جوه القانون هو اللي بيقول السبب
 * بالتفصيل؛ اللافتة دي مجرد تحذير سريع.
 *
 * The badge written before a law's name so the reader knows its state before opening anything. A law
 * that has not started yet gets one badge, and an in-force law whose text was never compared gets a
 * different one: the two mean different things, so they cannot share a word. The law's own status
 * line still carries the reason in full; this badge is only the short warning.
 */
object LawBadge {

    /** قانون صادر ولسه ما بدأش سريانه. / A law issued but not yet in force. */
    const val NOT_IN_FORCE = "[لم يبدأ سريانه] "

    /** قانون ساري، بس نصه ما اتقابلش بمصدر مطبوع. / In force, but its text was never compared. */
    const val TEXT_UNVERIFIED = "[نص غير مقابَل] "

    /** اللافتة المناسبة للحالة، أو نص فاضي لما القانون ساري ونصه متابَع. */
    /** The badge for that state, or an empty string when the law is in force and its text is tracked. */
    fun prefix(inForce: Boolean, warn: Boolean): String = when {
        !inForce -> NOT_IN_FORCE
        warn -> TEXT_UNVERIFIED
        else -> ""
    }
}
