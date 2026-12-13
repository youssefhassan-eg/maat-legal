package com.maat.legal.calls

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.maat.legal.BuildConfig

/**
 * توكن الجهاز: الـWorker بيدوّر عليه في `users/{uid}/devices` عشان يبعت المكالمة الجاية للجهاز ده
 * بالظبط. بيتكتب لما الحساب يدخل وكل مرة فايربيز يبدّل التوكن، وبيتمسح عند الخروج عشان جهاز
 * حد تاني مايتقرعش.
 *
 * The device token: the Worker looks for it in `users/{uid}/devices` so an incoming call reaches this
 * one phone. It is written when the account signs in and every time Firebase rotates the token, and
 * deleted on sign-out so another person's phone is never rung.
 */
object DeviceTokens {

    /** اسم المساحة في سجل الأخطاء. / The area name in the error log. */
    private const val AREA = "device_token"

    /** المنصة اللي بيتكتب في المستند. / The platform written on the document. */
    const val PLATFORM = "android"

    private const val PREFS = "maat_devices"
    private const val KEY_TOKEN = "last_token"

    /**
     * الاختبار بيحط بديل للكتابة هنا بدل فايربيز، عشان يشوف الفشل بيتسجل وبيتعاد.
     * Tests put a stand-in writer here instead of Firestore, so a failure can be seen being
     * recorded and retried.
     */
    @Volatile
    internal var writeOverride: ((String, String, (Boolean) -> Unit) -> Unit)? = null

    /** رقم المستند: التوكن نفسه، فالتكرار بيعدّل نفس المستند مش بيضيف واحد تاني. */
    /** The document id: the token itself, so a repeat updates one document instead of adding another. */
    fun docPath(uid: String, token: String): String = "users/$uid/devices/$token"

    /**
     * الحقول اللي الـWorker بيقراها، ومعاها نسخة التطبيق اللي على الجهاز. النسخة بتتكتب في نفس
     * الكتابة، ومش بتغير حاجة في المكالمات: لو القواعد رفضت الكتابة، السلوك زي الأول بالظبط.
     *
     * The fields the Worker reads, plus the app version installed on this phone. The version goes in
     * the same write and changes nothing about calls: when the rules reject the write, the behaviour
     * is exactly as before.
     */
    fun fields(token: String): Map<String, Any> = mapOf(
        "token" to token,
        "platform" to PLATFORM,
        "versionCode" to BuildConfig.VERSION_CODE,
        "versionName" to BuildConfig.VERSION_NAME,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    /** التوكن اللي اتكتب آخر مرة، عشان نقدر نمسحه عند الخروج. / The last token written, so sign-out can delete it. */
    fun lastToken(context: Context): String =
        prefs(context).getString(KEY_TOKEN, "").orEmpty()

    fun remember(context: Context, token: String) {
        prefs(context).edit().putString(KEY_TOKEN, token).apply()
    }

    /** بيسجّل توكن الجهاز للحساب الحالي. بيرجع false لو مفيش حساب أو فايربيز مش متاح. */
    /** Writes this device's token for the current account. false when nobody is signed in or Firebase is unavailable. */
    fun sync(context: Context, done: (Boolean) -> Unit = {}) {
        val uid = currentUid()
        if (uid.isEmpty()) {
            done(false)
            return
        }
        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                val token = try {
                    task.result.orEmpty().trim()
                } catch (e: Throwable) {
                    ""
                }
                if (token.isEmpty()) {
                    // التوكن نفسه ماجاش: بيتسجل، والفتحة الجاية بتحاول تاني، وإلا الحساب بيفضل
                    // غير متاح للمكالمات ومحدش يعرف ليه.
                    // The token itself did not arrive: it is recorded, the next launch tries again,
                    // otherwise the account stays unreachable for calls and nobody knows why.
                    com.maat.legal.util.ErrorLog.record(context, AREA, IllegalStateException("no token from Firebase for $uid"))
                    done(false)
                } else {
                    writeAndRecord(context, uid, token, done)
                }
            }
        } catch (e: Throwable) {
            com.maat.legal.util.ErrorLog.record(context, AREA, e)
            done(false)
        }
    }

    /** فايربيز بدّل التوكن: نكتب الجديد مكان القديم. / Firebase rotated the token: write the new one. */
    fun onNewToken(context: Context, token: String) {
        val uid = currentUid()
        if (uid.isEmpty() || token.isBlank()) return
        writeAndRecord(context, uid, token.trim()) { }
    }

    /** عند الخروج: يمسح مستند الجهاز ده قبل ما الحساب يخرج. / On sign-out: delete this device's document. */
    fun forget(context: Context, done: (Boolean) -> Unit = {}) {
        val uid = currentUid()
        val token = lastToken(context)
        if (uid.isEmpty() || token.isEmpty()) {
            done(false)
            return
        }
        try {
            db().collection("users").document(uid).collection("devices").document(token).delete()
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) prefs(context).edit().remove(KEY_TOKEN).apply()
                    done(task.isSuccessful)
                }
        } catch (e: Throwable) {
            done(false)
        }
    }

    /**
     * الكتابة مع محاولة تانية: لو القواعد رفضت أو الشبكة وقعت، بنحاول مرة كمان قبل ما نقول فشل،
     * والفشل بيتسجل في سجل الأخطاء عشان يبان في تقرير المستخدم بدل ما يختفي.
     * The write with one more try: when the rules refuse or the network drops, it tries once more
     * before it reports a failure, and the failure is written into the error log so it shows in the
     * user's report instead of vanishing.
     */
    internal fun writeAndRecord(context: Context, uid: String, token: String, done: (Boolean) -> Unit) {
        write(context, uid, token) { ok ->
            if (ok) { done(true); return@write }
            write(context, uid, token) { second ->
                if (!second) {
                    com.maat.legal.util.ErrorLog.record(context, AREA, IllegalStateException("device token write refused for $uid"))
                }
                done(second)
            }
        }
    }

    private fun write(context: Context, uid: String, token: String, done: (Boolean) -> Unit) {
        val standIn = writeOverride
        if (standIn != null) { standIn(uid, token, done); return }
        try {
            db().collection("users").document(uid).collection("devices").document(token)
                .set(fields(token))
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) remember(context, token)
                    done(task.isSuccessful)
                }
        } catch (e: Throwable) {
            done(false)
        }
    }

    private fun currentUid(): String = try {
        FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    } catch (e: Throwable) {
        ""
    }

    private fun db(): FirebaseFirestore = FirebaseFirestore.getInstance()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
