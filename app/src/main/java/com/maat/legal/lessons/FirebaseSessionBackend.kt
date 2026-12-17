package com.maat.legal.lessons

import com.google.android.gms.tasks.Task

/**
 * الجلسة: الدخول والخروج بكلمة سر أو بحساب جوجل، وتأكيد البريد، وإعادة تعيين كلمة السر.
 *
 * Session: sign-in and sign-out with a password or a Google account, the email
 * confirmation, and the password reset.
 */
class FirebaseSessionBackend : SessionBackend {

    override fun currentUser(): SignedInUser? = signedInUser()

    override fun signIn(email: String, password: String, done: (Result<SignedInUser>) -> Unit) = sign(true, email, password, done)

    override fun signUp(email: String, password: String, done: (Result<SignedInUser>) -> Unit) = sign(false, email, password, done)

    /**
     * الدخول بجوجل: التوكن بيتحول لبيانات اعتماد فايربيز، والحساب بيرجع زي أي دخول تاني.
     * أي فشل بيرجع Result، ومش بيطلع استثناء للشاشة.
     */
    override fun signInWithGoogle(idToken: String, done: (Result<SignedInUser>) -> Unit) {
        try {
            if (idToken.isBlank()) return done(Result.failure(IllegalStateException(SubmissionBackend.GOOGLE_NO_TOKEN)))
            val a = auth() ?: return done(Result.failure(IllegalStateException("no auth")))
            val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)
            a.signInWithCredential(credential).addOnCompleteListener { t ->
                val u = a.currentUser
                if (t.isSuccessful && u != null) {
                    done(Result.success(SignedInUser(u.uid, u.email.orEmpty(), u.displayName.orEmpty())))
                } else done(Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /**
     * فشل إرسال إيميل التوثيق بييجي في الـTask مش كاستثناء، فبنسجّله في ErrorLog من غير ما نوقف الدخول.
     * Sending can fail inside the returned Task rather than by throwing, so both paths are logged to ErrorLog
     * and the sign-in itself carries on.
     */
    private fun sendVerificationEmail(u: com.google.firebase.auth.FirebaseUser) {
        val area = "verification-email"
        try {
            u.sendEmailVerification().addOnFailureListener { e -> logFailure(area, e) }
        } catch (e: RuntimeException) {
            logFailure(area, e)
        }
    }

    private fun sign(existing: Boolean, email: String, password: String, done:(Result<SignedInUser>) -> Unit) {
        try {
            val a = auth() ?: return done(Result.failure(IllegalStateException("no auth")))
            val task = if (existing) a.signInWithEmailAndPassword(email, password) else a.createUserWithEmailAndPassword(email, password)
            task.addOnCompleteListener { t ->
                val u = a.currentUser
                if (t.isSuccessful && u != null) {
                    // إيميل التوثيق بيتبعت مع التسجيل، وبيتبعت تاني مع أي دخول والحساب لسه مش موثّق،
                    // عشان أول رسالة لو ضاعت أو اتقفلت يبقى فيه واحدة جديدة في البريد.
                    // The verification email goes out at registration, and again on any sign-in while
                    // the account is still unverified, so a first message that was lost or deleted is
                    // replaced by a fresh one.
                    if (!u.isEmailVerified) sendVerificationEmail(u)
                    done(Result.success(SignedInUser(u.uid, u.email.orEmpty(), u.displayName.orEmpty())))
                }
                else done(Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun signOut() { try { auth()?.signOut() } catch (e: Throwable) {
        // تسجيل الخروج من فايربيز: الشاشة بقت على حالة الخروج، وأول نداء لاحق بيعيد التحقق من الجلسة.
        // Firebase sign-out: the screen is already on the signed-out state, and any later call re-checks the session.
    } }
        // تسجيل الخروج من فايربيز: الحالة اللي المستخدم شايفها هي اللي على الشاشة،
        // ولو الجلسة فشلت في الخروج، أول نداء لاحق بيعيد التحقق منها.
        // Firebase sign-out: the screen already shows the signed-out state, and any
        // later call re-checks the session.

    override fun isEmailVerified(): Boolean = try {
        auth()?.currentUser?.isEmailVerified == true
    } catch (e: Throwable) {
        false
    }

    override fun sendVerification(done: (Result<Unit>) -> Unit) {
        try {
            val u = auth()?.currentUser ?: return done(Result.failure(IllegalStateException("no user")))
            u.sendEmailVerification().addOnCompleteListener { t ->
                if (t.isSuccessful) done(Result.success(Unit))
                else done(Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) {
            done(Result.failure(e))
        }
    }

    override fun reloadUser(done: (Result<SignedInUser>) -> Unit) {
        try {
            val u = auth()?.currentUser ?: return done(Result.failure(IllegalStateException("no user")))
            // Reload the account, then force a fresh ID token: the Firestore rules read email_verified
            // from the token, which keeps its old value until it is refreshed.
            u.reload().addOnCompleteListener { t ->
                if (!t.isSuccessful) { done(Result.failure(t.exception ?:IllegalStateException("failed"))); return@addOnCompleteListener }
                val cur = auth()?.currentUser
                if (cur == null) { done(Result.failure(IllegalStateException("no user"))); return@addOnCompleteListener }
                cur.getIdToken(true).addOnCompleteListener { k ->
                    if (k.isSuccessful) done(Result.success(SignedInUser(cur.uid, cur.email.orEmpty())))
                    else done(Result.failure(k.exception ?: IllegalStateException("failed")))
                }
            }
        } catch (e: Throwable) {
            done(Result.failure(e))
        }
    }

    override fun sendPasswordReset(email: String, done: (Result<Unit>) -> Unit) {
        try {
            val a = auth() ?: return done(Result.failure(IllegalStateException("no auth")))
            val to = email.trim()
            if (to.isEmpty()) return done(Result.failure(IllegalStateException("no email")))
            a.sendPasswordResetEmail(to).addOnCompleteListener { t ->
                if (t.isSuccessful) done(Result.success(Unit))
                else done(Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }
}
