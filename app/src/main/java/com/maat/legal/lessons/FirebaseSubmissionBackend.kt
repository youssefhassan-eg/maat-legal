package com.maat.legal.lessons

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions

/** Firebase Auth (email and password) and Firestore. Every call is guarded: a failure becomes a Result, never a crash. */
class FirebaseSubmissionBackend : SubmissionBackend {

    private companion object {
        /** مستند واحد لإعدادات المستخدم تحت users/{uid}/settings. */
        const val SETTINGS_DOC = "main"
        /** مجموعة الرسائل: كل رسالة فيها طرفيها، فالطالب والمعلم بيشوفوا نفس المحادثة. */
        const val MESSAGES = "messages"
        /** مجموعة الأكواد: مستند لكل كود، ومعرّفه هو الكود نفسه. */
        const val CODES = "codes"
        /** فهرس الأكواد: مستند لكل كود فيه الإيميل بس، ومقروء قبل الدخول. */
        const val CODES_INDEX = "codeIndex"
    }

    private fun auth(): FirebaseAuth? = try { FirebaseAuth.getInstance() } catch (e:Throwable) { null }
    private fun db(): FirebaseFirestore? = try { FirebaseFirestore.getInstance() } catch (e:Throwable) { null }

    /**
     * سبب فشل قراءة الـchunks، أو null لو القراءة نجحت. القراءة اللي فشلت مش معناها إن مفيش chunks،
     * فحذف المحاضرة بعدها بيسيب الـchunks معلقة ويقول للمستخدم إن المسح نجح.
     *
     * Why a chunk read failed, or null when it succeeded. A failed read does not mean there are no
     * chunks, so deleting the lecture after it leaves the chunks behind and still reports success.
     */
    internal fun chunkReadFailure(t: Task<*>): Throwable? =
        if (t.isSuccessful) null else (t.exception ?: IllegalStateException("failed"))

    override fun currentUser(): SignedInUser? = try {
        val u = auth()?.currentUser
        if (u == null) null else SignedInUser(u.uid, u.email.orEmpty(), u.displayName.orEmpty())
    } catch (e: Throwable) { null }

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

    private fun logFailure(area: String, e: Throwable) {
        try {
            com.maat.legal.util.ErrorLog.record(com.google.firebase.FirebaseApp.getInstance().applicationContext, area, e)
        } catch (inner: IllegalStateException) {
            // FirebaseApp is not initialised, so there is nowhere to write the line.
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

    override fun signOut() { try { auth()?.signOut() } catch (e: Throwable) { } }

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

    override fun upsert(user: SignedInUser, lessonId: String, fields: Map<String, Any>, done:(Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val col = d.collection(SubmissionPayload.COLLECTION)
            // الكتابة بتروح أحدث محاولة، إلا لو المعلم صححها: ساعتها المحاولة دي مابتتلمسش، والكتابة
            // بتفتح محاولة جديدة بنصها، والنص القديم وتصحيحه بيفضلوا زي ما هما.
            //
            // A write lands on the newest attempt, unless the teacher graded it: then that attempt is
            // left alone and the write opens a new one with its own text, so the old text and its
            // grade stay exactly as they were.
            col.whereEqualTo("userId", user.uid).whereEqualTo("lessonId", lessonId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .get()
                .addOnCompleteListener { q ->
                    if (!q.isSuccessful) {
                        // الاستعلام نفسه فشل (فهرس مركّب مش موجود مثلًا): بنرجع للمستند الأساسي زي الأول
                        // بالحرف، فالكتابة مابتقفش بسبب الفهرس.
                        // The query itself failed (a missing composite index, say): fall back to the
                        // base document exactly as before, so a missing index never stops a write.
                        val base = col.document(SubmissionPayload.docId(user.uid, lessonId))
                        base.get().addOnCompleteListener { g ->
                            writeAttempt(base, fields, !(g.isSuccessful && g.result?.exists() == true), done)
                        }
                        return@addOnCompleteListener
                    }
                    val docs = q.result?.documents.orEmpty()
                    val newest = SubmissionPayload.newestAttempt(user.uid, lessonId, docs.map { it.id })
                    val newestDoc = docs.firstOrNull {
                        SubmissionPayload.attemptOf(user.uid, lessonId, it.id) == newest
                    }
                    val attempt = SubmissionPayload.targetAttempt(newest, newestDoc?.contains("gradedAt") == true)
                    val ref = col.document(SubmissionPayload.docId(user.uid, lessonId, attempt))
                    writeAttempt(ref, fields, newestDoc == null || attempt > newest, done)
                }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** الكتابة نفسها: merge عشان حقول التصحيح مابتتمسحش، وcreatedAt بيتكتب للمستند الجديد بس. */
    /** The write itself: a merge so the graded fields are never wiped, and createdAt only on a new document. */
    private fun writeAttempt(ref: DocumentReference, fields: Map<String, Any>, isNew: Boolean, done: (Result<Unit>) -> Unit) {
        try {
            val data = HashMap<String, Any>(fields)
            if (isNew) data["createdAt"] = FieldValue.serverTimestamp()
            ref.set(data, SetOptions.merge()).addOnCompleteListener { t ->
                if (t.isSuccessful) done(Result.success(Unit)) else done(Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun fetch(user: SignedInUser, lessonId: String, done: (Result<RemoteSubmission?>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val col = d.collection(SubmissionPayload.COLLECTION)
            col.whereEqualTo("userId", user.uid).whereEqualTo("lessonId", lessonId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .get()
                .addOnCompleteListener { q ->
                    try {
                        if (!q.isSuccessful) {
                            return@addOnCompleteListener readOne(
                                col.document(SubmissionPayload.docId(user.uid, lessonId)), done
                            )
                        }
                        val docs = q.result?.documents.orEmpty()
                        if (docs.isEmpty()) return@addOnCompleteListener done(Result.success(null))
                        val newest = SubmissionPayload.newestAttempt(user.uid, lessonId, docs.map { it.id })
                        val newestDoc = docs.firstOrNull {
                            SubmissionPayload.attemptOf(user.uid, lessonId, it.id) == newest
                        }
                        // التعليق بيجي من آخر محاولة متصححة، حتى لو الطالب سلّم محاولة بعدها.
                        // The note comes from the newest graded attempt, even when the student has
                        // sent another one after it.
                        val graded = docs.filter { it.contains("gradedAt") }
                            .maxByOrNull { SubmissionPayload.attemptOf(user.uid, lessonId, it.id) }
                        done(
                            Result.success(
                                RemoteSubmission(
                                    newestDoc?.getString("essay"),
                                    (graded ?: newestDoc)?.getString("feedback")?.takeIf { it.isNotBlank() }
                                )
                            )
                        )
                    } catch (e: Throwable) { done(Result.failure(e)) }
                }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** قراءة مستند واحد: الطريق اللي بيمشي لما استعلام المحاولات نفسه يفشل. */
    /** A single document read: the way taken when the attempts query itself fails. */
    private fun readOne(ref: DocumentReference, done: (Result<RemoteSubmission?>) -> Unit) {
        try {
            ref.get().addOnCompleteListener { t ->
                try {
                    if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    val doc = t.result
                    if (doc == null || !doc.exists()) done(Result.success(null))
                    else done(Result.success(RemoteSubmission(doc.getString("essay"), doc.getString("feedback")?.takeIf { it.isNotBlank() })))
                } catch (e: Throwable) { done(Result.failure(e)) }
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** بيقرا تسليم من مستند. / Reads one submission from a document. */
    private fun readSubmission(doc: com.google.firebase.firestore.DocumentSnapshot) =SubmissionRow(
        docId = doc.id,
        userId = doc.getString("userId").orEmpty(),
        lessonId = doc.getString("lessonId").orEmpty(),
        email = doc.getString("email").orEmpty(),
        essay = doc.getString("essay"),
        note = doc.getString("feedback"),
        answers = (doc.get("answers") as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.map {
            SubmittedAnswer(it["questionId"]?.toString().orEmpty(), it["question"]?.toString().orEmpty(), it["chosen"]?.toString().orEmpty())
        },
        essayScore = doc.getLong("essayScore")?.toInt(),
        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time,
        gradedAtMillis = doc.getTimestamp("gradedAt")?.toDate()?.time
    )

    override fun listMySubmissions(user: SignedInUser, done: (Result<List<SubmissionRow>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(SubmissionPayload.COLLECTION).whereEqualTo("userId", user.uid).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) {
                    done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    return@addOnCompleteListener
                }
                done(Result.success(t.result?.documents?.map { doc -> readSubmission(doc) }.orEmpty()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(SubmissionPayload.COLLECTION).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) {
                    done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    return@addOnCompleteListener
                }
                done(Result.success(t.result?.documents?.map { doc -> readSubmission(doc) }.orEmpty()))
            }
        } catch (e: Throwable) {
            done(Result.failure(e))
        }
    }

    override fun saveGrade(row: SubmissionRow, note: String, essayScore: Int?, teacherEmail:String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>()
            data["feedback"] = note
            data["gradedBy"] = teacherEmail
            data["gradedAt"] = FieldValue.serverTimestamp()
            if (essayScore != null) data["essayScore"] = essayScore
            d.collection(SubmissionPayload.COLLECTION).document(row.docId)
                .update(data as Map<String, Any>)
                .addOnCompleteListener { t ->
                    if (t.isSuccessful) done(Result.success(Unit))
                    else done(Result.failure(t.exception ?: IllegalStateException("failed")))
                }
        } catch (e: Throwable) {
            done(Result.failure(e))
        }
    }

    private fun fail(t: com.google.android.gms.tasks.Task<*>) = Result.failure<Unit> (t.exception ?: IllegalStateException("failed"))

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

    override fun requestTeacher(user: SignedInUser, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>()
            data["uid"] = user.uid; data["email"] = user.email; data["name"] = user.name
            data["status"] = "pending"; data["createdAt"] = FieldValue.serverTimestamp()
            d.collection("teacherRequests").document(user.uid).set(data).addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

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

    /**
     * مستمعات لوحة الأدمن: addSnapshotListener على الأربع مجموعات، وكل تغيير بيوصل لوحده.
     * Admin dashboard listeners: addSnapshotListener on the four collections, and every change
     * arrives on its own.
     */
    override fun watchAdminUsers(onData: (Result<List<UserRow>>) -> Unit): () -> Unit = watch(
        "users", null, onData
    ) { doc -> userRowOf(doc) }

    /** مستند الطالب زي ما الشاشة والأدمن بيقراه. / A student's document as the screen and the admin read it. */
    internal fun userRowOf(doc: com.google.firebase.firestore.DocumentSnapshot): UserRow =
        UserRow(doc.id, doc.getString("email").orEmpty(), doc.getString("name").orEmpty(),
            doc.getBoolean("suspended") == true, doc.getTimestamp("lastSeen")?.toDate()?.time,
            doc.getString("governorate").orEmpty(), doc.getString("university").orEmpty(),
            doc.getString("faculty").orEmpty(),
            doc.getBoolean("verified") ?: true, doc.getString("codeType").orEmpty(),
            doc.getString("code").orEmpty())

    override fun watchAdminRequests(onData: (Result<List<TeacherRequest>>) -> Unit): () -> Unit = watch(
        "teacherRequests", "pending", onData
    ) { doc ->
        TeacherRequest(doc.id, doc.getString("email").orEmpty(), doc.getString("name").orEmpty())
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

    override fun watchAdminSubmissions(onData: (Result<List<SubmissionRow>>) -> Unit): () -> Unit = watch(
        "submissions", null, onData
    ) { doc ->
        SubmissionRow(
            doc.id, doc.getString("userId").orEmpty(), doc.getString("lessonId").orEmpty(),
            doc.getString("email").orEmpty(), doc.getString("essay"), doc.getString("feedback"),
            (doc.get("answers") as? List<*>)?.mapNotNull { it as? Map<*, *> }?.map {
                SubmittedAnswer(it["questionId"]?.toString().orEmpty(), it["question"]?.toString().orEmpty(), it["chosen"]?.toString().orEmpty())
            }.orEmpty(),
            (doc.get("essayScore") as? Number)?.toInt()
        )
    }
    /**
     * مستمع واحد على مجموعة، وبيرجّع دالة تفصله. [statusFilter] بيقصر المستمع على حالة واحدة.
     * One listener on a collection, returning its detach function. [statusFilter] narrows it to one status.
     */
    private fun <T> watch(collection: String, statusFilter: String?, onData: (Result<List<T>>) -> Unit,
                          map: (com.google.firebase.firestore.DocumentSnapshot) -> T): () -> Unit {
        try {
            val d = db() ?: run { onData(Result.failure(IllegalStateException("no db"))); return { } }
            val ref = if (statusFilter == null) d.collection(collection)
                      else d.collection(collection).whereEqualTo("status", statusFilter)
            val reg = ref.addSnapshotListener { snap, err ->
                if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
                onData(Result.success(snap?.documents?.map { map(it) }.orEmpty()))
            }
            return { try { reg.remove() } catch (e: Throwable) { } }
        } catch (e: Throwable) { onData(Result.failure(e)); return { } }
    }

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

    // ===== نظام الأكواد =====
    // الكود أرقام بس، فمفيش حرف يتلخبط مع رقم ولا رموز تتوه في النطق.
    // The code is digits only, so no letter is confused with a digit and no symbol is lost in speech.

    /**
     * الكود بيتقري بالحروف الكبيرة والمسافات بتتشال، عشان اللي بيتكتب بالإيد أو بيتقال بصوت يعدي.
     * A code is read in capitals with the spaces removed, so one typed by hand or read out loud works.
     */
    internal fun cleanCode(code: String): String {
        val tight = code.trim().uppercase().replace(" ", "")
        // الكلمة اللي في آخر الكود بترجع لشكلها القياسي الصغير، عشان مفتاح المستند يبقى واحد مهما
        // كتبها اللي بيكتب بحروف كبيرة ولا صغيرة.
        // The word at the end of the code goes back to its canonical small form, so the document key is
        // one whatever case the person typing used.
        val suffix = AccessCode.suffixOf(tight)
        return if (suffix.isEmpty()) tight else AccessCode.digitsOf(tight) + suffix
    }

    /**
     * كود الطالب ١٤ رقم بالظبط، أرقام بس: ٣ كود الجامعة، و٤ سنة الإصدار، و٧ عشوائية.
     * مفيش حروف ولا رموز ولا شُرَط ولا أي امتداد بريد.
     * A student code is exactly 14 digits, digits only: three for the university, four for the issue
     * year and seven random ones. No letters, no symbols, no dashes, no mail extension.
     */
    internal fun newCode(
        university: String = "",
        year: Int = currentYear(),
        random: java.util.Random = java.security.SecureRandom()
    ): String = digitsFor(university, year, random) + AccessCode.TYPE_STUDENT

    /**
     * كود الخريج: نفس الأربعتاشر رقم، وبعدهم كلمة graduate. الخريج مش مربوط بجامعة، فأرقامه بتاخد
     * كود «غير ذلك» زي ما كانت.
     */
    internal fun newGraduateCode(
        university: String = "",
        year: Int = currentYear(),
        random: java.util.Random = java.security.SecureRandom()
    ): String = digitsFor(university, year, random) + AccessCode.TYPE_GRADUATE

    /** الأربعتاشر رقم اللي قبل كلمة النوع: ٣ كود الجامعة، و٤ سنة الإصدار، و٧ عشوائية. */
    internal fun digitsFor(university: String, year: Int, random: java.util.Random): String {
        val sb = StringBuilder(14)
        sb.append(com.maat.legal.data.Universities.codeOf(university))
        sb.append(year.toString().padStart(4, '0'))
        repeat(7) { sb.append(random.nextInt(10)) }
        return sb.toString()
    }

    /**
     * كود المدرّس ١٤ رقم بنفس شكل كود الطالب: ٦٠٠، وبعدها سنة الإصدار، وبعدها ٧ أرقام عشوائية.
     * البادئة دي مش بادئة أي جامعة، فالكود مايتلخبطش مع كود طالب، ومش بيدخل في `codeOf` خالص.
     */
    internal fun newTeacherCode(
        year: Int = currentYear(),
        random: java.util.Random = java.security.SecureRandom()
    ): String = teacherDigitsFor(year, random) + AccessCode.TYPE_TEACHER

    /** الأربعتاشر رقم بتاعة المدرّس: ٦٠٠، وسنة الإصدار، و٧ عشوائية. */
    internal fun teacherDigitsFor(year: Int, random: java.util.Random): String {
        val sb = StringBuilder(14)
        sb.append(AccessCode.TEACHER_PREFIX)
        sb.append(year.toString().padStart(4, '0'))
        repeat(7) { sb.append(random.nextInt(10)) }
        return sb.toString()
    }

    /** سنة التوليد اللي بتدخل جوه الكود. / The issue year that goes inside the code. */
    internal fun currentYear(): Int = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)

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
                    AccessCode.TYPE_TEACHER -> newTeacherCode()
                    AccessCode.TYPE_GRADUATE -> newGraduateCode(t.university)
                    else -> newCode(t.university)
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
            val keys = codeCandidates(code) ?: return done(Result.failure(IllegalStateException(AccessCode.BAD_CODE)))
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

    override fun redeemCode(code: String, done: (Result<AccessCode>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val u = auth()?.currentUser ?: return done(Result.failure(IllegalStateException("no user")))
            val clean = cleanCode(code)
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
            val candidates = codeCandidates(clean)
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

    /**
     * أشكال البحث عن الكود بالترتيب: زي ما اتكتب، ومن غير الشُرَط، وبعدهم — لو كان أربعتاشر رقم بس —
     * التلاتة أشكال بالكلمة (student وteacher وgraduate)، وأول واحد بيلاقي مستنده هو اللي بيمشي.
     * فاضية لو الكود فاضي، وnull لو شكله غلط.
     */
    internal fun codeCandidates(code: String): List<String>? {
        val clean = cleanCode(code)
        if (clean.isBlank()) return emptyList()
        val tight = clean.replace("-", "")
        if (!AccessCode.shapeOk(tight)) return null
        val out = LinkedHashSet<String>()
        out.add(clean)
        out.add(tight)
        if (AccessCode.suffixOf(tight).isEmpty()) {
            val digits = AccessCode.digitsOf(tight)
            out.add(digits + AccessCode.TYPE_STUDENT)
            out.add(digits + AccessCode.TYPE_TEACHER)
            out.add(digits + AccessCode.TYPE_GRADUATE)
        }
        return out.toList()
    }

    override fun resolveStudentCode(code: String, done: (Result<String>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val keys = codeCandidates(code) ?: return done(Result.failure(IllegalStateException(AccessCode.BAD_CODE)))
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

    /** مجموعة دليل الطلبة. / The student directory collection. */
    private val directory get() = "directory"

    override fun publishDirectoryCard(user: SignedInUser, faculty: String, university: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            // البطاقة فيها الاسم والكلية والجامعة بس: مفيش بريد ولا تاريخ ميلاد ولا أي حاجة تانية.
            // The card holds name, faculty and university only: no address, no birthdate, nothing else.
            val data = mapOf("uid" to user.uid, "name" to user.name, "faculty" to faculty, "university" to university)
            d.collection(directory).document(user.uid).set(data, SetOptions.merge())
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** مجموعة دليل المعلمين. / The teachers' directory collection. */
    private val teacherDirectory get() = "teacher_directory"

    override fun publishTeacherCard(user: SignedInUser, faculty: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            // الكارت فيه الاسم والكلية بس. رقم المستند هو معرّف الحساب، فمفيش حقل زيادة. والبريد اللي
            // كانت الكروت القديمة شايلاه بيتمسح بالكتابة دي نفسها، عشان مستند قديم مايفضلش شايل بريد
            // صاحبه والناس بتقرا الدليل كله.
            // The card holds the name and the faculty only. The document id is the account id, so
            // there is no extra field. The address older cards carried is deleted by this same write,
            // so an old document never keeps its owner's address while everyone reads the directory.
            val data = mapOf(
                "name" to user.name,
                "faculty" to faculty,
                "email" to FieldValue.delete()
            )
            d.collection(teacherDirectory).document(user.uid).set(data, SetOptions.merge())
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listTeachers(done: (Result<List<TeacherCard>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(teacherDirectory).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { doc ->
                    TeacherCard(
                        uid = doc.id,
                        name = doc.getString("name").orEmpty(),
                        faculty = doc.getString("faculty").orEmpty()
                    )
                }.orEmpty()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun removeDirectoryCard(uid: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(directory).document(uid).delete()
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listDirectory(done: (Result<List<StudentCard>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(directory).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { doc ->
                    StudentCard(
                        uid = doc.getString("uid").orEmpty().ifEmpty { doc.id },
                        name = doc.getString("name").orEmpty(),
                        faculty = doc.getString("faculty").orEmpty(),
                        university = doc.getString("university").orEmpty()
                    )
                }.orEmpty()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun watchMyConnections(uid: String, onData: (Result<List<Connection>>) -> Unit):() -> Unit {
        val d = db()
        if (d == null) { onData(Result.success(emptyList())); return { } }
        val byA = java.util.concurrent.ConcurrentHashMap<String, Connection>()
        val byB = java.util.concurrent.ConcurrentHashMap<String, Connection>()
        fun publish() {
            val all = LinkedHashMap<String, Connection>()
            byA.forEach { (k, v) -> all[k] = v }
            byB.forEach { (k, v) -> all[k] = v }
            onData(Result.success(all.values.sortedByDescending { it.createdAt }))
        }
        val regA = d.collection("connections").whereEqualTo("a", uid).addSnapshotListener { snap, err ->
            if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
            byA.clear(); snap?.documents?.forEach { doc -> readConnection(doc)?.let { byA[it.id] = it } }; publish()
        }
        val regB = d.collection("connections").whereEqualTo("b", uid).addSnapshotListener { snap, err ->
            if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
            byB.clear(); snap?.documents?.forEach { doc -> readConnection(doc)?.let { byB[it.id] = it } }; publish()
        }
        return {
            try { regA.remove() } catch (e: Throwable) { }
            try { regB.remove() } catch (e: Throwable) { }
        }
    }

    private fun readConnection(doc: com.google.firebase.firestore.DocumentSnapshot):Connection? = try {
        Connection(
            id = doc.id,
            a = doc.getString("a").orEmpty(),
            b = doc.getString("b").orEmpty(),
            status = doc.getString("status").orEmpty(),
            requestedBy = doc.getString("requestedBy").orEmpty(),
            createdAt = doc.getLong("createdAt") ?: 0L
        )
    } catch (e: Throwable) { null }

    override fun sendFriendRequest(fromUid: String, toUid: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            // رقم المستند = الطرفين مرتبين، فمستحيل يبقى لنفس الاتنين مستندين.
            // The document id is the two sides sorted, so one pair can never have two documents.
            val id = listOf(fromUid, toUid).sorted().joinToString("_")
            val data = mapOf(
                "a" to minOf(fromUid, toUid),
                "b" to maxOf(fromUid, toUid),
                "status" to Connection.PENDING,
                "requestedBy" to fromUid,
                "createdAt" to System.currentTimeMillis()
            )
            d.collection("connections").document(id).set(data)
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun respondToConnection(id: String, accept: Boolean, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val ref = d.collection("connections").document(id)
            val task = if (accept) ref.set(mapOf("status" to Connection.FRIENDS), SetOptions.merge()) else ref.delete()
            task.addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun setFollowing(followerUid: String, followeeUid: String, following: Boolean, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val ref = d.collection("follows").document(followerUid + "_" + followeeUid)
            val task = if (following) ref.set(mapOf("follower" to followerUid, "followee" to followeeUid, "createdAt" to System.currentTimeMillis()))
                       else ref.delete()
            task.addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun watchFollowing(uid: String, onData: (Result<Set<String>>) -> Unit): () -> Unit {
        val d = db()
        if (d == null) { onData(Result.success(emptySet())); return { } }
        val reg = d.collection("follows").whereEqualTo("follower", uid).addSnapshotListener { snap, err ->
            if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
            onData(Result.success(snap?.documents?.mapNotNull { it.getString("followee") }?.toSet().orEmpty()))
        }
        return { try { reg.remove() } catch (e: Throwable) { } }
    }

    /** بيقرا رسالة من مستند. / Reads one message from a document. */
    private fun readMessage(doc: com.google.firebase.firestore.DocumentSnapshot):TeacherMessage? = try {
        TeacherMessage(
            id = doc.id,
            threadId = doc.getString("threadId").orEmpty().ifEmpty { doc.id },
            fromUid = doc.getString("fromUid").orEmpty(),
            fromEmail = doc.getString("fromEmail").orEmpty(),
            fromName = doc.getString("fromName").orEmpty(),
            toUid = doc.getString("toUid").orEmpty(),
            toEmail = doc.getString("toEmail").orEmpty(),
            lessonId = doc.getString("lessonId").orEmpty(),
            body = doc.getString("body").orEmpty(),
            sentAt = doc.getLong("sentAt") ?: 0L,
            readAt = doc.getLong("readAt"),
            fromTeacher = doc.getBoolean("fromTeacher") == true,
            toRole = doc.getString("toRole").orEmpty()
        )
    } catch (e: Throwable) { null }

    override fun sendMessage(m: TeacherMessage, done: (Result<String>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val col = d.collection(MESSAGES)
            val ref = if (m.id.isNotBlank()) col.document(m.id) else col.document()
            // أول رسالة بتفتح محادثة جديدة برقمها، والرد بياخد رقم المحادثة اللي جاي منه.
            // The first message opens a conversation under its own id, and a reply keeps the thread it answers.
            val threadId = m.threadId.ifEmpty { ref.id }
            val data = mutableMapOf<String, Any>(
                "threadId" to threadId,
                "participants" to listOf(m.fromUid, m.toUid),
                "fromUid" to m.fromUid,
                "fromEmail" to m.fromEmail,
                "fromName" to m.fromName,
                "toUid" to m.toUid,
                "toEmail" to m.toEmail,
                "lessonId" to m.lessonId,
                "body" to m.body,
                "sentAt" to m.sentAt,
                "fromTeacher" to m.fromTeacher,
                "toRole" to m.toRole
            )
            ref.set(data).addOnCompleteListener { t ->
                if (t.isSuccessful) done(Result.success(threadId))
                else done(Result.failure(t.exception ?: IllegalStateException("failed")))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun watchMyMessages(user: SignedInUser, teacherInbox: Boolean, onData:(Result<List<TeacherMessage>>) -> Unit): () -> Unit {
        val d = db()
        if (d == null) { onData(Result.success(emptyList())); return { } }
        // محادثاتي (أنا طرف فيها) + صندوق المعلمين لو الحساب معلم، والدمج بيحصل هنا.
        // My conversations (where I am one of the two sides) plus the teachers' inbox for a teacher
        // account, merged here.
        val mine = java.util.concurrent.ConcurrentHashMap<String, TeacherMessage>()
        val inbox = java.util.concurrent.ConcurrentHashMap<String, TeacherMessage>()
        fun publish() {
            val all = LinkedHashMap<String, TeacherMessage>()
            mine.forEach { (k, v) -> all[k] = v }
            inbox.forEach { (k, v) -> all[k] = v }
            onData(Result.success(all.values.sortedBy { it.sentAt }))
        }
        val regMine = d.collection(MESSAGES)
            .whereArrayContains("participants", user.uid)
            .addSnapshotListener { snap, err ->
                if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
                mine.clear()
                snap?.documents?.forEach { doc -> readMessage(doc)?.let { mine[it.id] = it } }
                publish()
            }
        val regInbox = if (!teacherInbox) null else d.collection(MESSAGES)
            .whereEqualTo("toRole", "teacher")
            .addSnapshotListener { snap, err ->
                if (err != null) { onData(Result.failure(err)); return@addSnapshotListener }
                inbox.clear()
                snap?.documents?.forEach { doc -> readMessage(doc)?.let { inbox[it.id] = it } }
                publish()
            }
        return {
            try { regMine.remove() } catch (e: Throwable) { }
            try { regInbox?.remove() } catch (e: Throwable) { }
        }
    }

    override fun markMessageRead(id: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(MESSAGES).document(id)
                .set(mapOf("readAt" to System.currentTimeMillis()), SetOptions.merge())
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminListRequests(done: (Result<List<TeacherRequest>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("teacherRequests").whereEqualTo("status", "pending").get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { doc ->
                    TeacherRequest(doc.id, doc.getString("email").orEmpty(), doc.getString("name").orEmpty())
                }.orEmpty()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun adminDecide(req: TeacherRequest, approve: Boolean, adminEmail: String, done:(Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val b = d.batch()
            val reqRef = d.collection("teacherRequests").document(req.uid)
            if (approve) {
                val data = HashMap<String, Any>()
                data["email"] = req.email.lowercase(); data["approvedBy"] = adminEmail; data["approvedAt"] = FieldValue.serverTimestamp()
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

    private fun toAssignment(doc: com.google.firebase.firestore.DocumentSnapshot) =Assignment(
        id = doc.id,
        title = doc.getString("title").orEmpty(),
        kind = doc.getString("kind").orEmpty(),
        lessonId = doc.getString("lessonId").orEmpty(),
        articles = (doc.get("articles") as? List<*>).orEmpty().map { it.toString() },
        dueMillis = doc.getLong("dueMillis") ?: 0L,
        assignedTo = (doc.get("assignedTo") as? List<*>).orEmpty().map { it.toString() }
    )

    override fun createAssignment(a: Assignment, teacherEmail: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>()
            data["title"] = a.title; data["kind"] = a.kind; data["lessonId"] = a.lessonId
            data["articles"] = a.articles; data["dueMillis"] = a.dueMillis; data["assignedTo"] = a.assignedTo
            data["createdBy"] = teacherEmail; data["createdAt"] = FieldValue.serverTimestamp()
            d.collection("assignments").add(data).addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listAssignments(done: (Result<List<Assignment>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("assignments").get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { toAssignment(it) }.orEmpty().sortedByDescending { it.dueMillis }))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun deleteAssignment(id: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("assignments").document(id).delete().addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listMyAssignments(user: SignedInUser, done: (Result<List<Assignment>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("assignments").whereArrayContains("assignedTo", user.uid).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { toAssignment(it) }.orEmpty().sortedBy { it.dueMillis }))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun markAssignmentDone(a: Assignment, user: SignedInUser, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>()
            data["assignmentId"] = a.id; data["uid"] = user.uid; data["email"] = user.email; data["doneAt"] = FieldValue.serverTimestamp()
            d.collection("assignmentDone").document(a.id + "_" +user.uid).set(data).addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listMyDone(user: SignedInUser, done: (Result<Set<String>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("assignmentDone").whereEqualTo("uid", user.uid).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.mapNotNull { it.getString("assignmentId") }.orEmpty().toSet()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listAllDone(done: (Result<Set<String>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection("assignmentDone").get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.mapNotNull { doc ->
                    val a = doc.getString("assignmentId"); val u = doc.getString("uid")
                    if (a != null && u != null) "$a|$u" else null
                }.orEmpty().toSet()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    // -------------------------------------------------------------- lectures

    override fun publishLecture(
        title: String,
        audio: ByteArray,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        done: (Result<Lecture>) -> Unit
    ) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val user = currentUser() ?: return done(Result.failure(IllegalStateException("no user")))
            if (audio.isEmpty()) return done(Result.failure(IllegalStateException("EMPTY_AUDIO")))
            val total = (audio.size + Lecture.CHUNK_BYTES - 1) / Lecture.CHUNK_BYTES
            val ref = d.collection(Lecture.COLLECTION).document()
            // The number is only a default title helper: "٧ محاضرة". Ordering is by creation time.
            d.collection(Lecture.COLLECTION).get().addOnCompleteListener { listed ->
                val highest = listed.result?.documents?.mapNotNull { it.getLong("number")?.toInt() }?.maxOrNull() ?: 0
                val number = highest + 1
                val writtenChunks = ArrayList<Int>()

                fun cleanup() {
                    for (i in writtenChunks) ref.collection(Lecture.CHUNKS).document(i.toString()).delete()
                }

                fun writeMeta() {
                    val data = HashMap<String, Any>()
                    data["title"] = title
                    data["number"] = number
                    data["durationSeconds"] = durationSeconds
                    data["sizeBytes"] = audio.size.toLong()
                    data["chunkCount"] = total
                    data["createdAt"] = FieldValue.serverTimestamp()
                    data["createdBy"] = user.uid
                    data["email"] = user.email
                    ref.set(data).addOnCompleteListener { t ->
                        if (!t.isSuccessful) {
                            cleanup()
                            done(Result.failure(t.exception ?: IllegalStateException("meta failed")))
                            return@addOnCompleteListener
                        }
                        done(Result.success(Lecture(ref.id, title, number, System.currentTimeMillis(), durationSeconds, audio.size.toLong(), total)))
                    }
                }

                fun writeChunk(index: Int) {
                    if (index >= total) { writeMeta(); return }
                    val from = index * Lecture.CHUNK_BYTES
                    val to = minOf(audio.size, from + Lecture.CHUNK_BYTES)
                    val part = audio.copyOfRange(from, to)
                    ref.collection(Lecture.CHUNKS).document(index.toString())
                        .set(mapOf("data" to com.google.firebase.firestore.Blob.fromBytes(part), "i" to index))
                        .addOnCompleteListener { t ->
                            if (!t.isSuccessful) {
                                cleanup()
                                done(Result.failure(t.exception ?:IllegalStateException("chunk failed")))
                                return@addOnCompleteListener
                            }
                            writtenChunks.add(index)
                            onProgress?.invoke(writtenChunks.size, total)
                            writeChunk(index + 1)
                        }
                }

                writeChunk(0)
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /**
     * نفس نشر المحاضرة، بس بيقرا الملف قطعة قطعة من الستريم بدل ما يقراه كله في الذاكرة.
     * The same publish, but reading the file chunk by chunk from the stream instead of all at once.
     */
    override fun publishLectureFile(
        title: String,
        sizeBytes: Long,
        open: () -> java.io.InputStream,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        done: (Result<Lecture>) -> Unit
    ) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val user = currentUser() ?: return done(Result.failure(IllegalStateException("no user")))
            if (sizeBytes <= 0L) return done(Result.failure(IllegalStateException("EMPTY_AUDIO")))
            val chunk = Lecture.CHUNK_BYTES
            val total = ((sizeBytes + chunk - 1) / chunk).toInt()
            val ref = d.collection(Lecture.COLLECTION).document()
            val stream = try { open() } catch (e: Throwable) { return done(Result.failure(e)) }
            d.collection(Lecture.COLLECTION).get().addOnCompleteListener { listed ->
                val highest = listed.result?.documents?.mapNotNull { it.getLong("number")?.toInt() }?.maxOrNull() ?: 0
                val number = highest + 1
                val writtenChunks = ArrayList<Int>()

                fun closeQuietly() { try { stream.close() } catch (e: java.io.IOException) { } }

                fun cleanup() {
                    closeQuietly()
                    for (i in writtenChunks) ref.collection(Lecture.CHUNKS).document(i.toString()).delete()
                }

                fun writeMeta() {
                    closeQuietly()
                    val data = HashMap<String, Any>()
                    data["title"] = title
                    data["number"] = number
                    data["durationSeconds"] = durationSeconds
                    data["sizeBytes"] = sizeBytes
                    data["chunkCount"] = total
                    data["createdAt"] = FieldValue.serverTimestamp()
                    data["createdBy"] = user.uid
                    data["email"] = user.email
                    ref.set(data).addOnCompleteListener { t ->
                        if (!t.isSuccessful) {
                            done(Result.failure(t.exception ?: IllegalStateException("meta failed")))
                            return@addOnCompleteListener
                        }
                        done(Result.success(Lecture(ref.id, title, number, System.currentTimeMillis(), durationSeconds, sizeBytes, total)))
                    }
                }

                fun writeChunk(index: Int) {
                    if (index >= total) { writeMeta(); return }
                    val part = try { readChunk(stream, chunk) } catch (e: Throwable) {
                        cleanup(); done(Result.failure(e)); return
                    }
                    if (part.isEmpty()) {
                        // الملف أقصر من حجمه المسجل، فبنوقف بدل ما نبعت محاضرة ناقصة.
                        // The file is shorter than its recorded size, so stop rather than ship a short lecture.
                        cleanup(); done(Result.failure(IllegalStateException("SHORT_AUDIO"))); return
                    }
                    ref.collection(Lecture.CHUNKS).document(index.toString())
                        .set(mapOf("data" to com.google.firebase.firestore.Blob.fromBytes(part), "i" to index))
                        .addOnCompleteListener { t ->
                            if (!t.isSuccessful) {
                                cleanup()
                                done(Result.failure(t.exception ?:IllegalStateException("chunk failed")))
                                return@addOnCompleteListener
                            }
                            writtenChunks.add(index)
                            onProgress?.invoke(writtenChunks.size, total)
                            writeChunk(index + 1)
                        }
                }

                writeChunk(0)
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** بيقرا لحد حجم القطعة من الستريم، وبيرجع اللي لقاه. */
    private fun readChunk(input: java.io.InputStream, size: Int): ByteArray {
        val buf = ByteArray(size)
        var filled = 0
        while (filled < size) {
            val got = input.read(buf, filled, size - filled)
            if (got <= 0) break
            filled += got
        }
        return if (filled == size) buf else buf.copyOf(filled)
    }

    override fun listLectures(done: (Result<List<Lecture>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(Lecture.COLLECTION).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                val list = t.result?.documents?.map { doc ->
                    Lecture(
                        id = doc.id,
                        title = doc.getString("title").orEmpty(),
                        number = doc.getLong("number")?.toInt() ?: 0,
                        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                        durationSeconds = doc.getLong("durationSeconds")?.toInt() ?: 0,
                        sizeBytes = doc.getLong("sizeBytes") ?: 0L,
                        chunkCount = doc.getLong("chunkCount")?.toInt() ?: 0
                    )
                }.orEmpty()
                done(Result.success(list.sortedByDescending { it.createdAtMillis }))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun fetchLectureChunk(lectureId: String, index: Int, done: (Result<ByteArray>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(Lecture.COLLECTION).document(lectureId).collection(Lecture.CHUNKS)
                .document(index.toString()).get().addOnCompleteListener { t ->
                    if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                    val blob = t.result?.getBlob("data")
                    if (blob == null) done(Result.failure(IllegalStateException("NO_CHUNK")))
                    else done(Result.success(blob.toBytes()))
                }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun submitErrorReport(fields: Map<String, Any>, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val data = HashMap<String, Any>(fields)
            data["createdAt"] = FieldValue.serverTimestamp()
            d.collection("errorReports").add(data)
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun deleteLecture(id: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            val ref = d.collection(Lecture.COLLECTION).document(id)
            val chunks = ref.collection(Lecture.CHUNKS)
            deleteLectureFlow(
                readChunks = { back ->
                    chunks.get().addOnCompleteListener { t ->
                        // قراءة الـchunks اللي فشلت مش معناها إن مفيش chunks: لو كملنا هنا بنمسح
                        // المحاضرة ونسيب الـchunks معلقة، وبنقول للمستخدم إن المسح نجح.
                        // A failed read of the chunks does not mean there are none: carrying on here
                        // would delete the lecture, leave its chunks behind, and still report success.
                        chunkReadFailure(t)?.let { return@addOnCompleteListener back(Result.failure(it)) }
                        back(Result.success(t.result?.documents.orEmpty().map { it.id }))
                    }
                },
                deleteChunks = { ids, back ->
                    if (ids.isEmpty()) {
                        back(Result.success(Unit))
                    } else {
                        val batch = d.batch()
                        ids.forEach { batch.delete(chunks.document(it)) }
                        batch.commit().addOnCompleteListener { c -> back(if (c.isSuccessful) Result.success(Unit) else fail(c)) }
                    }
                },
                deleteDoc = { back ->
                    ref.delete().addOnCompleteListener { del -> back(if (del.isSuccessful) Result.success(Unit) else fail(del)) }
                },
                done = done
            )
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /**
     * ترتيب الحذف: اقرا الـchunks، وبعدين امسحهم، وبعدين امسح مستند المحاضرة. القراءة اللي فشلت أو
     * مسح الـchunks اللي فشل بيوقفوا الطريق قبل مسح المستند، عشان مايفضلش حاجة معلقة في فايرستور
     * والمستخدم بيسمع إن المسح نجح.
     *
     * The order of a delete: read the chunks, delete them, then delete the lecture document. A failed
     * read or a failed chunk delete stops the way before the document goes, so nothing is left behind
     * in Firestore while the user is told the delete worked.
     *
     * It sits outside the Firestore calls so the order itself can be tested without an emulator.
     */
    internal fun deleteLectureFlow(
        readChunks: ((Result<List<String>>) -> Unit) -> Unit,
        deleteChunks: (List<String>, (Result<Unit>) -> Unit) -> Unit,
        deleteDoc: ((Result<Unit>) -> Unit) -> Unit,
        done: (Result<Unit>) -> Unit
    ) {
        readChunks { read ->
            if (read.isFailure) {
                return@readChunks done(Result.failure(read.exceptionOrNull() ?: IllegalStateException("failed")))
            }
            deleteChunks(read.getOrNull().orEmpty()) { chunks ->
                if (chunks.isFailure) {
                    return@deleteChunks done(Result.failure(chunks.exceptionOrNull() ?: IllegalStateException("failed")))
                }
                deleteDoc { done(it) }
            }
        }
    }
}