package com.maat.legal.lessons

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions

/**
 * لوحة الأدمن — المستخدمون: القائمة والمتابعة، وقبول طلب معلم، والإيقاف والحذف، وتوثيق الطلبة.
 *
 * The admin dashboard, users: the list and its watch, answering a teacher request,
 * suspending and deleting, and verifying students.
 */
class FirebaseAdminUsersBackend : AdminUsersBackend {

    /**
     * مستمعات لوحة الأدمن: addSnapshotListener على الأربع مجموعات، وكل تغيير بيوصل لوحده.
     * Admin dashboard listeners: addSnapshotListener on the four collections, and every change
     * arrives on its own.
     */
    override fun watchAdminUsers(onData: (Result<List<UserRow>>) -> Unit): () -> Unit = watch(
        "users", null, onData
    ) { doc -> userRowOf(doc) }

    override fun adminListUsers(done: (Result<List<UserRow>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("users").get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { doc ->
                    UserRow(doc.id, doc.getString("email").orEmpty(), doc.getString("name").orEmpty(),
                        doc.getBoolean("suspended") == true, doc.getTimestamp("lastSeen")?.toDate()?.time,
                        doc.getString("governorate").orEmpty(), doc.getString("university").orEmpty(),
                        doc.getString("faculty").orEmpty(),
                        doc.getBoolean("verified") ?: true, doc.getString("codeType").orEmpty(),
                        doc.getString("code").orEmpty())
                }.orEmpty()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminBackfillVerified(done: (Result<Int>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("users").get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                // اللي مالوش حقل verified هو حساب قديم، فبيتعلم موثّق مرة واحدة.
                // Whoever has no verified field is an old account, so it is marked verified once.
                val old = t.result?.documents.orEmpty().filter { !it.contains("verified") }
                if (old.isEmpty()) return@addOnCompleteListener done(Result.success(0))
                val b = d.batch()
                old.forEach { b.update(it.reference, "verified", true) }
                b.commit().addOnCompleteListener { c ->
                    done(if (c.isSuccessful) Result.success(old.size)
                    else Result.failure(c.exception ?: IllegalStateException("failed")))
                }
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminVerifyStudents(uids: List<String>, done: (Result<Int>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val wanted = uids.filter { it.isNotBlank() }.distinct().take(100)
            if (wanted.isEmpty()) return done(Result.success(0))
            // التوثيق على المستندات المختارة بس: الدفعة بتكتب verified لوحده، وده المسموح للأدمن في القواعد.
            // Verification lands on the chosen documents alone: the batch writes verified by itself,
            // which is what the rules allow the admin to write.
            val b = d.batch()
            wanted.forEach { uid -> b.update(d.collection("users").document(uid), "verified", true) }
            b.commit().addOnCompleteListener { t ->
                done(if (t.isSuccessful) Result.success(wanted.size)
                else Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminSetStudentUniversity(uid: String, university: String, done: (Result<Unit>) -> Unit) {
        try {
            if (uid.isBlank()) return done(Result.failure(IllegalStateException("no user")))
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            // الجامعة بس اللي بتتكتب: المحافظة والكلية زي ما هما.
            // The university alone is written: the governorate and the faculty stay as they are.
            d.collection("users").document(uid).update("university", university)
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminTeacherLessons(email: String, done: (Result<List<String>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("teachers").document(email.lowercase()).get()
                .addOnCompleteListener { t ->
                    // الفشل بيرجع بسبب واضح من نوع النتيجة نفسها، مش من fail() اللي نوعها Unit.
                    // A failure comes back with its own reason and the result's own type, not from
                    // fail(), whose type is Unit.
                    if (!t.isSuccessful) {
                        done(Result.failure(t.exception ?: IllegalStateException("teachers_read_failed")))
                        return@addOnCompleteListener
                    }
                    val raw = try { t.result?.get("lessons") } catch (e: Throwable) { null }
                    val list: List<String> = when (raw) {
                        // مستند معلم قديم مالوش الحقل خالص: معلم من غير دروس، مش خطأ.
                        // An old teacher document with no field at all: a teacher with no lessons,
                        // not an error.
                        null -> emptyList()
                        is List<*> -> raw.mapNotNull { it as? String }
                        // حقل موجود بنوع مش متوقع: سبب واضح بدل ما يتعامل كإنه فاضي.
                        // A field with an unexpected type: a clear reason instead of treating it as empty.
                        else -> {
                            done(Result.failure(IllegalStateException("teachers_lessons_not_a_list")))
                            return@addOnCompleteListener
                        }
                    }
                    done(Result.success(TeacherLessons.normalize(list)))
                }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminSetTeacherLessons(email: String, lessons: List<String>, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("teachers").document(email.lowercase())
                .set(mapOf("lessons" to TeacherLessons.normalize(lessons)), SetOptions.merge())
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminDecide(
        req: TeacherRequest,
        approve: Boolean,
        adminEmail: String,
        lessons: List<String>,
        done: (Result<Unit>) -> Unit
    ) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val b = d.batch()
            val reqRef = d.collection("teacherRequests").document(req.uid)
            if (approve) {
                val data = HashMap<String, Any>()
                data["email"] = req.email.lowercase(); data["approvedBy"] = adminEmail; data["approvedAt"] = FieldValue.serverTimestamp()
                // دروس المعلم بتتكتب مع الاعتماد، وهي اللي بتحدد تسليمات إيه اللي بيشوفها.
                // The teacher's lessons are written with the approval, and they decide which
                // submissions the teacher sees.
                data["lessons"] = TeacherLessons.normalize(lessons)
                b.set(d.collection("teachers").document(req.email.lowercase()), data)
                b.update(reqRef, "status", "approved")
            } else b.update(reqRef, "status", "rejected")
            b.commit().addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminSetSuspended(uid: String, suspended: Boolean, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("users").document(uid).update("suspended", suspended).addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminDeleteStudent(uid: String, email: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(SubmissionPayload.COLLECTION).whereEqualTo("userId", uid).get().addOnCompleteListener { q ->
                if (!q.isSuccessful) return@addOnCompleteListener done(Result.failure(q.exception ?: IllegalStateException("failed")))
                val b = d.batch()
                q.result?.documents?.forEach { b.delete(it.reference) }
                b.delete(d.collection("teacherRequests").document(uid))
                if (email.isNotBlank()) b.delete(d.collection("teachers").document(email.lowercase()))
                b.delete(d.collection("users").document(uid))
                b.commit().addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }
}
