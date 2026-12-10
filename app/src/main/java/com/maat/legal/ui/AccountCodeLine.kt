package com.maat.legal.ui

import android.content.Context
import com.maat.legal.R
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.SignedInUser

/**
 * سطر كود الحساب في الملف الشخصي: الكود، ومعاه إنه هو اللي الدخول بيحصل بيه، عشان قارئ الشاشة لما
 * يقف على السطر لوحده يفهم من غير ما يقرا الشاشة كلها. النوع مابيتقالش في السطر لأن الكود نفسه فيه
 * كلمة النوع في آخره، فالسطر كان هيقرا الكلمة مرتين. والحالات اللي مالهاش كود بتتقال بنفس كلام
 * شاشة «كود الحساب» حرفيًا، فمايبقاش فيه صياغتين لحالة واحدة.
 *
 * The account code line in the profile: the code, with the fact that it is what the person signs in
 * with, so the screen reader understands the line on its own. The type is not said in the line
 * because the code itself ends with the type word, so the line would say that word twice. States
 * that carry no code are said in the access-code screen's own words, so one state never has two
 * wordings.
 */
object AccountCodeLine {

    /** السطر، أو نص فاضي للمعلم: حسابه مالوش كود. / The line, or empty for a teacher, whose account has no code. */
    fun profileLine(c: Context, user: SignedInUser): String {
        if (Accounts.isTeacher(c, user.email)) return ""
        if (!Accounts.verified(c, user.uid)) return c.getString(R.string.code_state_missing)
        val code = Accounts.code(c, user.uid)
        if (code.isBlank()) return c.getString(R.string.code_state_legacy)
        // النوع لسه بيتشيك عليه، مش عشان يتكتب في السطر، بس عشان كود مالوش نوع معروف يتقري قديم.
        // The type is still checked, not to be written in the line, but so a code with no known type
        // reads as an old account.
        val label = com.maat.legal.util.codeTypeLabelRes(Accounts.codeType(c, user.uid))
        if (label == 0) return c.getString(R.string.code_state_legacy)
        return c.getString(R.string.profile_code_line, code)
    }
}
