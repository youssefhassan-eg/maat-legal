package com.maat.legal.lessons

import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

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
    override suspend fun adminListTeacherEmails(): Result<Set<String>> = resultOf {
        val d = db() ?: return@resultOf noDatabase()
        d.collection("teachers").get().awaitResult().map { snap -> snap.documents.map { it.id.lowercase() }.toSet() }
    }

    /** مجموعة teachers معرّف مستندها هو الإيميل، فالنتيجة بترجع Set من الإيميلات. */
    override fun watchAdminTeacherEmails(): Flow<Result<Set<String>>> = callbackFlow {
        val d = db()
        if (d == null) {
            trySend(noDatabase())
            close()
            return@callbackFlow
        }
        val reg = d.collection("teachers").addSnapshotListener { snap, err ->
            if (err != null) { trySend(Result.failure(err)); return@addSnapshotListener }
            trySend(Result.success(snap?.documents?.map { it.id.lowercase() }?.toSet().orEmpty()))
        }
        awaitClose { reg.remove() }
    }

    override suspend fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String): Result<List<AccessCode>> = resultOf {
        val d = db() ?: return@resultOf noDatabase()
        val wanted = targets.filter { it.email.isNotBlank() }.take(100)
        if (wanted.isEmpty()) return@resultOf Result.failure(IllegalStateException("no students"))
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
        // الدفعة بتتكتب مرة واحدة، والأكواد بترجع للشاشة بعد ما الكتابة تنجح.
        // The batch is written once, and the codes come back to the screen after the write succeeds.
        b.commit().awaitDone().map { made }
    }

    override suspend fun adminFindByCode(code: String): Result<UserRow> = resultOf {
        val d = db() ?: return@resultOf noDatabase()
        val keys = CodeFormats.codeCandidates(code)
            ?: return@resultOf Result.failure(IllegalStateException(AccessCode.BAD_CODE))
        if (keys.isEmpty()) return@resultOf Result.failure(IllegalStateException(AccessCode.NOT_FOUND))
        // الفهرس بيدي الإيميل، وبعده الطالب من users. الشكلين (بالشُرَط ومن غيرها) بيتجربوا، وقراءة
        // فاشلة لشكل واحد مابتوقفش البحث في اللي بعده.
        // The index gives the address, then the student comes from users. Both forms are tried, and a
        // failed read of one form does not stop the search in the next one.
        var address = ""
        for (key in keys) {
            val found = d.collection(CODES_INDEX).document(key).get().awaitResult().getOrNull()
            val email = found?.getString("email").orEmpty().trim()
            if (found?.exists() == true && email.isNotEmpty()) {
                address = email
                break
            }
        }
        if (address.isEmpty()) return@resultOf Result.failure(IllegalStateException(AccessCode.NOT_FOUND))
        val row = d.collection("users").whereEqualTo("email", address).limit(1).get().awaitResult()
        val error = row.exceptionOrNull()
        if (error != null) return@resultOf Result.failure(error)
        val doc = row.getOrNull()?.documents?.firstOrNull()
            ?: return@resultOf Result.failure(IllegalStateException(AccessCode.NOT_FOUND))
        Result.success(userRowOf(doc))
    }

    override fun watchAdminCodes(): Flow<Result<List<AccessCode>>> = callbackFlow {
        val d = db()
        if (d == null) {
            trySend(noDatabase())
            close()
            return@callbackFlow
        }
        val reg = d.collection(CODES).addSnapshotListener { snap, err ->
            if (err != null) { trySend(Result.failure(err)); return@addSnapshotListener }
            val list = snap?.documents?.map { doc ->
                AccessCode(
                    doc.getString("code").orEmpty().ifBlank { doc.id },
                    doc.getString("type").orEmpty(),
                    doc.getString("university").orEmpty(),
                    doc.getString("status").orEmpty(),
                    doc.getString("usedBy").orEmpty()
                )
            }.orEmpty()
            trySend(Result.success(list.filter { it.status == AccessCode.STATUS_UNUSED }))
        }
        awaitClose { reg.remove() }
    }

    // ---------------------------------------------------------------------------------------------
    // الشكل القديم اللي الشاشات لسه بتنادي بيه: جسر بس، والمنطق كله فوق في الشكل الجديد.
    // The old shape the screens still call: a bridge only, with all the logic above in the new shape.
    // ---------------------------------------------------------------------------------------------

    override fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String, done: (Result<List<AccessCode>>) -> Unit) =
        BackendBridge.call(done) { adminGenerateCodesFor(targets, adminEmail) }

    override fun adminFindByCode(code: String, done: (Result<UserRow>) -> Unit) =
        BackendBridge.call(done) { adminFindByCode(code) }

    override fun watchAdminCodes(onData: (Result<List<AccessCode>>) -> Unit): () -> Unit =
        BackendBridge.watch(onData, watchAdminCodes())

    override fun adminListTeacherEmails(done: (Result<Set<String>>) -> Unit) =
        BackendBridge.call(done) { adminListTeacherEmails() }

    override fun watchAdminTeacherEmails(onData: (Result<Set<String>>) -> Unit): () -> Unit =
        BackendBridge.watch(onData, watchAdminTeacherEmails())
}
