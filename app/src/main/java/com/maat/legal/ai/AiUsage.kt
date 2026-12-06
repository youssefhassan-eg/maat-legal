package com.maat.legal.ai

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * عدّاد الأسئلة اليومي لكل مستخدم، محفوظ مع حسابه في Firestore في مستند واحد لكل يوم.
 * الحد بيتقرا قبل السؤال، وبيزيد بعده، ولو وصل الحد الشاشة بتقول للمستخدم إنه يجرّب بكرة.
 *
 * The daily question counter for each user, kept with the account in Firestore, one document per
 * day. The count is read before a question and raised after it; at the limit the screen tells the
 * user to try tomorrow.
 */
object AiUsage {

    /** مفتاح اليوم بتوقيت الجهاز، زي 2026-12-06. / The day key in the device's timezone, e.g. 2026-12-06. */
    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun doc(uid: String) =
        FirebaseFirestore.getInstance().collection("users").document(uid).collection("aiUsage").document(today())

    /**
     * بيقرا الاستخدام الحالي: [used] عدد الأسئلة النهاردة، و[allowed] لو لسه مسموح له يسأل.
     * Reads the current usage: [used] questions today, and [allowed] whether another question fits.
     */
    fun read(uid: String, done: (used: Int, allowed: Boolean) -> Unit) {
        try {
            doc(uid).get()
                .addOnSuccessListener { snap ->
                    val used = (snap.getLong("count") ?: 0L).toInt()
                    done(used, used < AiConfig.DAILY_LIMIT)
                }
                .addOnFailureListener { done(0, true) }
        } catch (e: Throwable) {
            // لو القراءة فشلت مش بنقفل الشات على المستخدم؛ الحد بيتحسب محليًا كمان في الشاشة.
            // A failed read never locks the user out; the screen keeps its own count as well.
            done(0, true)
        }
    }

    /** بيسجل سؤالًا واحدًا على حساب المستخدم. / Records one question on the user's account. */
    fun record(uid: String) {
        try {
            doc(uid).set(mapOf("count" to FieldValue.increment(1L)), SetOptions.merge())
        } catch (e: Throwable) {
            // تسجيل فاشل مش بيمنع الإجابة؛ العدّاد المحلي في الشاشة بيمسك الحالة.
            // A failed record does not stop the answer; the screen's own count holds the case.
        }
    }
}
