package com.maat.legal.lessons

import com.google.firebase.firestore.FieldValue

/**
 * لوحة الأدمن — الأكواد: التوليد للطلبة والمعلمين، والبحث بالكود، ومتابعة الأكواد.
 *
 * The admin dashboard, codes: generating codes for students and teachers, looking one
 * up, and watching them.
 */
class FirebaseAdminCodesBackend : AdminCodesBackend {

    /**
     * الأدمن بس: إيميلات المعلمين المعتمدين من مجموعة teachers (معرّف المستند = الإيميل بحروف صغيرة).
     * Admin only: the approved teacher emails from the teachers collection (document id =lower-case email).
     */
    override fun adminListTeacherEmails(done: (Result<Set<String>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("teachers").get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { it.id.lowercase() }?.toSet().orEmpty()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** مجموعة teachers معرّف مستندها هو الإيميل، فالنتيجة بترجع Set من الإيميلات. */
    override fun watchAdminTeacherEmails(onData: (Result<Set<String>>) -> Unit): () -> Unit {
        try {
            val d = db() ?: run { onData(Result.failure(IllegalStateException("no db"))); return { } }
            val reg = d.collection("teachers").addSnapshotListener { snap, err ->
                if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
                onData(Result.success(snap?.documents?.map { it.id.lowercase() }?.toSet().orEmpty()))
            }
            return { try { reg.remove() } catch (e: Throwable) { } }
        } catch (e: Throwable) { onData(Result.failure(e)); return { } }
    }

    override fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String, done: (Result<List<AccessCode>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val wanted = targets.filter { it.email.isNotBlank() }.take(100)
            if (wanted.isEmpty()) return done(Result.failure(IllegalStateException("no students")))
            val made = ArrayList<AccessCode>()
            val b = d.batch()
            wanted.forEach { t ->
                // كود المدرّس بيتولّد ببادئته هو، ومش بيدخل في بادئات الجامعات.
                // A teacher's code is generated with its own prefix, never with a university's.
                val code = when (t.type) {
                    AccessCode.TYPE_TEACHER -> CodeFormats.newTeacherCode()
                    AccessCode.TYPE_GRADUATE -> CodeFormats.newGraduateCode(t.university)
                    else -> CodeFormats.newCode(t.university)
                }
                val data = HashMap<String, Any>()
                data["code"] = code
                data["type"] = t.type
                data["status"] = AccessCode.STATUS_UNUSED
                // كود الخريج مش مربوط بجامعة، فمفيش حقل جامعة أصلًا.
                // A graduate's code is not tied to a university, so there is no university field at all.
                if (t.type == AccessCode.TYPE_STUDENT) data["university"] = t.university
                data["email"] = t.email
                data["createdBy"] = adminEmail
                data["createdAt"] = FieldValue.serverTimestamp()
                // الكود بيتحجز لصاحبه من أول لحظة، فحساب تاني مايصرفهوش.
                // The code is reserved for its owner from the start, so no other account can take it.
                data["assignedTo"] = t.uid
                b.set(d.collection(CODES).document(code), data)
                // الفهرس: الإيميل بس، ومعرّفه من غير شُرَط عشان اللي بيكتب الكود بالإيد يوصل له.
                // The index: the address alone, with a dash-free id so a code typed by hand finds it.
                b.set(d.collection(CODES_INDEX).document(code.replace("-", "")), mapOf("email" to t.email))
                // التوثيق بيحصل وقت الإصدار: الكود ونوعه وموثّق بيتكتبوا على ملف الطالب في نفس الدفعة.
                // Verification happens at issue: the code, its type and verified are written onto the
                // student's file in the same batch.
                b.update(
                    d.collection("users").document(t.uid),
                    "code", code, "codeType", t.type, "verified", true,
                    "codeVerifiedAt", FieldValue.serverTimestamp()
                )
                made += AccessCode(
                    code, t.type, if (t.type == AccessCode.TYPE_STUDENT) t.university else "",
                    AccessCode.STATUS_UNUSED, "", t.email
                )
            }
            b.commit().addOnCompleteListener { t ->
                done(if (t.isSuccessful) Result.success(made)
                else Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminFindByCode(code: String, done: (Result<UserRow>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val keys = CodeFormats.codeCandidates(code) ?: return done(Result.failure(IllegalStateException(AccessCode.BAD_CODE)))
            if (keys.isEmpty()) return done(Result.failure(IllegalStateException(AccessCode.NOT_FOUND)))
            // الفهرس بيدي الإيميل، وبعده الطالب من users. الشكلين (بالشُرَط ومن غيرها) بيتجربوا.
            // The index gives the address, then the student comes from users. Both forms are tried.
            fun emailAt(i: Int, then: (String?) -> Unit) {
                if (i >= keys.size) return then(null)
                d.collection(CODES_INDEX).document(keys[i]).get().addOnCompleteListener { t ->
                    val found = t.result
                    val email = found?.getString("email").orEmpty().trim()
                    if (t.isSuccessful && found?.exists() == true && email.isNotEmpty()) then(email)
                    else emailAt(i + 1, then)
                }
            }
            emailAt(0) { email ->
                if (email == null) return@emailAt done(Result.failure(IllegalStateException(AccessCode.NOT_FOUND)))
                d.collection("users").whereEqualTo("email", email).limit(1).get().addOnCompleteListener { t ->
                    if (!t.isSuccessful) {
                        return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    }
                    val doc = t.result?.documents?.firstOrNull()
                    if (doc == null) done(Result.failure(IllegalStateException(AccessCode.NOT_FOUND)))
                    else done(Result.success(userRowOf(doc)))
                }
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun watchAdminCodes(onData: (Result<List<AccessCode>>) -> Unit): () -> Unit {
        try {
            val d = db() ?: run { onData(Result.failure(IllegalStateException("no db"))); return { } }
            val reg = d.collection(CODES).addSnapshotListener { snap, err ->
                if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
                val list = snap?.documents?.map { doc ->
                    AccessCode(
                        doc.getString("code").orEmpty().ifBlank { doc.id },
                        doc.getString("type").orEmpty(),
                        doc.getString("university").orEmpty(),
                        doc.getString("status").orEmpty(),
                        doc.getString("usedBy").orEmpty()
                    )
                }.orEmpty()
                onData(Result.success(list.filter { it.status == AccessCode.STATUS_UNUSED }))
            }
            return { try { reg.remove() } catch (e: Throwable) { } }
        } catch (e: Throwable) { onData(Result.failure(e)); return { } }
    }
}
