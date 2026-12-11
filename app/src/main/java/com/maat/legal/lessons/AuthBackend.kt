package com.maat.legal.lessons

/**
 * الهوية والحساب: مين داخل، وملفه الشخصي، وكود الطالب، وطلب المعلم، والإعدادات.
 * Identity and account: who is signed in, their profile, the student code, the teacher request
 * and the settings.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface AuthBackend : BackendBase {

    fun currentUser(): SignedInUser?

    fun signIn(email: String, password: String, done: (Result<SignedInUser>) -> Unit)

    fun signUp(email: String, password: String, done: (Result<SignedInUser>) -> Unit)

    /**
     * دخول بحساب جوجل: شاشة جوجل بترجع توكن الهوية، والباك إند بيحوله لبيانات اعتماد ويدخل بيه.
     * زي باقي كتابات الباك إند، مفيش ديفولت: كل باك إند لازم يعملها.
     */
    fun signInWithGoogle(idToken: String, done: (Result<SignedInUser>) -> Unit)

    fun signOut()

    /** Whether the signed-in account has a verified email. The teacher rules require it. */
    fun isEmailVerified(): Boolean

    /** Sends the Firebase verification mail to the signed-in account. */
    fun sendVerification(done: (Result<Unit>) -> Unit)

    /** Reloads the signed-in user so a just-verified email is seen without signing out. */
    fun reloadUser(done: (Result<SignedInUser>) -> Unit)

    /** Sets the account display name. */
    fun setDisplayName(name: String, done: (Result<Unit>) -> Unit)

    /** Writes this account into the users collection (created on first call, last-seen and name afterwards). */
    fun registerUser(user: SignedInUser, done: (Result<Unit>) -> Unit)

    /** بيكتب النوع وتاريخ الميلاد وكفيف/مبصر على مستند المستخدم. */
    fun saveProfile(gender: String, birthdate: String, blind: String, done: (Result<Unit>) -> Unit)

    /** بيكتب المحافظة والجامعة والكلية على مستند المستخدم علشان تظهر في ملف الطالب. */
    fun saveStudyPlace(governorate: String, university: String, faculty: String, done:(Result<Unit>) -> Unit)

    /** Suspended flag, teacher approval and teacher-request state for the signed-in account.*/
    fun fetchAccount(user: SignedInUser, done: (Result<AccountState>) -> Unit) = noBackend(done)

    /** Files a pending teacher request for the signed-in account. */
    fun requestTeacher(user: SignedInUser, done: (Result<Unit>) -> Unit)

    /** رابط إعادة تعيين كلمة المرور على إيميل الحساب. / The password-reset link sent to the account's address. */
    fun sendPasswordReset(email: String, done: (Result<Unit>) -> Unit)

    /** يتحقق من كود ويحجزه للحساب الحالي، ويكتب نوعه على مستند الحساب. */
    fun redeemCode(code: String, done: (Result<AccessCode>) -> Unit)

    /**
     * بيرجّع إيميل صاحب كود الطالب. الكود معرّف مش سر، والقراءة دي بتحصل قبل الدخول لأن الدخول
     * بالإيميل والباسورد، والفهرس فيه الإيميل بس. الكود مش موجود = فشل بكود [AccessCode.NOT_FOUND].
     */
    fun resolveStudentCode(code: String, done: (Result<String>) -> Unit)

    // ------------------------------------------------------------- settings

    /**
     * إعدادات المستخدم من مستنده على Firebase، أو null لو لسه محفوظش حاجة.
     * The user's settings from their Firebase document, or null when nothing is stored yet.
     */
    fun getUserSettings(user: SignedInUser, done: (Result<Map<String, Any>?>) -> Unit) = noBackend(done)

    /** بيحفظ إعدادات المستخدم على مستنده هو بس. / Saves the settings on the user's own document. */
    fun saveUserSettings(user: SignedInUser, values: Map<String, Any>, done: (Result<Unit>) -> Unit)
}
