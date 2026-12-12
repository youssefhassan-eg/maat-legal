package com.maat.legal.lessons

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions

/**
 * ملف المستخدم: الاسم والنوع وتاريخ الميلاد، ومكان الدراسة، والإعدادات المحفوظة في فايرستور.
 *
 * The user profile: name, gender and birth date, the study place, and the settings
 * kept in Firestore.
 */
class FirebaseProfileBackend : ProfileBackend {

    override fun setDisplayName(name: String, done: (Result<Unit>) -> Unit) {
        try {
            val u = auth()?.currentUser ?: return done(Result.failure(IllegalStateException("no user")))
            val req =com.google.firebase.auth.UserProfileChangeRequest.Builder().setDisplayName(name).build()
            u.updateProfile(req).addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun saveProfile(gender: String, birthdate: String, blind: String, done:(Result<Unit>) -> Unit) {
        try {
            val u = auth()?.currentUser ?: return done(Result.failure(IllegalStateException("no user")))
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>()
            data["gender"] = gender
            data["birthdate"] = birthdate
            data["blind"] = blind
            data["lastSeen"] = FieldValue.serverTimestamp()
            d.collection("users").document(u.uid).set(data, com.google.firebase.firestore.SetOptions.merge())
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /**
     * مكان الدراسة على مستند الحساب، والسجل بيتكتب معاه في نفس الدفعة.
     * The study place on the account document, with its log line in the same batch.
     *
     * القواعد بترفض تغيير الجامعة أو المحافظة من غير سطر في users/{uid}/studyLog، وترفض السطر لو
     * اللي كان واللي بقى فيه مش مطابقين للمستند قبل الكتابة وبعدها. عشان كده بنقرا المستند الأول:
     * من غير قراية مافيش "كان" نكتبه، والكتابة كلها هتترفض.
     * The rules refuse a university or governorate change without a line in users/{uid}/studyLog, and
     * refuse the line when its "was" and "became" do not match the document before and after the
     * write. That is why the document is read first: with no read there is no "was" to write, and the
     * whole write would be refused.
     */
    override fun saveStudyPlace(governorate: String, university: String, faculty: String, done: (Result<Unit>) -> Unit) {
        try {
            val u = auth()?.currentUser ?: return done(Result.failure(IllegalStateException("no user")))
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val ref = d.collection("users").document(u.uid)
            ref.get().addOnCompleteListener { g ->
                try {
                    if (!g.isSuccessful) return@addOnCompleteListener done(Result.failure(g.exception ?: IllegalStateException("failed")))
                    val before = g.result?.takeIf { it.exists() }
                    val data = HashMap<String, Any>()
                    data["governorate"] = governorate
                    data["university"] = university
                    data["faculty"] = faculty
                    val oldGovernorate = before?.getString("governorate").orEmpty()
                    val oldUniversity = before?.getString("university").orEmpty()
                    val oldFaculty = before?.getString("faculty").orEmpty()
                    // أول مرة، أو نفس المكان: مفيش تغيير يتسجل، فالكتابة بتمشي لوحدها.
                    // First time, or the same place: nothing changed, so the write goes on its own.
                    val moved = before != null
                        && (oldGovernorate != governorate || oldUniversity != university || oldFaculty != faculty)
                    if (!moved) {
                        ref.set(data, SetOptions.merge())
                            .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
                        return@addOnCompleteListener
                    }
                    // سطر السجل + مؤشر عليه في المستند، في نفس الدفعة: المستند بيقول فين السطر، والقواعد
                    // بتتأكد إن السطر موجود بالفعل وبيطابق الكتابة.
                    // The log line plus a pointer to it on the document, in one batch: the document
                    // says where the line is, and the rules check that the line is really there and
                    // matches the write.
                    val log = ref.collection("studyLog").document()
                    data["lastStudyChange"] = log.id
                    val batch = d.batch()
                    batch.set(ref, data, SetOptions.merge())
                    batch.set(
                        log,
                        mapOf(
                            "uid" to u.uid,
                            "governorateFrom" to oldGovernorate,
                            "governorateTo" to governorate,
                            "universityFrom" to oldUniversity,
                            "universityTo" to university,
                            "facultyFrom" to oldFaculty,
                            "facultyTo" to faculty,
                            "at" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.commit()
                        .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
                } catch (e: Throwable) { done(Result.failure(e)) }
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun registerUser(user: SignedInUser, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val ref = d.collection("users").document(user.uid)
            ref.get().addOnCompleteListener { g ->
                try {
                    val data = HashMap<String, Any>()
                    data["email"] = user.email
                    data["name"] = user.name
                    data["lastSeen"] = FieldValue.serverTimestamp()
                    if (user.gender.isNotEmpty()) data["gender"] = user.gender
                    if (user.birthdate.isNotEmpty()) data["birthdate"] = user.birthdate
                    if (user.blind.isNotEmpty()) data["blind"] = user.blind
                    if (!g.isSuccessful || g.result?.exists() != true) {
                        data["uid"] = user.uid
                        data["createdAt"] = FieldValue.serverTimestamp()
                    }
                    ref.set(data, SetOptions.merge()).addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
                } catch (e: Throwable) { done(Result.failure(e)) }
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun fetchAccount(user: SignedInUser, done: (Result<AccountState>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("users").document(user.uid).get().addOnCompleteListener { u ->
                if (!u.isSuccessful) return@addOnCompleteListener done(Result.failure(u.exception ?: IllegalStateException("failed")))
                val suspended = u.result?.getBoolean("suspended") == true
                // النوع بيتقرا من نفس مستند الحساب، وفاضي لو المستند قديم.
                // The gender is read from the same account document, empty when the document is old.
                val gender = u.result?.getString("gender").orEmpty()
                // الاسم والبريد وتاريخ الميلاد وكفيف/مبصر من نفس المستند، وفاضيين لو المستند قديم.
                // The name, address, birthdate and blind/sighted come from the same document, empty
                // when the document is old.
                val name = u.result?.getString("name").orEmpty()
                val email = u.result?.getString("email").orEmpty()
                val birthdate = u.result?.getString("birthdate").orEmpty()
                val blind = u.result?.getString("blind").orEmpty()
                val governorate = u.result?.getString("governorate").orEmpty()
                val university = u.result?.getString("university").orEmpty()
                // التوثيق بالكود: المستند اللي مالوش حقل بيتقري موثّق، عشان الحسابات القديمة ماتتقفلش.
                // Code verification: a document without the field reads as verified, so older accounts
                // are never locked out.
                val verified = u.result?.getBoolean("verified") ?: true
                val codeType = u.result?.getString("codeType").orEmpty()
                val code = u.result?.getString("code").orEmpty()
                val faculty = u.result?.getString("faculty").orEmpty()

d.collection("teachers").document(user.email.lowercase()).get().addOnCompleteListener { t ->
                    val approved = t.isSuccessful && t.result?.exists() == true

d.collection("teacherRequests").document(user.uid).get().addOnCompleteListener { r ->
                        val status = if (r.isSuccessful && r.result?.exists() == true) r.result?.getString("status") else null
                        // مستند الصلاحية: بيتقرا بصمت، ولو مش موجود الدور مش أدمن.
                        // The permission document: read quietly; when it is absent the role is not admin.
                        d.collection("roles").document(user.uid).get().addOnCompleteListener { ro ->
                            val isAdmin = ro.isSuccessful && adminRoleOf(ro.result?.data)
                            done(Result.success(AccountState(suspended, approved, status, isAdmin, gender, name, email, birthdate, blind, governorate, university, verified, codeType, code, faculty)))
                        }
                    }
                }
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun getUserSettings(user: SignedInUser, done: (Result<Map<String, Any>?>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))

d.collection("users").document(user.uid).collection("settings").document(SETTINGS_DOC).get()
                .addOnCompleteListener { r ->
                    if (!r.isSuccessful) return@addOnCompleteListener done(Result.failure(r.exception ?: IllegalStateException("failed")))
                    val doc = r.result
                    if (doc == null || !doc.exists()) return@addOnCompleteListener done(Result.success(null))
                    done(Result.success(doc.data))
                }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun saveUserSettings(user: SignedInUser, values: Map<String, Any>, done:(Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>(values)
            data["updatedAt"] = FieldValue.serverTimestamp()

d.collection("users").document(user.uid).collection("settings").document(SETTINGS_DOC)
                .set(data, SetOptions.merge())
                .addOnCompleteListener { r -> done(if (r.isSuccessful) Result.success(Unit) else Result.failure(r.exception ?: IllegalStateException("failed"))) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }
}
