package com.maat.legal.lessons

import com.google.firebase.firestore.FieldValue

/**
 * استخدام كود الدخول وطلب حساب معلم.
 *
 * Redeeming an access code and asking for a teacher account.
 */
class FirebaseAccessCodeBackend : AccessCodeBackend {

    override fun requestTeacher(user: SignedInUser, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>()
            data["uid"] = user.uid; data["email"] = user.email; data["name"] = user.name
            data["status"] = "pending"; data["createdAt"] = FieldValue.serverTimestamp()
            d.collection("teacherRequests").document(user.uid).set(data).addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun redeemCode(code: String, done: (Result<AccessCode>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val u = auth()?.currentUser ?: return done(Result.failure(IllegalStateException("no user")))
            val clean = CodeFormats.cleanCode(code)
            if (clean.isBlank()) return done(Result.failure(IllegalStateException(AccessCode.NOT_FOUND)))
            // أشكال البحث بالترتيب: الشكل اللي اتكتب، وبعده — لو كان أربعتاشر رقم بس — التلاتة أشكال
            // بالكلمة. اللي بيسمع الكود أو بيكتبه على موبايل ممكن يفوّت الكلمة، ومش منطقي يتقاله الكود
            // مش موجود. والكلمة اللي في آخر الكود لازم تكون واحدة من التلاتة، وأي كلمة تانية بترجع بكود
            // الشكل بدل ما تدور في السحابة.
            // The lookup forms in order: the shape as typed, then — when it is the fourteen digits alone —
            // the three forms with the word. Someone who hears the code or types it on a phone may drop the
            // word, and it is not reasonable to be told the code does not exist. The word at the end has to
            // be one of the three, and any other word comes back with the shape's code instead of searching
            // the cloud.
            val candidates = CodeFormats.codeCandidates(clean)
                ?: return done(Result.failure(IllegalStateException(AccessCode.BAD_CODE)))
            if (candidates.isEmpty()) return done(Result.failure(IllegalStateException(AccessCode.NOT_FOUND)))
            val userRef = d.collection("users").document(u.uid)
            val task = d.runTransaction<AccessCode> { tr ->
                var key: String? = null
                var status = ""
                var assigned = ""
                var storedType = ""
                var university = ""
                for (c in candidates) {
                    val s = tr.get(d.collection(CODES).document(c))
                    if (!s.exists()) continue
                    key = c
                    status = s.getString("status").orEmpty()
                    assigned = s.getString("assignedTo").orEmpty()
                    storedType = s.getString("type").orEmpty()
                    university = s.getString("university").orEmpty()
                    break
                }
                val found = key ?: throw IllegalStateException(AccessCode.NOT_FOUND)
                if (status != AccessCode.STATUS_UNUSED) throw IllegalStateException(AccessCode.USED)
                // الكود المحجوز لصاحبه مايتصرفش لحساب تاني.
                // A code reserved for its owner cannot be taken by another account.
                if (assigned.isNotEmpty() && assigned != u.uid) throw IllegalStateException(AccessCode.RESERVED)
                // النوع بيتقري من لاحقة الكود اللي لقيناه الأول، وحقل type احتياطي للأكواد القديمة اللي
                // أرقام بس.
                // The type is read from the suffix of the code that was found first, and the type field is
                // the fallback for old codes that are digits only.
                val type = AccessCode.suffixOf(found).ifEmpty { storedType }
                // التلاتة أنواع المعروفة بس اللي بتتصرف: طالب وخريج ومدرّس.
                // Only the three known types are redeemed: student, graduate and teacher.
                if (type != AccessCode.TYPE_STUDENT && type != AccessCode.TYPE_GRADUATE &&
                    type != AccessCode.TYPE_TEACHER) throw IllegalStateException(AccessCode.NOT_FOUND)
                // الكود بيتحجز للحساب، ونوعه بيتكتب على مستنده في نفس المعاملة، والكود اللي بيتكتب على
                // المستند هو الشكل الكامل اللي اتلقى في السحابة.
                // The code is taken for the account, and its type is written onto its document in the same
                // transaction; the code written on the document is the full shape found in the cloud.
                tr.update(d.collection(CODES).document(found), "status", AccessCode.STATUS_USED, "usedBy", u.uid, "usedAt", FieldValue.serverTimestamp())
                tr.update(userRef, "verified", true, "codeType", type, "code", found, "codeVerifiedAt", FieldValue.serverTimestamp())
                AccessCode(found, type, university, AccessCode.STATUS_USED, u.uid)
            }
            task.addOnCompleteListener { t ->
                val made = t.result
                done(if (t.isSuccessful && made != null) Result.success(made)
                else Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun resolveStudentCode(code: String, done: (Result<String>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val keys = CodeFormats.codeCandidates(code) ?: return done(Result.failure(IllegalStateException(AccessCode.BAD_CODE)))
            if (keys.isEmpty()) return done(Result.failure(IllegalStateException(AccessCode.NOT_FOUND)))
            // قراءة مستند واحد بمعرّفه، من غير أي سرد: اللي معاه الكود بس هو اللي بيوصل للإيميل.
            // One document read by its id, with no listing: only whoever holds the code reaches the address.
            fun tryAt(i: Int) {
                if (i >= keys.size) return done(Result.failure(IllegalStateException(AccessCode.NOT_FOUND)))
                d.collection(CODES_INDEX).document(keys[i]).get().addOnCompleteListener { t ->
                    if (!t.isSuccessful) {
                        return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    }
                    val snap = t.result
                    val email = snap?.getString("email").orEmpty().trim()
                    if (snap?.exists() == true && email.isNotEmpty()) done(Result.success(email))
                    else tryAt(i + 1)
                }
            }
            tryAt(0)
        } catch (e: Throwable) { done(Result.failure(e)) }
    }
}
