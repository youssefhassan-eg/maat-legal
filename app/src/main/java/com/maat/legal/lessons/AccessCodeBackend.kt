package com.maat.legal.lessons

/**
 * كود الطالب وطلب المعلم: تنزيل الكود، وقراءة صاحبه، وطلب إن الحساب يبقى معلم.
 * The student code and the teacher request: redeeming the code, reading whose it is, asking for a teacher account.
 *
 * الدوال `suspend` وبترجّع `Result`، والتنفيذ بيرمي اللي بيحصل في `resultOf` فاللي بيطلع منها نتيجة،
 * مش استثناء.
 * The functions are `suspend` and return a `Result`, and an implementation wraps what it does in
 * `resultOf`, so what leaves it is a result, never an exception.
 */
interface AccessCodeBackend : BackendBase {

    /** يتحقق من كود ويحجزه للحساب الحالي، ويكتب نوعه على مستند الحساب. */
    suspend fun redeemCode(code: String): Result<AccessCode>

    /**
     * بيرجّع إيميل صاحب كود الطالب. الكود معرّف مش سر، والقراءة دي بتحصل قبل الدخول لأن الدخول
     * بالإيميل والباسورد، والفهرس فيه الإيميل بس. الكود مش موجود = فشل بكود [AccessCode.NOT_FOUND].
     */
    suspend fun resolveStudentCode(code: String): Result<String>

    /** Files a pending teacher request for the signed-in account. */
    suspend fun requestTeacher(user: SignedInUser): Result<Unit>
}
