package com.maat.legal.lessons

/**
 * كود الطالب وطلب المعلم: تنزيل الكود، وقراءة صاحبه، وطلب إن الحساب يبقى معلم.
 * The student code and the teacher request: redeeming the code, reading whose it is, asking for a teacher account.
 *
 * كل دالة ليها شكلين: الشكل الجديد `suspend` اللي بيرجّع `Result` وهو اللي فيه المنطق، والشكل القديم
 * اللي بياخد `done` للشاشات اللي لسه ما اتحولتش. الشكل الجديد ليه افتراضي بيوصل للشكل القديم، فأي
 * تنفيذ قديم بيفضل شغال من غير سطر يتغير.
 *
 * Every function has two shapes: the new `suspend` one that returns a `Result` and holds the logic,
 * and the old one that takes `done` for the screens that have not moved yet. The new shape has a
 * default that reaches the old one, so any implementation still on the old shape keeps working
 * without a line changing.
 */
interface AccessCodeBackend : BackendBase {

    /** يتحقق من كود ويحجزه للحساب الحالي، ويكتب نوعه على مستند الحساب. */
    suspend fun redeemCode(code: String): Result<AccessCode> = suspendAnswer { redeemCode(code, it) }

    /**
     * بيرجّع إيميل صاحب كود الطالب. الكود معرّف مش سر، والقراءة دي بتحصل قبل الدخول لأن الدخول
     * بالإيميل والباسورد، والفهرس فيه الإيميل بس. الكود مش موجود = فشل بكود [AccessCode.NOT_FOUND].
     */
    suspend fun resolveStudentCode(code: String): Result<String> = suspendAnswer { resolveStudentCode(code, it) }

    /** Files a pending teacher request for the signed-in account. */
    suspend fun requestTeacher(user: SignedInUser): Result<Unit> = suspendAnswer { requestTeacher(user, it) }

    /** الشكل القديم: يتحقق من كود ويحجزه للحساب الحالي، ويكتب نوعه على مستند الحساب. */
    fun redeemCode(code: String, done: (Result<AccessCode>) -> Unit)

    /** الشكل القديم: بيرجّع إيميل صاحب كود الطالب، أو فشل بكود [AccessCode.NOT_FOUND]. */
    fun resolveStudentCode(code: String, done: (Result<String>) -> Unit)

    /** الشكل القديم: بيسجّل طلب معلم للحساب اللي داخل. / The old shape: files a pending teacher request. */
    fun requestTeacher(user: SignedInUser, done: (Result<Unit>) -> Unit)
}
