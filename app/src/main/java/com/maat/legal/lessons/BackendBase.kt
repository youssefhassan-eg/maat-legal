package com.maat.legal.lessons

/**
 * الأساس اللي كل واجهات الباك إند بتورثه: الفشل الواضح للدالة اللي مش متنفذة، والأكواد اللي
 * بتتعرض على الشاشة وسجل الأخطاء.
 * The base every backend interface inherits: the clear failure for an unimplemented call, and the
 * codes the screen and the error log show.
 */
interface BackendBase {

    /**
     * ميثود قراءة مش متعملة في الباك إند بترجع فشل واضح بكود، مش نجاح فاضي. النجاح الفاضي كان
     * بيخلي الشاشة تقول «مفيش حاجة» وهي أصلًا مش عارفة تسأل.
     */
    fun <T> noBackend(done: (Result<T>) -> Unit) {
        done(Result.failure(UnsupportedOperationException(NO_BACKEND)))
    }

    companion object {
        /** كود الفشل اللي بيتعرض على الشاشة وسجل الأخطاء. / The failure code the screen and log show. */
        const val NO_BACKEND = "NO_BACKEND"
        /** جوجل رجّع من غير توكن هوية، فمفيش بيانات اعتماد تتكوّن. */
        const val GOOGLE_NO_TOKEN = "GOOGLE_NO_TOKEN"
    }
}
