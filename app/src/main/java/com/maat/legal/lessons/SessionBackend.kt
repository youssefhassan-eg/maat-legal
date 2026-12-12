package com.maat.legal.lessons

/**
 * الجلسة: مين داخل، والدخول والخروج، وتأكيد البريد، وإعادة تعيين كلمة السر.
 * The session: who is signed in, signing in and out, email verification, password reset.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface SessionBackend : BackendBase {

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

    /** رابط إعادة تعيين كلمة المرور على إيميل الحساب. / The password-reset link sent to the account's address. */
    fun sendPasswordReset(email: String, done: (Result<Unit>) -> Unit)
}
