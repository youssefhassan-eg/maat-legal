package com.maat.legal.calls

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.maat.legal.util.ErrorLog

/**
 * سطور تشخيص المكالمات: بتتكتب في سجل الأخطاء على الجهاز وبتتبعت كمان مع تقارير الأخطاء، عشان
 * العطل يتقرا من داتا حقيقية بدل التخمين. مفيش أي سر هنا: المسار والحالة والكود بس، ولا توكن ولا
 * بيانات اعتماد.
 *
 * The call diagnostic lines: written to the device's error log and also sent with the error reports,
 * so a fault is read from real data instead of guessed. No secret here: the route, the status and the
 * code only, never a token or a credential.
 */
object CallDiagnostics {

    private const val TAG = "MaatCallDiag"

    /** إشعار مكالمة وصل وما اتفهمش. / A call push arrived and was not understood. */
    const val AREA_PUSH = "call_push"

    /** رد مكالمة من غير خادم ترحيل، أو طلب ترحيل فشل. / A call reply with no relay, or a relay request that failed. */
    const val AREA_RELAY = "call_relay"

    /** سطر الإشعار اللي ما اتفهمش، ومعاه معرّف المكالمة لو الإشعار كان شايله. */
    /** The line for a push that was not understood, with the call id when the push carried one. */
    fun pushLine(data: Map<String, String>): String {
        val id = data["callId"].orEmpty().trim().take(128)
        val from = data["fromUid"].orEmpty().trim().take(128)
        val role = data["callerRole"].orEmpty().trim().take(32)
        return "call push with no usable invite callId=" + id.ifBlank { "none" } +
            " fromUid=" + from.ifBlank { "none" } + " role=" + role.ifBlank { "none" }
    }

    /**
     * سطر الرد اللي جاله من غير `turn`: المسار، وحالة الرد، وكود الخطأ اللي جوه الرد لو فيه، وشكل
     * الجسم ([detail] من `CallApi.turnShape`: عدد العناوين بعد الفلترة والبريفيكس بس).
     *
     * The line for a reply that came with no `turn`: the route, the reply's status, the reply's own
     * error code when present, and the body's shape ([detail] from `CallApi.turnShape`: the address
     * count after filtering and the prefixes alone).
     */
    fun relayLine(route: String, status: Int, errorCode: String, detail: String = ""): String {
        val head = "route=" + route + " status=" + status + " turn=none error=" + errorCode.trim().ifBlank { "none" }.take(64)
        val tail = detail.replace('\n', ' ').trim().take(120)
        return if (tail.isEmpty()) head else head + " " + tail
    }

    /** سطر طلب الترحيل اللي فشل نفسه: المسار والكود. / The line for a relay request that failed itself. */
    fun relayFailedLine(route: String, errorCode: String): String =
        "route=" + route + " request_failed=" + errorCode.trim().ifBlank { "none" }.take(64)

    /** بيسجل سطر الإشعار الناقص، بالـContext اللي معالج الإشعار عنده. */
    /** Records the unreadable push, with the context the push handler already has. */
    fun pushUnreadable(context: Context, data: Map<String, String>) {
        write(context, AREA_PUSH, pushLine(data))
    }

    /** بيسجل سطر الرد الناقص من غير `Context`: النداء نفسه على خيط الشبكة ومش معاه شاشة. */
    /** Records the incomplete reply without a `Context`: the call runs on the network thread with no screen. */
    fun relayMissing(route: String, status: Int, errorCode: String, detail: String = "") {
        write(appContext(), AREA_RELAY, relayLine(route, status, errorCode, detail))
    }

    /** بيسجل سطر الطلب اللي فشل، من غير `Context` برضه. */
    /** Records the failed request, also without a `Context`. */
    fun relayFailed(route: String, errorCode: String) {
        write(appContext(), AREA_RELAY, relayFailedLine(route, errorCode))
    }

    /** الـContext العام بتاع التطبيق، أو null في الاختبارات اللي مالهاش Firebase. */
    /** The app's global context, or null in tests that have no Firebase. */
    private fun appContext(): Context? = try {
        FirebaseApp.getInstance().applicationContext
    } catch (e: Throwable) {
        null
    }

    /**
     * السطر محلي أولًا فمابيضيعش لو الرفع فشل، وبعدين رفع لـerrorReports. مابيرميش استثناء أبدًا:
     * تشخيص بايظ مايصحّش يوقف مكالمة.
     *
     * The line is written locally first so it is never lost when the upload fails, then uploaded to
     * errorReports. It never throws: a broken diagnostic must not stop a call.
     */
    private fun write(context: Context?, area: String, text: String) {
        val message = text.replace('\n', ' ').take(300)
        if (context == null) {
            // من غير Context مفيش ملف ولا رفع، فالسطر بيتكتب في اللوج بس.
            // Without a context there is no file and no upload, so the line goes to the log only.
            Log.w(TAG, message)
            return
        }
        try {
            ErrorLog.record(context, area, IllegalStateException(message))
            ErrorLog.upload(context, area, message) { }
        } catch (e: Throwable) {
            Log.w(TAG, "could not write the diagnostic line", e)
        }
    }
}
