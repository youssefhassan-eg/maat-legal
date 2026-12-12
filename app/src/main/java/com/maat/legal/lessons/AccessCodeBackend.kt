package com.maat.legal.lessons

/**
 * كود الطالب وطلب المعلم: تنزيل الكود، وقراءة صاحبه، وطلب إن الحساب يبقى معلم.
 * The student code and the teacher request: redeeming the code, reading whose it is, asking for a teacher account.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface AccessCodeBackend : BackendBase {

    /** يتحقق من كود ويحجزه للحساب الحالي، ويكتب نوعه على مستند الحساب. */
    fun redeemCode(code: String, done: (Result<AccessCode>) -> Unit)

    /**
     * بيرجّع إيميل صاحب كود الطالب. الكود معرّف مش سر، والقراءة دي بتحصل قبل الدخول لأن الدخول
     * بالإيميل والباسورد، والفهرس فيه الإيميل بس. الكود مش موجود = فشل بكود [AccessCode.NOT_FOUND].
     */
    fun resolveStudentCode(code: String, done: (Result<String>) -> Unit)

    /** Files a pending teacher request for the signed-in account. */
    fun requestTeacher(user: SignedInUser, done: (Result<Unit>) -> Unit)
}
